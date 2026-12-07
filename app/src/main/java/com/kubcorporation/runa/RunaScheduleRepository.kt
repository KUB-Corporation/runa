package com.kubcorporation.runa

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object RunaScheduleRepository {
    enum class SyncTone {
        NEUTRAL,
        FRESH,
        ERROR
    }

    data class FetchResult(
        val statusText: String,
        val tone: SyncTone,
        val toastMessage: String?,
        val lastSyncText: String
    )

    fun loadRecordsMap(context: Context): Map<String, JSONObject> {
        val result = linkedMapOf<String, JSONObject>()
        val earliest = RunaTimelineModel.targetDate(RunaTimelineModel.DayKey.YESTERDAY)
        val latest = RunaTimelineModel.targetDate(RunaTimelineModel.DayKey.TOMORROW)

        try {
            val savedHistory = RunaPrefs.recordsHistoryJson(context)
            if (!savedHistory.isNullOrBlank()) {
                val arr = JSONArray(savedHistory)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val date = obj.optString("date", "")
                    if (date in earliest..latest) {
                        result[date] = obj
                    }
                }
            }
        } catch (_: Exception) {
        }

        val currentJson = RunaPrefs.scheduleJson(context)
        if (!currentJson.isNullOrBlank()) {
            try {
                val root = JSONObject(currentJson)
                val incoming = RunaTimelineModel.collectDayRecords(root)
                for ((date, rec) in incoming) {
                    if (date in earliest..latest) {
                        result[date] = rec
                    }
                }
            } catch (_: Exception) {
            }
        }
        return result
    }

    fun updateHistoryAndDiffs(context: Context, json: String) {
        val earliest = RunaTimelineModel.targetDate(RunaTimelineModel.DayKey.YESTERDAY)
        val latest = RunaTimelineModel.targetDate(RunaTimelineModel.DayKey.TOMORROW)
        val merged = linkedMapOf<String, JSONObject>()

        try {
            val existing = RunaPrefs.recordsHistoryJson(context)
            if (!existing.isNullOrBlank()) {
                val arr = JSONArray(existing)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val d = obj.optString("date", "")
                    if (d in earliest..latest) {
                        merged[d] = obj
                    }
                }
            }
        } catch (_: Exception) {
        }

        val root = try {
            JSONObject(json)
        } catch (_: Exception) {
            return
        }
        val incoming = RunaTimelineModel.collectDayRecords(root)
        for ((date, rec) in incoming) {
            if (date in earliest..latest) {
                merged[date] = rec
            }
        }
        val tomorrowDate = RunaTimelineModel.targetDate(RunaTimelineModel.DayKey.TOMORROW)
        if (!incoming.containsKey(tomorrowDate)) {
            merged.remove(tomorrowDate)
        }

        val outArr = JSONArray()
        for (rec in merged.values) outArr.put(rec)
        RunaPrefs.setRecordsHistoryJson(context, outArr.toString())

        val queue = RunaPrefs.selectedQueue(context)
        if (!queue.isNullOrBlank()) {
            recordQueueDiff(context, queue, incoming, root)
        }
    }

    fun recordQueueDiff(
        context: Context,
        queue: String,
        incomingRecords: Map<String, JSONObject>,
        root: JSONObject
    ) {
        val schedulesObj = JSONObject()
        for ((date, record) in incomingRecords) {
            val day = RunaTimelineModel.readRecordSchedule(record, root, date, queue)
            if (!day.published || day.intervals.isEmpty()) continue
            schedulesObj.put(date, intervalsToJsonArray(day.intervals))
        }
        if (schedulesObj.length() == 0) return

        val prevRaw = RunaPrefs.prevQueueScheduleJson(context, queue)
        if (prevRaw.isNullOrBlank()) {
            val initial = JSONObject().apply {
                put("version", 1)
                put("schedules", schedulesObj)
            }
            RunaPrefs.setPrevQueueScheduleJson(context, queue, initial.toString())
            return
        }

        try {
            val previous = JSONObject(prevRaw)
            if (previous.optInt("version", 0) != 1 || !previous.has("schedules")) {
                val reset = JSONObject().apply {
                    put("version", 1)
                    put("schedules", schedulesObj)
                }
                RunaPrefs.setPrevQueueScheduleJson(context, queue, reset.toString())
                return
            }
            val prevSchedules = previous.getJSONObject("schedules")
            var changed = false
            val keys = schedulesObj.keys()
            while (keys.hasNext()) {
                val date = keys.next()
                if (prevSchedules.has(date)) {
                    if (schedulesObj.getJSONArray(date).toString() != prevSchedules.getJSONArray(date).toString()) {
                        changed = true
                        break
                    }
                }
            }
            if (changed) {
                val diff = JSONObject().apply {
                    put("changedAt", System.currentTimeMillis())
                    put("previousSchedules", prevSchedules)
                    put("currentSchedules", schedulesObj)
                }
                RunaPrefs.setQueueScheduleDiffJson(context, queue, diff.toString())
            }
            if (schedulesObj.toString() != prevSchedules.toString()) {
                val updated = JSONObject().apply {
                    put("version", 1)
                    put("schedules", schedulesObj)
                }
                RunaPrefs.setPrevQueueScheduleJson(context, queue, updated.toString())
            }
        } catch (_: Exception) {
        }
    }

    fun getPreviousIntervalsForDate(
        context: Context,
        queue: String,
        date: String
    ): List<RunaTimelineModel.Interval>? {
        val raw = RunaPrefs.queueScheduleDiffJson(context, queue) ?: return null
        return try {
            val diff = JSONObject(raw)
            val currentSchedules = diff.optJSONObject("currentSchedules") ?: return null
            if (!currentSchedules.has(date)) return null
            val previousSchedules = diff.optJSONObject("previousSchedules") ?: return emptyList()
            val arr = previousSchedules.optJSONArray(date) ?: return emptyList()
            jsonArrayToIntervals(arr)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchLatest(context: Context, manual: Boolean): FetchResult = withContext(Dispatchers.IO) {
        try {
            val urls = listOf(
                context.getString(R.string.status_url),
                context.getString(R.string.status_url_fallback)
            )
            val json = RunaSyncWorker.fetchFromFirstAvailableUrl(urls)
            val outcome = RunaSyncWorker.processFetchedJson(context, json, manual)
            RunaSyncWorker.schedulePeakSync(context, json, RunaPrefs.selectedQueue(context))
            RunaScheduleBus.notifyUpdated()

            val lastSyncText = RunaPrefs.lastSyncLabel(context) ?: "Оновлено щойно"
            when (outcome) {
                RunaSyncWorker.Companion.SyncOutcome.UPDATED -> FetchResult(
                    statusText = "Оновлено щойно",
                    tone = SyncTone.FRESH,
                    toastMessage = if (manual) "Графік оновлено" else null,
                    lastSyncText = lastSyncText
                )
                RunaSyncWorker.Companion.SyncOutcome.NO_CHANGES -> FetchResult(
                    statusText = "Змін немає",
                    tone = SyncTone.NEUTRAL,
                    toastMessage = if (manual) "Змін у графіку немає" else null,
                    lastSyncText = lastSyncText
                )
                RunaSyncWorker.Companion.SyncOutcome.STALE_SOURCE -> FetchResult(
                    statusText = "Джерело має застарілі дані",
                    tone = SyncTone.NEUTRAL,
                    toastMessage = if (manual) "Джерело має застарілі дані · збережено актуальну копію" else null,
                    lastSyncText = lastSyncText
                )
            }
        } catch (_: Exception) {
            val hasCached = !RunaPrefs.scheduleJson(context).isNullOrBlank()
            val timeStr = RunaTimelineModel.formatUpdatedClock(null).ifBlank {
                val fmt = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
                fmt.timeZone = RunaTimelineModel.kyivTimeZone()
                fmt.format(java.util.Date())
            }
            val syncLabel = "$timeStr (Помилка мережі)"
            RunaPrefs.setLastSyncLabel(context, syncLabel)
            FetchResult(
                statusText = "Помилка мережі",
                tone = SyncTone.ERROR,
                toastMessage = if (manual) {
                    if (hasCached) "Офлайн · показані збережені дані" else "Помилка мережі"
                } else null,
                lastSyncText = syncLabel
            )
        }
    }

    private fun intervalsToJsonArray(intervals: List<RunaTimelineModel.Interval>): JSONArray {
        val arr = JSONArray()
        for (slot in intervals) {
            arr.put(JSONObject().apply {
                put("start", slot.start)
                put("end", slot.end)
                put("status", slot.status.name)
            })
        }
        return arr
    }

    private fun jsonArrayToIntervals(arr: JSONArray): List<RunaTimelineModel.Interval> {
        val list = mutableListOf<RunaTimelineModel.Interval>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val start = obj.optInt("start", -1)
            val end = obj.optInt("end", -1)
            val statusStr = obj.optString("status", "UNKNOWN")
            val status = runCatching { RunaTimelineModel.SlotStatus.valueOf(statusStr) }
                .getOrDefault(RunaTimelineModel.SlotStatus.UNKNOWN)
            if (start in 0 until end && end <= 1440) {
                list.add(RunaTimelineModel.Interval(start, end, status))
            }
        }
        return list
    }
}
