package com.kubcorporation.runa.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kubcorporation.runa.RunaAlarmScheduler
import com.kubcorporation.runa.RunaNotifications
import com.kubcorporation.runa.RunaPrefs
import com.kubcorporation.runa.RunaScheduleBus
import com.kubcorporation.runa.RunaScheduleRepository
import com.kubcorporation.runa.RunaShareCardRenderer
import com.kubcorporation.runa.RunaSyncWorker
import com.kubcorporation.runa.RunaTimelineModel
import java.util.Calendar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

data class RunaUiState(
    val selectedQueue: String = "1.1",
    val selectedDay: RunaTimelineModel.DayKey = RunaTimelineModel.DayKey.TODAY,
    val daySchedule: RunaTimelineModel.DaySchedule = RunaTimelineModel.DaySchedule("", "", emptyList(), false, null),
    val tomorrowSchedule: RunaTimelineModel.DaySchedule = RunaTimelineModel.DaySchedule("", "", emptyList(), false, null),
    val publishedDays: Map<RunaTimelineModel.DayKey, Boolean> = emptyMap(),
    val changedIntervals: Map<Int, RunaTimelineModel.Interval?> = emptyMap(),
    val heroData: RunaTimelineModel.HeroUiData = RunaTimelineModel.HeroUiData(
        status = RunaTimelineModel.SlotStatus.UNKNOWN,
        statusText = RunaTimelineModel.SlotStatus.UNKNOWN.label,
        updatedText = "",
        caption = "Очікування оновлення графіка",
        eventText = "Графік ще не завантажено",
        countdownToEpochMs = null,
        periodStartEpochMs = null,
        periodEndEpochMs = null,
        periodStartLabel = "—",
        periodEndLabel = "—",
        boundaryEpochMs = null
    ),
    val nowMs: Long = System.currentTimeMillis(),
    val nowMinuteExact: Float = RunaTimelineModel.currentKyivMinute(),
    val lastUpdatedAtRaw: String? = null,
    val isRefreshing: Boolean = false,
    val syncStatusText: String = "Перевірка...",
    val syncTone: RunaScheduleRepository.SyncTone = RunaScheduleRepository.SyncTone.NEUTRAL,
    val lastSyncDiagText: String = "—",
    val notifyScheduleEnabled: Boolean = true,
    val notifyPowerEventsEnabled: Boolean = true,
    val warn15MinEnabled: Boolean = true,
    val showQueueDialog: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val toastMessage: String? = null
)

class RunaViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext: Context get() = getApplication<Application>().applicationContext

    private val _uiState = MutableStateFlow(RunaUiState())
    val uiState: StateFlow<RunaUiState> = _uiState.asStateFlow()

    private var records: Map<String, JSONObject> = emptyMap()
    private var lastFetchAtMs: Long = 0L
    private var lastRenderedKyivDate: String = ""
    private var boundaryTriggeredForEpochMs: Long? = null
    private var toastJob: Job? = null

    init {
        val queue = RunaPrefs.selectedQueueOrDefault(appContext)
        _uiState.update {
            it.copy(
                selectedQueue = queue,
                notifyScheduleEnabled = RunaPrefs.isScheduleNotifyEnabled(appContext),
                notifyPowerEventsEnabled = RunaPrefs.isPowerEventNotifyEnabled(appContext),
                warn15MinEnabled = RunaPrefs.isWarn15MinEnabled(appContext),
                lastSyncDiagText = RunaPrefs.lastSyncLabel(appContext) ?: "—"
            )
        }
        reloadFromStorage()
        RunaNotifications.showStatus(appContext, queue)
        RunaAlarmScheduler.scheduleNext(appContext)
        RunaSyncWorker.ensureScheduled(appContext)

        viewModelScope.launch {
            RunaScheduleBus.updates.collect {
                reloadFromStorage()
            }
        }

        // 1-second live countdown & marker ticker
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val now = System.currentTimeMillis()
                val kyivDate = RunaTimelineModel.formatKyivDate(RunaTimelineModel.kyivCalendar(now))
                val boundaryMs = _uiState.value.heroData.boundaryEpochMs
                if (kyivDate != lastRenderedKyivDate || (boundaryMs != null && now >= boundaryMs && boundaryTriggeredForEpochMs != boundaryMs)) {
                    boundaryTriggeredForEpochMs = boundaryMs
                    recomputeDerivedState(now)
                } else {
                    _uiState.update {
                        it.copy(
                            nowMs = now,
                            nowMinuteExact = RunaTimelineModel.currentKyivMinute(now)
                        )
                    }
                }
            }
        }

        // 2-minute foreground polling
        viewModelScope.launch {
            fetchLatest(manual = false)
            while (isActive) {
                delay(2 * 60_000L)
                fetchLatest(manual = false)
            }
        }
    }

    fun reloadFromStorage() {
        records = RunaScheduleRepository.loadRecordsMap(appContext)
        recomputeDerivedState(System.currentTimeMillis())
    }

    private fun recomputeDerivedState(nowMs: Long) {
        val queue = _uiState.value.selectedQueue
        val dayKey = _uiState.value.selectedDay
        val rootJson = RunaPrefs.scheduleJson(appContext)
        val rootObj = rootJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val fallbackUpdatedAt = rootObj?.optString("updatedAt", "")?.ifBlank { null }

        val todayDate = RunaTimelineModel.targetDate(RunaTimelineModel.DayKey.TODAY, nowMs)
        lastRenderedKyivDate = todayDate

        val daySchedules = RunaTimelineModel.DayKey.entries.associateWith { key ->
            val d = RunaTimelineModel.targetDate(key, nowMs)
            RunaTimelineModel.readRecordSchedule(records[d], rootObj, d, queue)
        }
        val activeSchedule = daySchedules.getValue(dayKey)
        val todaySchedule = daySchedules.getValue(RunaTimelineModel.DayKey.TODAY)
        val tomorrowSchedule = daySchedules.getValue(RunaTimelineModel.DayKey.TOMORROW)

        val previousIntervals = RunaScheduleRepository.getPreviousIntervalsForDate(
            appContext,
            queue,
            activeSchedule.date
        )
        val changedMap = if (previousIntervals != null) {
            RunaTimelineModel.findChangedIntervals(activeSchedule.intervals, previousIntervals)
        } else {
            emptyMap()
        }

        val heroData = RunaTimelineModel.computeHeroUiData(
            today = todaySchedule,
            tomorrow = tomorrowSchedule,
            fallbackUpdatedAt = fallbackUpdatedAt,
            nowMs = nowMs
        )

        _uiState.update {
            it.copy(
                daySchedule = activeSchedule,
                tomorrowSchedule = tomorrowSchedule,
                publishedDays = daySchedules.mapValues { entry -> entry.value.published },
                changedIntervals = changedMap,
                heroData = heroData,
                nowMs = nowMs,
                nowMinuteExact = RunaTimelineModel.currentKyivMinute(nowMs),
                lastUpdatedAtRaw = activeSchedule.updatedAt ?: fallbackUpdatedAt,
                lastSyncDiagText = RunaPrefs.lastSyncLabel(appContext) ?: it.lastSyncDiagText
            )
        }
    }

    fun onResume() {
        recomputeDerivedState(System.currentTimeMillis())
        if (System.currentTimeMillis() - lastFetchAtMs > 5_000L) {
            fetchLatest(manual = false)
        }
        RunaSyncWorker.enqueueFastRefresh(appContext)
    }

    fun selectDay(day: RunaTimelineModel.DayKey) {
        if (_uiState.value.selectedDay == day) return
        _uiState.update { it.copy(selectedDay = day) }
        recomputeDerivedState(System.currentTimeMillis())
    }

    fun openQueueDialog(open: Boolean) {
        _uiState.update { it.copy(showQueueDialog = open) }
    }

    fun openSettingsDialog(open: Boolean) {
        _uiState.update { it.copy(showSettingsDialog = open) }
    }

    fun selectQueue(queue: String) {
        if (queue !in RunaTimelineModel.QUEUE_NAMES) return
        RunaPrefs.setSelectedQueue(appContext, queue)
        val json = RunaPrefs.scheduleJson(appContext)
        if (!json.isNullOrBlank()) {
            val todayCal = RunaTimelineModel.kyivCalendar()
            val todayDate = RunaTimelineModel.formatKyivDate(todayCal)
            val tomorrowCal = (todayCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, 1)
            }
            val tomorrowDate = RunaTimelineModel.formatKyivDate(tomorrowCal)
            val todayFp = RunaTimelineModel.dayFingerprint(json, todayDate, queue)
            val tomorrowFp = RunaTimelineModel.dayFingerprint(json, tomorrowDate, queue)
            val (tomorrowPub, _) = RunaTimelineModel.dayOutagesSummary(json, tomorrowDate, queue)
            RunaPrefs.storeQueueDayFingerprints(appContext, queue, todayFp, tomorrowFp, tomorrowPub)
        }
        RunaNotifications.showStatus(appContext, queue)
        RunaAlarmScheduler.scheduleNext(appContext)
        _uiState.update { it.copy(selectedQueue = queue, showQueueDialog = false) }
        recomputeDerivedState(System.currentTimeMillis())
        if (System.currentTimeMillis() - lastFetchAtMs > 5_000L) {
            fetchLatest(manual = false)
        }
    }

    fun fetchLatest(manual: Boolean) {
        if (_uiState.value.isRefreshing) return
        if (manual) showToast("Оновлення графіка...")
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val result = RunaScheduleRepository.fetchLatest(appContext, manual)
            lastFetchAtMs = System.currentTimeMillis()
            records = RunaScheduleRepository.loadRecordsMap(appContext)
            recomputeDerivedState(lastFetchAtMs)
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    syncStatusText = result.statusText,
                    syncTone = result.tone,
                    lastSyncDiagText = result.lastSyncText
                )
            }
            result.toastMessage?.let { showToast(it) }
        }
    }

    fun setScheduleNotifyEnabled(enabled: Boolean) {
        RunaPrefs.setScheduleNotifyEnabled(appContext, enabled)
        _uiState.update { it.copy(notifyScheduleEnabled = enabled) }
        showToast(
            if (enabled) "Сповіщення про зміни графіка увімкнено"
            else "Сповіщення про зміни графіка вимкнено"
        )
    }

    fun setPowerEventsNotifyEnabled(enabled: Boolean) {
        RunaPrefs.setPowerEventNotifyEnabled(appContext, enabled)
        _uiState.update { it.copy(notifyPowerEventsEnabled = enabled) }
        showToast(
            if (enabled) "Сповіщення про світло увімкнено"
            else "Сповіщення про світло вимкнено"
        )
    }

    fun setWarn15MinEnabled(enabled: Boolean) {
        RunaPrefs.setWarn15MinEnabled(appContext, enabled)
        RunaAlarmScheduler.scheduleNext(appContext)
        _uiState.update { it.copy(warn15MinEnabled = enabled) }
        showToast(
            if (enabled) "Попередження за 15 хв увімкнено"
            else "Попередження за 15 хв вимкнено"
        )
    }

    fun sendTestNotification(): Boolean {
        if (!RunaNotifications.canPost(appContext)) {
            showToast("Надайте системний дозвіл на сповіщення")
            return false
        }
        RunaNotifications.showTestNotification(appContext, _uiState.value.selectedQueue)
        showToast("Тестове сповіщення надіслано")
        return true
    }

    fun shareSchedule(activityContext: Context) {
        val state = _uiState.value
        RunaShareCardRenderer.shareSchedule(
            context = activityContext,
            queue = state.selectedQueue,
            dayKey = state.selectedDay,
            schedule = state.daySchedule
        )
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2300L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }
}
