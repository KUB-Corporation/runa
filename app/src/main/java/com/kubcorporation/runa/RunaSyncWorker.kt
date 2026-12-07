package com.kubcorporation.runa

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class RunaSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            val urls = listOf(
                applicationContext.getString(R.string.status_url),
                applicationContext.getString(R.string.status_url_fallback)
            )
            val json = fetchFromFirstAvailableUrl(urls)

            processFetchedJson(applicationContext, json, manual = inputData.getBoolean("manual", false))
            schedulePeakSync(applicationContext, json, RunaPrefs.selectedQueue(applicationContext))

            RunaScheduleBus.notifyUpdated()
            Result.success()
        } catch (error: Exception) {
            Log.e(TAG, "Schedule refresh failed", error)
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "RunaSyncWorker"
        private const val PERIODIC_NAME = "runa_periodic_schedule_sync"
        private const val MANUAL_NAME = "runa_manual_schedule_sync"
        private const val INITIAL_NAME = "runa_initial_schedule_sync"
        private const val FAST_NAME = "runa_fast_schedule_sync"
        private const val PEAK_NAME = "runa_peak_schedule_sync"
        private const val FAST_COOLDOWN_MS = 20_000L

        enum class SyncOutcome {
            UPDATED,
            NO_CHANGES,
            STALE_SOURCE
        }

        fun fetchFromFirstAvailableUrl(urls: List<String>): String {
            var lastError: Exception? = null
            for (baseUrl in urls) {
                if (baseUrl.isBlank()) continue
                val sep = if ("?" in baseUrl) "&" else "?"
                val requestUrl = "$baseUrl${sep}t=${System.currentTimeMillis()}"
                val connection = (URL(requestUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    requestMethod = "GET"
                    useCaches = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Cache-Control", "no-cache, no-store")
                    setRequestProperty("Pragma", "no-cache")
                }
                try {
                    val httpStatus = connection.responseCode
                    if (httpStatus !in 200..299) {
                        throw IllegalStateException("Status endpoint $baseUrl returned HTTP $httpStatus")
                    }
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = JSONObject(body)
                    if (!parsed.has("queues")) {
                        throw IllegalStateException("Invalid schedule JSON from $baseUrl")
                    }
                    return body
                } catch (err: Exception) {
                    lastError = err
                } finally {
                    connection.disconnect()
                }
            }
            throw lastError ?: IllegalStateException("No valid status endpoint available")
        }

        internal fun processFetchedJson(context: Context, json: String, manual: Boolean): SyncOutcome {
            val currentJson = RunaPrefs.scheduleJson(context)
            val accepted = currentJson.isNullOrBlank() || RunaTimelineModel.isPayloadFresher(json, currentJson)
            if (!accepted) {
                val timeStr = formatNowClock()
                RunaPrefs.setLastSyncLabel(context, "$timeStr (Джерело має застарілі дані)")
                return SyncOutcome.STALE_SOURCE
            }

            val globalHash = RunaTimelineModel.scheduleFingerprint(json)
            val previousGlobalHash = RunaPrefs.statusHash(context)
            val changed = previousGlobalHash == null || previousGlobalHash != globalHash
            RunaPrefs.storeStatus(context, json, globalHash)
            RunaScheduleRepository.updateHistoryAndDiffs(context, json)

            val timeStr = formatNowClock()
            val statusWord = if (previousGlobalHash == null || changed) "Оновлено щойно" else "Змін немає"
            RunaPrefs.setLastSyncLabel(context, "$timeStr ($statusWord)")

            val queue = RunaPrefs.selectedQueue(context)
            if (!queue.isNullOrBlank()) {
                val todayCal = RunaTimelineModel.kyivCalendar()
                val todayDate = RunaTimelineModel.formatKyivDate(todayCal)
                val tomorrowCal = (todayCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
                val tomorrowDate = RunaTimelineModel.formatKyivDate(tomorrowCal)

                val prevTodayFp = RunaPrefs.todayFingerprint(context, queue)
                val prevTomorrowFp = RunaPrefs.tomorrowFingerprint(context, queue)
                val prevTomorrowPublished = RunaPrefs.tomorrowPublished(context, queue)

                val newTodayFp = RunaTimelineModel.dayFingerprint(json, todayDate, queue)
                val newTomorrowFp = RunaTimelineModel.dayFingerprint(json, tomorrowDate, queue)
                val (newTomorrowPublished, tomorrowSummary) = RunaTimelineModel.dayOutagesSummary(json, tomorrowDate, queue)

                val hasBaseline = prevTodayFp != null || previousGlobalHash != null
                if (!manual && hasBaseline && RunaPrefs.isScheduleNotifyEnabled(context)) {
                    if (!prevTomorrowPublished && newTomorrowPublished && newTomorrowFp != null) {
                        val tomorrowKey = "$tomorrowDate:$newTomorrowFp"
                        if (tomorrowKey != RunaPrefs.lastNotifiedTomorrowKey(context)) {
                            RunaPrefs.setLastNotifiedTomorrowKey(context, tomorrowKey)
                            RunaNotifications.showTomorrowPublished(context, queue, tomorrowSummary)
                        }
                    }

                    val todayChanged = RunaTimelineModel.dayScheduleChanged(prevTodayFp, newTodayFp)
                    val tomorrowChanged = prevTomorrowPublished &&
                        RunaTimelineModel.dayScheduleChanged(prevTomorrowFp, newTomorrowFp)

                    if (todayChanged || tomorrowChanged) {
                        val changeHash = "$todayDate:${newTodayFp.orEmpty()}|$tomorrowDate:${newTomorrowFp.orEmpty()}"
                        if (changeHash != RunaPrefs.lastNotifiedChangeHash(context)) {
                            RunaPrefs.setLastNotifiedChangeHash(context, changeHash)
                            val todaySummary = if (newTodayFp == null) {
                                "Графік на сьогодні знято"
                            } else {
                                RunaTimelineModel.dayOutagesSummary(json, todayDate, queue).second
                            }
                            val tomorrowChangeSummary = if (newTomorrowPublished) {
                                tomorrowSummary
                            } else {
                                "графік знято"
                            }
                            val summary = when {
                                todayChanged && tomorrowChanged -> "Сьогодні — $todaySummary · Завтра — $tomorrowChangeSummary"
                                tomorrowChanged -> "Завтра: $tomorrowChangeSummary"
                                else -> todaySummary
                            }
                            RunaNotifications.showScheduleChanged(context, queue, summary)
                        }
                    }
                }

                RunaPrefs.storeQueueDayFingerprints(
                    context,
                    queue,
                    newTodayFp,
                    newTomorrowFp,
                    newTomorrowPublished
                )
            }

            RunaNotifications.showStatus(context, queue)
            RunaAlarmScheduler.scheduleNext(context)
            return if (previousGlobalHash == null || changed) SyncOutcome.UPDATED else SyncOutcome.NO_CHANGES
        }

        private fun formatNowClock(): String {
            val fmt = SimpleDateFormat("HH:mm", Locale.US)
            fmt.timeZone = RunaTimelineModel.kyivTimeZone()
            return fmt.format(Date())
        }

        fun ensureScheduled(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<RunaSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
            schedulePeakSync(context, RunaPrefs.scheduleJson(context), RunaPrefs.selectedQueue(context))
        }

        fun schedulePeakSync(context: Context, json: String?, queue: String?) {
            val nowMs = System.currentTimeMillis()
            val kyivHour = RunaTimelineModel.kyivHourOfDay(nowMs)
            val delayMs = if (kyivHour in 14..22) {
                val tomorrowCal = RunaTimelineModel.kyivCalendar(nowMs).apply {
                    add(Calendar.DAY_OF_MONTH, 1)
                }
                val tomorrowDate = RunaTimelineModel.formatKyivDate(tomorrowCal)
                val tomorrowPublished = !queue.isNullOrBlank() &&
                    RunaTimelineModel.readDaySchedule(json, tomorrowDate, queue).published
                TimeUnit.MINUTES.toMillis(if (tomorrowPublished) 10L else 3L)
            } else {
                maxOf(TimeUnit.MINUTES.toMillis(15L), RunaTimelineModel.nextKyivHourEpochMs(14, nowMs) - nowMs)
            }

            val request = OneTimeWorkRequestBuilder<RunaSyncWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                PEAK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun enqueueFastRefresh(context: Context) {
            val nowMs = System.currentTimeMillis()
            if (nowMs - RunaPrefs.lastFastSyncAttemptMs(context) < FAST_COOLDOWN_MS) return
            RunaPrefs.markFastSyncAttempt(context, nowMs)

            val request = OneTimeWorkRequestBuilder<RunaSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                FAST_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueRefresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<RunaSyncWorker>()
                .setInputData(workDataOf("manual" to true))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                MANUAL_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun enqueueInitialRefresh(context: Context) {
            val request = OneTimeWorkRequestBuilder<RunaSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                INITIAL_NAME,
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
