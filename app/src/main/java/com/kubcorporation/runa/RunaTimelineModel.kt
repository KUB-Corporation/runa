package com.kubcorporation.runa

import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

object RunaTimelineModel {
    val QUEUE_NAMES: List<String> = (1..6).flatMap { group ->
        listOf("$group.1", "$group.2")
    }

    enum class DayKey(val offset: Int, val label: String) {
        YESTERDAY(-1, "Вчора"),
        TODAY(0, "Сьогодні"),
        TOMORROW(1, "Завтра")
    }

    enum class SlotStatus(val label: String) {
        ON("Світло є"),
        OFF("Світла немає"),
        POSSIBLE("Можливе відключення"),
        UNKNOWN("Немає даних")
    }

    enum class IntervalPhase {
        PAST,
        CURRENT,
        FUTURE
    }

    data class Interval(
        val start: Int,
        val end: Int,
        val status: SlotStatus
    )

    data class DaySchedule(
        val date: String,
        val sourceStatus: String,
        val intervals: List<Interval>,
        val published: Boolean,
        val updatedAt: String?
    )

    data class VisualSegment(
        val start: Int,
        val end: Int,
        val status: SlotStatus,
        val vStartFrac: Float,
        val vEndFrac: Float,
        val changed: Boolean = false
    )

    data class BoundaryItem(
        val minute: Int,
        val frac: Float,
        val isPowerOn: Boolean,
        val priority: Int
    )

    data class LiveState(
        val hasSchedule: Boolean,
        val status: SlotStatus,
        val currentStart: Int,
        val currentEnd: Int,
        val nextChangeEpochMs: Long?,
        val nextChangeLabel: String?,
        val nextChangeIsOff: Boolean?,
        val nextChangeStatus: SlotStatus?,
        val nextOutageEpochMs: Long?,
        val nextOutageStartLabel: String?,
        val nextOutageEndLabel: String?,
        val boundaryEpochMs: Long,
        val elapsedMinutes: Int,
        val updatedAt: String?
    )

    data class HeroUiData(
        val status: SlotStatus,
        val statusText: String,
        val updatedText: String,
        val caption: String,
        val eventText: String,
        val countdownToEpochMs: Long?,
        val periodStartEpochMs: Long?,
        val periodEndEpochMs: Long?,
        val periodStartLabel: String,
        val periodEndLabel: String,
        val boundaryEpochMs: Long?
    )

    private val datePattern = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    fun kyivTimeZone(): TimeZone {
        val kyiv = TimeZone.getTimeZone("Europe/Kyiv")
        if (kyiv.id != "GMT") return kyiv
        return TimeZone.getTimeZone("Europe/Kiev")
    }

    fun kyivCalendar(epochMs: Long = System.currentTimeMillis()): Calendar {
        return Calendar.getInstance(kyivTimeZone(), Locale.US).apply {
            timeInMillis = epochMs
        }
    }

    fun formatKyivDate(cal: Calendar): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = kyivTimeZone()
        return fmt.format(cal.time)
    }

    fun targetDate(day: DayKey, nowMs: Long = System.currentTimeMillis()): String {
        val base = formatKyivDate(kyivCalendar(nowMs))
        return shiftDate(base, day.offset)
    }

    fun kyivHourOfDay(epochMs: Long = System.currentTimeMillis()): Int =
        kyivCalendar(epochMs).get(Calendar.HOUR_OF_DAY)

    fun nextKyivHourEpochMs(targetHour: Int, nowMs: Long = System.currentTimeMillis()): Long {
        val cal = kyivCalendar(nowMs).apply {
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMs) {
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.timeInMillis
    }

    fun currentKyivMinute(epochMs: Long = System.currentTimeMillis()): Float {
        val cal = kyivCalendar(epochMs)
        return cal.get(Calendar.HOUR_OF_DAY) * 60f +
            cal.get(Calendar.MINUTE) +
            cal.get(Calendar.SECOND) / 60f +
            cal.get(Calendar.MILLISECOND) / 60000f
    }

    fun formatTime(minute: Int, isEnd: Boolean = false): String {
        if (isEnd && minute == 1440) return "24:00"
        val normalized = ((minute % 1440) + 1440) % 1440
        return String.format(Locale.US, "%02d:%02d", normalized / 60, normalized % 60)
    }

    fun formatDuration(minutes: Float): String {
        val safe = max(0, minutes.roundToInt())
        val hours = safe / 60
        val mins = safe % 60
        return when {
            hours == 0 -> "$mins хв"
            mins == 0 -> "$hours год"
            else -> "$hours год $mins хв"
        }
    }

    fun formatDuration(minutes: Int): String = formatDuration(minutes.toFloat())

    fun formatIntervalCount(count: Int): String {
        val lastTwo = count % 100
        val last = count % 10
        val suffix = when {
            lastTwo in 11..14 -> "інтервалів"
            last == 1 -> "інтервал"
            last in 2..4 -> "інтервали"
            else -> "інтервалів"
        }
        return "$count $suffix"
    }

    fun intervalPhase(day: DayKey, interval: Interval, nowMinute: Float): IntervalPhase {
        return when {
            day == DayKey.YESTERDAY -> IntervalPhase.PAST
            day == DayKey.TOMORROW -> IntervalPhase.FUTURE
            interval.end <= nowMinute -> IntervalPhase.PAST
            interval.start <= nowMinute && nowMinute < interval.end -> IntervalPhase.CURRENT
            else -> IntervalPhase.FUTURE
        }
    }

    fun parseMinute(value: String?, isEnd: Boolean = false): Int? {
        if (value == null) return null
        val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(value.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (isEnd && hour == 24 && minute == 0) return 1440
        if (hour > 23 || minute > 59) return null
        return hour * 60 + minute
    }

    fun parseStatus(item: JSONObject): SlotStatus {
        val rawState = sequenceOf(
            item.optString("state", ""),
            item.optString("status", "")
        ).firstOrNull { it.isNotBlank() }?.trim()?.lowercase(Locale.US)

        if (rawState != null) {
            return when (rawState) {
                "on", "light", "true", "yes", "є" -> SlotStatus.ON
                "off", "dark", "false", "no", "немає" -> SlotStatus.OFF
                "possible", "maybe", "probable", "можливе", "можливе відключення" -> SlotStatus.POSSIBLE
                else -> SlotStatus.UNKNOWN
            }
        }
        if (item.has("on") && !item.isNull("on")) {
            return if (item.optBoolean("on", true)) SlotStatus.ON else SlotStatus.OFF
        }
        return SlotStatus.UNKNOWN
    }

    fun normalizeIntervals(
        rawIntervals: JSONArray?,
        outages: JSONArray? = null,
        sourceStatus: String = ""
    ): List<Interval> {
        val parsed = mutableListOf<Interval>()

        if (rawIntervals != null && rawIntervals.length() > 0) {
            for (i in 0 until rawIntervals.length()) {
                val item = rawIntervals.optJSONObject(i) ?: continue
                val startStr = item.optString("from", item.optString("start", ""))
                val endStr = item.optString("to", item.optString("end", ""))
                val start = parseMinute(startStr, false) ?: continue
                var end = parseMinute(endStr, true) ?: continue
                if (end == 0 && start > 0) end = 1440
                if (start < 0 || end > 1440 || start >= end) continue
                parsed.add(Interval(start, end, parseStatus(item)))
            }
        } else if (outages != null) {
            val outageSlots = mutableListOf<Pair<Int, Int>>()
            for (i in 0 until outages.length()) {
                val item = outages.optJSONObject(i) ?: continue
                val start = parseMinute(item.optString("from", item.optString("start", "")), false) ?: continue
                var end = parseMinute(item.optString("to", item.optString("end", "")), true) ?: continue
                if (end == 0 && start > 0) end = 1440
                if (start >= 0 && end <= 1440 && end > start) {
                    outageSlots.add(start to end)
                }
            }
            outageSlots.sortBy { it.first }
            var cursor = 0
            for ((oStart, oEnd) in outageSlots) {
                val clampedStart = maxOf(oStart, cursor)
                if (clampedStart > cursor) {
                    parsed.add(Interval(cursor, clampedStart, SlotStatus.ON))
                }
                if (oEnd > clampedStart) {
                    parsed.add(Interval(clampedStart, oEnd, SlotStatus.OFF))
                    cursor = oEnd
                }
            }
            if (cursor < 1440) {
                parsed.add(Interval(cursor, 1440, SlotStatus.ON))
            }
        }

        if (parsed.isEmpty() && sourceStatus == "no_outages") {
            return listOf(Interval(0, 1440, SlotStatus.ON))
        }

        parsed.sortWith(compareBy<Interval> { it.start }.thenBy { it.end })
        val merged = mutableListOf<Interval>()
        for (item in parsed) {
            val prev = merged.lastOrNull()
            if (prev == null) {
                merged.add(item)
            } else if (item.start <= prev.end && previousStatusMatches(prev.status, item.status)) {
                merged[merged.lastIndex] = prev.copy(end = maxOf(prev.end, item.end))
            } else {
                val clampedStart = maxOf(item.start, prev.end)
                if (clampedStart < item.end) {
                    merged.add(item.copy(start = clampedStart))
                }
            }
        }
        return merged
    }

    private fun previousStatusMatches(a: SlotStatus, b: SlotStatus): Boolean = a == b

    fun collectDayRecords(root: JSONObject): Map<String, JSONObject> {
        val map = linkedMapOf<String, JSONObject>()

        fun putRecord(obj: JSONObject?, fallbackDate: String?) {
            if (obj == null) return
            val d = obj.optString("date", "").ifBlank { fallbackDate.orEmpty() }
            if (!datePattern.matches(d)) return
            val copy = JSONObject(obj.toString())
            copy.put("date", d)
            if (!copy.has("updatedAt") && root.has("updatedAt")) {
                copy.put("updatedAt", root.optString("updatedAt", ""))
            }
            val hasQueues = (copy.optJSONObject("queues")?.length() ?: 0) > 0
            if (!copy.has("sourceStatus") && (obj === root || hasQueues) && root.has("sourceStatus")) {
                copy.put("sourceStatus", root.optString("sourceStatus", ""))
            }
            map[d] = copy
        }

        val rootDate = root.optString("date", "")
        putRecord(root, rootDate)

        val baseDate = if (datePattern.matches(rootDate)) rootDate else formatKyivDate(kyivCalendar())
        val dayOffsets = mapOf("yesterday" to -1, "today" to 0, "tomorrow" to 1)
        for ((key, offset) in dayOffsets) {
            val sub = root.optJSONObject(key) ?: continue
            putRecord(sub, shiftDate(baseDate, offset))
        }

        val daysArr = root.optJSONArray("days")
        if (daysArr != null) {
            for (i in 0 until daysArr.length()) {
                putRecord(daysArr.optJSONObject(i), null)
            }
        } else {
            val daysObj = root.optJSONObject("days")
            if (daysObj != null) {
                val keys = daysObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    putRecord(daysObj.optJSONObject(k), k)
                }
            }
        }

        val topKeys = root.keys()
        while (topKeys.hasNext()) {
            val k = topKeys.next()
            if (datePattern.matches(k)) {
                putRecord(root.optJSONObject(k), k)
            }
        }
        return map
    }

    private fun shiftDate(dateStr: String, offsetDays: Int): String {
        val parts = dateStr.split("-")
        if (parts.size != 3) return dateStr
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 12, 0, 0)
            add(Calendar.DAY_OF_MONTH, offsetDays)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(cal.time)
    }

    fun parseIsoTimestampMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val clean = raw.trim()
        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSX",
            "yyyy-MM-dd'T'HH:mm:ssX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US)
                if (pattern.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                val parsed = sdf.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
            }
        }
        return 0L
    }

    fun formatUpdatedClock(updatedAt: String?): String {
        if (updatedAt.isNullOrBlank()) return ""
        val ms = parseIsoTimestampMs(updatedAt)
        if (ms > 0L) {
            val out = SimpleDateFormat("HH:mm", Locale.US)
            out.timeZone = kyivTimeZone()
            return out.format(Date(ms))
        }
        val clean = updatedAt.trim()
        return if (clean.length >= 16) clean.substring(11, 16) else ""
    }

    fun payloadUpdatedAtMs(root: JSONObject?): Long {
        if (root == null) return 0L
        var best = parseIsoTimestampMs(root.optString("updatedAt", ""))
        for (key in listOf("today", "tomorrow", "yesterday")) {
            val sub = root.optJSONObject(key) ?: continue
            val ts = parseIsoTimestampMs(sub.optString("updatedAt", ""))
            if (ts > best) best = ts
        }
        return best
    }

    fun payloadLatestDate(root: JSONObject?): String {
        if (root == null) return ""
        val candidates = mutableListOf<String>()
        listOf(
            root.optString("date", ""),
            root.optJSONObject("today")?.optString("date", "").orEmpty(),
            root.optJSONObject("tomorrow")?.optString("date", "").orEmpty()
        ).forEach { if (datePattern.matches(it)) candidates.add(it) }
        val daysArr = root.optJSONArray("days")
        if (daysArr != null) {
            for (i in 0 until daysArr.length()) {
                val d = daysArr.optJSONObject(i)?.optString("date", "").orEmpty()
                if (datePattern.matches(d)) candidates.add(d)
            }
        }
        return candidates.maxOrNull().orEmpty()
    }

    fun isPayloadFresher(candidateJson: String?, currentJson: String?): Boolean {
        if (candidateJson.isNullOrBlank()) return false
        if (currentJson.isNullOrBlank()) return true
        return try {
            val cand = JSONObject(candidateJson)
            val curr = JSONObject(currentJson)
            val candTs = payloadUpdatedAtMs(cand)
            val currTs = payloadUpdatedAtMs(curr)
            if (candTs != currTs) return candTs > currTs
            val candDate = payloadLatestDate(cand)
            val currDate = payloadLatestDate(curr)
            candDate >= currDate
        } catch (_: Exception) {
            false
        }
    }

    fun readDaySchedule(json: String?, date: String, queue: String): DaySchedule {
        if (json.isNullOrBlank()) {
            return DaySchedule(date, "", emptyList(), false, null)
        }
        return try {
            val root = JSONObject(json)
            val records = collectDayRecords(root)
            val record = records[date] ?: return DaySchedule(
                date,
                "",
                emptyList(),
                false,
                root.optString("updatedAt", "").ifBlank { null }
            )
            readRecordSchedule(record, root, date, queue)
        } catch (_: Exception) {
            DaySchedule(date, "", emptyList(), false, null)
        }
    }

    fun readRecordSchedule(record: JSONObject?, root: JSONObject?, date: String, queue: String): DaySchedule {
        if (record == null) {
            return DaySchedule(date, "", emptyList(), false, root?.optString("updatedAt", "")?.ifBlank { null })
        }
        val sourceStatus = record.optString("sourceStatus", root?.optString("sourceStatus", "").orEmpty())
        val queueObj = record.optJSONObject("queues")?.optJSONObject(queue)
        val rawTimeline = queueObj?.optJSONArray("timeline") ?: queueObj?.optJSONArray("intervals")
        val rawOutages = queueObj?.optJSONArray("outages")
        val intervals = normalizeIntervals(rawTimeline, rawOutages, sourceStatus)
        val published = (sourceStatus == "live" || sourceStatus == "no_outages") && intervals.isNotEmpty()
        val updatedAt = record.optString("updatedAt", root?.optString("updatedAt", "").orEmpty()).ifBlank { null }
        return DaySchedule(date, sourceStatus, intervals, published, updatedAt)
    }

    fun findChangedIntervals(
        currentIntervals: List<Interval>,
        previousIntervals: List<Interval>?
    ): Map<Int, Interval?> {
        val changes = linkedMapOf<Int, Interval?>()
        if (previousIntervals == null) return changes
        val usedPrevious = HashSet<Int>()
        val unmatched = mutableListOf<Pair<Int, Interval>>()

        for ((index, current) in currentIntervals.withIndex()) {
            val exact = previousIntervals.indexOfFirst { prev ->
                false
            }
            var exactIdx = -1
            for (prevIdx in previousIntervals.indices) {
                if (prevIdx in usedPrevious) continue
                val prev = previousIntervals[prevIdx]
                if (current.start == prev.start && current.end == prev.end && current.status == prev.status) {
                    exactIdx = prevIdx
                    break
                }
            }
            if (exactIdx >= 0) {
                usedPrevious.add(exactIdx)
            } else {
                unmatched.add(index to current)
            }
            @Suppress("UNUSED_VARIABLE") val unused = exact
        }

        for ((index, current) in unmatched) {
            var bestIndex = -1
            var bestOverlap = -1
            for (prevIdx in previousIntervals.indices) {
                if (prevIdx in usedPrevious) continue
                val prev = previousIntervals[prevIdx]
                val overlap = max(0, min(current.end, prev.end) - max(current.start, prev.start))
                if (overlap > bestOverlap) {
                    bestIndex = prevIdx
                    bestOverlap = overlap
                }
            }
            if (bestIndex >= 0) {
                usedPrevious.add(bestIndex)
                changes[index] = previousIntervals[bestIndex]
            } else {
                changes[index] = null
            }
        }
        return changes
    }

    fun computeVisualSegments(
        intervals: List<Interval>,
        changedRanges: Set<Pair<Int, Int>> = emptySet()
    ): List<VisualSegment> {
        val slots = mutableListOf<Interval>()
        var cursor = 0
        for (item in intervals) {
            if (item.start > cursor) {
                slots.add(Interval(cursor, item.start, SlotStatus.UNKNOWN))
            }
            slots.add(item)
            cursor = item.end
        }
        if (cursor < 1440) {
            slots.add(Interval(cursor, 1440, SlotStatus.UNKNOWN))
        }
        if (slots.isEmpty()) {
            return listOf(VisualSegment(0, 1440, SlotStatus.UNKNOWN, 0f, 1f, false))
        }
        if (slots.size == 1) {
            val s = slots[0]
            return listOf(VisualSegment(s.start, s.end, s.status, 0f, 1f, (s.start to s.end) in changedRanges))
        }

        val n = slots.size
        val minFrac = min(0.135f, 0.82f / n.toFloat())
        val rawFracs = FloatArray(n) { idx -> (slots[idx].end - slots[idx].start) / 1440f }
        var deficits = 0f
        var excesses = 0f
        for (r in rawFracs) {
            if (r < minFrac) deficits += (minFrac - r)
            else excesses += (r - minFrac)
        }

        val visualFracs = FloatArray(n) { idx ->
            val r = rawFracs[idx]
            if (deficits <= 0f || excesses <= 0f) r
            else if (r < minFrac) minFrac
            else r - deficits * ((r - minFrac) / excesses)
        }

        var acc = 0f
        return slots.mapIndexed { idx, slot ->
            val vStart = acc
            acc = if (idx == n - 1) 1f else acc + visualFracs[idx]
            VisualSegment(
                start = slot.start,
                end = slot.end,
                status = slot.status,
                vStartFrac = vStart,
                vEndFrac = acc,
                changed = (slot.start to slot.end) in changedRanges
            )
        }
    }

    fun interpolateVisualFrac(segments: List<VisualSegment>, minute: Float): Float {
        if (segments.isEmpty()) return (minute / 1440f).coerceIn(0f, 1f)
        if (minute <= 0f) return 0f
        if (minute >= 1440f) return 1f
        for (seg in segments) {
            if (minute >= seg.start && minute <= seg.end) {
                val span = max(1, seg.end - seg.start).toFloat()
                val t = (minute - seg.start) / span
                return seg.vStartFrac + t * (seg.vEndFrac - seg.vStartFrac)
            }
        }
        return (minute / 1440f).coerceIn(0f, 1f)
    }

    fun buildBoundaryItems(visualSegments: List<VisualSegment>, published: Boolean): List<BoundaryItem> {
        if (!published || visualSegments.isEmpty()) {
            return listOf(0, 360, 720, 1080, 1440).mapIndexed { idx, minute ->
                BoundaryItem(
                    minute = minute,
                    frac = minute / 1440f,
                    isPowerOn = false,
                    priority = if (idx == 0 || idx == 4) 1 else 2
                )
            }
        }
        val items = mutableListOf<BoundaryItem>()
        items.add(BoundaryItem(minute = 0, frac = 0f, isPowerOn = false, priority = 1))
        for (i in 1 until visualSegments.size) {
            val prev = visualSegments[i - 1]
            val curr = visualSegments[i]
            val isPowerOn = (prev.status == SlotStatus.OFF || prev.status == SlotStatus.POSSIBLE) && curr.status == SlotStatus.ON
            items.add(BoundaryItem(minute = curr.start, frac = curr.vStartFrac, isPowerOn = isPowerOn, priority = 2))
        }
        items.add(BoundaryItem(minute = 1440, frac = 1f, isPowerOn = false, priority = 1))
        return items
    }

    fun dayFingerprint(json: String?, date: String, queue: String): String? {
        val schedule = readDaySchedule(json, date, queue)
        if (!schedule.published) return null
        val raw = buildString {
            append(schedule.date)
            append('|')
            append(schedule.sourceStatus)
            for (slot in schedule.intervals) {
                append('|')
                append(slot.start)
                append('-')
                append(slot.end)
                append(':')
                append(slot.status.name)
            }
        }
        return sha256(raw)
    }

    fun dayScheduleChanged(previousFingerprint: String?, currentFingerprint: String?): Boolean =
        previousFingerprint != currentFingerprint &&
            (previousFingerprint != null || currentFingerprint != null)

    fun dayOutagesSummary(json: String?, date: String, queue: String): Pair<Boolean, String> {
        val schedule = readDaySchedule(json, date, queue)
        if (!schedule.published) return false to ""
        val outages = schedule.intervals.filter {
            it.status == SlotStatus.OFF || it.status == SlotStatus.POSSIBLE
        }
        if (outages.isEmpty()) {
            return true to "Відключень не заплановано"
        }
        val ranges = outages.joinToString(", ") {
            "${formatTime(it.start)}–${formatTime(it.end, it.end == 1440)}"
        }
        return true to "Вимкнення: $ranges"
    }

    private fun epochForKyivMinute(dayStartCal: Calendar, minuteOfDay: Int): Long {
        val cal = (dayStartCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, minuteOfDay)
        }
        return cal.timeInMillis
    }

    fun computeLiveState(json: String?, queue: String, nowMs: Long = System.currentTimeMillis()): LiveState {
        val todayCal = kyivCalendar(nowMs)
        val todayDate = formatKyivDate(todayCal)
        val tomorrowCal = (todayCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        val tomorrowDate = formatKyivDate(tomorrowCal)
        val tomorrowMidnightMs = tomorrowCal.timeInMillis

        val today = readDaySchedule(json, todayDate, queue)
        val tomorrow = readDaySchedule(json, tomorrowDate, queue)
        val nowMinute = todayCal.get(Calendar.HOUR_OF_DAY) * 60 + todayCal.get(Calendar.MINUTE)

        if (!today.published) {
            return LiveState(
                hasSchedule = false,
                status = SlotStatus.UNKNOWN,
                currentStart = 0,
                currentEnd = 1440,
                nextChangeEpochMs = null,
                nextChangeLabel = null,
                nextChangeIsOff = null,
                nextChangeStatus = null,
                nextOutageEpochMs = null,
                nextOutageStartLabel = null,
                nextOutageEndLabel = null,
                boundaryEpochMs = tomorrowMidnightMs,
                elapsedMinutes = 0,
                updatedAt = today.updatedAt
            )
        }

        val currentIdx = today.intervals.indexOfFirst { it.start <= nowMinute && nowMinute < it.end }
        if (currentIdx < 0) {
            val nextToday = today.intervals.firstOrNull { it.start > nowMinute }
            val boundaryMs = if (nextToday != null) {
                epochForKyivMinute(todayCal, nextToday.start)
            } else {
                tomorrowMidnightMs
            }
            return LiveState(
                hasSchedule = false,
                status = SlotStatus.UNKNOWN,
                currentStart = nowMinute,
                currentEnd = nextToday?.start ?: 1440,
                nextChangeEpochMs = null,
                nextChangeLabel = null,
                nextChangeIsOff = null,
                nextChangeStatus = null,
                nextOutageEpochMs = null,
                nextOutageStartLabel = null,
                nextOutageEndLabel = null,
                boundaryEpochMs = boundaryMs,
                elapsedMinutes = 0,
                updatedAt = today.updatedAt
            )
        }

        val current = today.intervals[currentIdx]

        var nextChangeEpochMs: Long? = null
        var nextChangeLabel: String? = null
        var nextChangeIsOff: Boolean? = null
        var nextChangeStatus: SlotStatus? = null

        if (current.end < 1440) {
            val nextInterval = today.intervals.getOrNull(currentIdx + 1)
            nextChangeEpochMs = epochForKyivMinute(todayCal, current.end)
            nextChangeLabel = formatTime(current.end, false)
            nextChangeStatus = nextInterval?.status
            nextChangeIsOff = when (nextInterval?.status) {
                SlotStatus.OFF, SlotStatus.POSSIBLE -> true
                SlotStatus.ON -> false
                else -> current.status == SlotStatus.ON
            }
        } else if (tomorrow.published && tomorrow.intervals.isNotEmpty()) {
            var cursor = 0
            var changeMinuteTomorrow: Int? = null
            var nextStatusTomorrow: SlotStatus? = null
            for (item in tomorrow.intervals) {
                if (item.start > cursor) {
                    changeMinuteTomorrow = cursor
                    nextStatusTomorrow = SlotStatus.UNKNOWN
                    break
                }
                if (item.status != current.status) {
                    changeMinuteTomorrow = item.start
                    nextStatusTomorrow = item.status
                    break
                }
                cursor = item.end
            }
            if (changeMinuteTomorrow != null && nextStatusTomorrow != SlotStatus.UNKNOWN) {
                nextChangeEpochMs = epochForKyivMinute(tomorrowCal, changeMinuteTomorrow)
                nextChangeLabel = formatTime(changeMinuteTomorrow, changeMinuteTomorrow == 1440)
                nextChangeStatus = nextStatusTomorrow
                nextChangeIsOff = when (nextStatusTomorrow) {
                    SlotStatus.OFF, SlotStatus.POSSIBLE -> true
                    SlotStatus.ON -> false
                    else -> current.status == SlotStatus.ON
                }
            }
        }

        val boundaryMs = nextChangeEpochMs ?: epochForKyivMinute(todayCal, current.end)

        var nextOutageEpochMs: Long? = null
        var nextOutageStartLabel: String? = null
        var nextOutageEndLabel: String? = null

        val nextOutageToday = today.intervals.firstOrNull {
            it.start > nowMinute && (it.status == SlotStatus.OFF || it.status == SlotStatus.POSSIBLE)
        }
        if (nextOutageToday != null) {
            nextOutageEpochMs = epochForKyivMinute(todayCal, nextOutageToday.start)
            nextOutageStartLabel = formatTime(nextOutageToday.start, false)
            val endMin = if (nextOutageToday.end == 1440 && tomorrow.published) {
                val cont = tomorrow.intervals.firstOrNull { it.start == 0 && it.status == nextOutageToday.status }
                cont?.end ?: 1440
            } else {
                nextOutageToday.end
            }
            nextOutageEndLabel = formatTime(endMin, endMin == 1440)
        } else if (tomorrow.published) {
            val firstTomorrowOutage = tomorrow.intervals.firstOrNull {
                (it.status == SlotStatus.OFF || it.status == SlotStatus.POSSIBLE) &&
                    !(it.start == 0 && (current.status == SlotStatus.OFF || current.status == SlotStatus.POSSIBLE) && current.end == 1440)
            }
            if (firstTomorrowOutage != null) {
                nextOutageEpochMs = epochForKyivMinute(tomorrowCal, firstTomorrowOutage.start)
                nextOutageStartLabel = formatTime(firstTomorrowOutage.start, false)
                nextOutageEndLabel = formatTime(firstTomorrowOutage.end, firstTomorrowOutage.end == 1440)
            }
        }

        return LiveState(
            hasSchedule = current.status != SlotStatus.UNKNOWN,
            status = current.status,
            currentStart = current.start,
            currentEnd = current.end,
            nextChangeEpochMs = nextChangeEpochMs,
            nextChangeLabel = nextChangeLabel,
            nextChangeIsOff = nextChangeIsOff,
            nextChangeStatus = nextChangeStatus,
            nextOutageEpochMs = nextOutageEpochMs,
            nextOutageStartLabel = nextOutageStartLabel,
            nextOutageEndLabel = nextOutageEndLabel,
            boundaryEpochMs = boundaryMs,
            elapsedMinutes = maxOf(0, nowMinute - current.start),
            updatedAt = today.updatedAt
        )
    }

    fun computeHeroUiData(
        today: DaySchedule,
        tomorrow: DaySchedule,
        fallbackUpdatedAt: String?,
        nowMs: Long = System.currentTimeMillis()
    ): HeroUiData {
        if (!today.published) {
            return HeroUiData(
                status = SlotStatus.UNKNOWN,
                statusText = SlotStatus.UNKNOWN.label,
                updatedText = "",
                caption = "Очікування оновлення графіка",
                eventText = "Графік ще не завантажено",
                countdownToEpochMs = null,
                periodStartEpochMs = null,
                periodEndEpochMs = null,
                periodStartLabel = "—",
                periodEndLabel = "—",
                boundaryEpochMs = null
            )
        }

        val nowMinute = currentKyivMinute(nowMs)
        val currentInterval = today.intervals.firstOrNull { it.start <= nowMinute && nowMinute < it.end }
        if (currentInterval == null || currentInterval.status == SlotStatus.UNKNOWN) {
            return HeroUiData(
                status = SlotStatus.UNKNOWN,
                statusText = SlotStatus.UNKNOWN.label,
                updatedText = "",
                caption = "Очікування оновлення графіка",
                eventText = "Графік ще не завантажено",
                countdownToEpochMs = null,
                periodStartEpochMs = null,
                periodEndEpochMs = null,
                periodStartLabel = "—",
                periodEndLabel = "—",
                boundaryEpochMs = null
            )
        }

        // Midnight continuity matching schedule-view.js resolveMidnightContinuity
        var hasNextChange = false
        var minutesUntilChange = 1440
        var nextChangeLabel: String? = null
        var nextStatus: SlotStatus? = null
        var nextDurationMinutes: Int? = null
        var totalEndMinuteFromTodayStart = 1440
        var totalEndLabel = "24:00"

        if (currentInterval.end < 1440) {
            val nextToday = today.intervals.firstOrNull { it.start >= currentInterval.end }
            hasNextChange = true
            minutesUntilChange = currentInterval.end
            nextChangeLabel = formatTime(currentInterval.end, false)
            nextStatus = nextToday?.status ?: if (currentInterval.status == SlotStatus.ON) SlotStatus.OFF else SlotStatus.ON
            nextDurationMinutes = nextToday?.let { it.end - it.start }
            totalEndMinuteFromTodayStart = currentInterval.end
            totalEndLabel = formatTime(currentInterval.end, false)
        } else if (tomorrow.published && tomorrow.intervals.isNotEmpty()) {
            var cursor = 0
            var changeMinuteTomorrow: Int? = null
            var nextTomorrow: Interval? = null
            for (item in tomorrow.intervals) {
                if (item.start > cursor) {
                    changeMinuteTomorrow = cursor
                    nextTomorrow = Interval(cursor, item.start, SlotStatus.UNKNOWN)
                    break
                }
                if (item.status != currentInterval.status) {
                    changeMinuteTomorrow = item.start
                    nextTomorrow = item
                    break
                }
                cursor = item.end
            }
            if (changeMinuteTomorrow != null) {
                hasNextChange = true
                minutesUntilChange = 1440 + changeMinuteTomorrow
                nextChangeLabel = formatTime(changeMinuteTomorrow, changeMinuteTomorrow == 1440)
                nextStatus = nextTomorrow?.status ?: SlotStatus.UNKNOWN
                nextDurationMinutes = nextTomorrow?.let { it.end - it.start }
                totalEndMinuteFromTodayStart = 1440 + changeMinuteTomorrow
                totalEndLabel = formatTime(changeMinuteTomorrow, changeMinuteTomorrow == 1440)
            }
        }

        val boundaryEpochMs = nowMs + ((currentInterval.end - nowMinute) * 60_000f).toLong()
        val countdownToEpochMs = if (hasNextChange) {
            nowMs + ((minutesUntilChange - nowMinute) * 60_000f).toLong()
        } else {
            null
        }
        val periodStartEpochMs = nowMs + ((currentInterval.start - nowMinute) * 60_000f).toLong()
        val periodEndEpochMs = nowMs + ((totalEndMinuteFromTodayStart - nowMinute) * 60_000f).toLong()

        val caption: String
        val eventText: String
        when (currentInterval.status) {
            SlotStatus.OFF -> {
                val elapsed = max(0f, nowMinute - currentInterval.start)
                val remaining = max(0f, totalEndMinuteFromTodayStart - nowMinute)
                caption = if (hasNextChange) {
                    "Без світла вже ${formatDuration(elapsed)} · залишилось ${formatDuration(remaining)}"
                } else {
                    "Без світла вже ${formatDuration(elapsed)} · до кінця доби"
                }
                eventText = if (hasNextChange) {
                    "Увімкнення о $nextChangeLabel"
                } else {
                    "Дані після 24:00 відсутні"
                }
            }
            SlotStatus.POSSIBLE -> {
                val remaining = max(0f, totalEndMinuteFromTodayStart - nowMinute)
                caption = if (hasNextChange) {
                    "Імовірна зона відключення · ще ${formatDuration(remaining)}"
                } else {
                    "Імовірна зона до кінця доби"
                }
                eventText = if (hasNextChange) {
                    "${if (nextStatus == SlotStatus.ON) "Світло є" else "Зміна"} з $nextChangeLabel"
                } else {
                    "Дані після 24:00 відсутні"
                }
            }
            SlotStatus.ON, SlotStatus.UNKNOWN -> {
                if (hasNextChange) {
                    val durPart = nextDurationMinutes?.let { " · триватиме ${formatDuration(it)}" }.orEmpty()
                    caption = if (nextStatus == SlotStatus.POSSIBLE) {
                        "Можливе вимкнення$durPart"
                    } else {
                        "Наступне вимкнення$durPart"
                    }
                    eventText = if (nextStatus == SlotStatus.POSSIBLE) {
                        "Можливе вимкнення о $nextChangeLabel"
                    } else {
                        "Вимкнення о $nextChangeLabel"
                    }
                } else {
                    caption = if (tomorrow.published) {
                        "Відключень на найближчу добу немає"
                    } else {
                        "Поточний графік до кінця доби"
                    }
                    eventText = if (tomorrow.published) {
                        "Світло без обмежень"
                    } else {
                        "Дані після 24:00 відсутні"
                    }
                }
            }
        }

        val updatedClock = formatUpdatedClock(today.updatedAt ?: fallbackUpdatedAt)
        val updatedText = if (updatedClock.isNotBlank()) "Оновлено о $updatedClock" else "Оновлено щойно"

        return HeroUiData(
            status = currentInterval.status,
            statusText = currentInterval.status.label,
            updatedText = updatedText,
            caption = caption,
            eventText = eventText,
            countdownToEpochMs = countdownToEpochMs,
            periodStartEpochMs = periodStartEpochMs,
            periodEndEpochMs = periodEndEpochMs,
            periodStartLabel = formatTime(currentInterval.start),
            periodEndLabel = totalEndLabel,
            boundaryEpochMs = boundaryEpochMs
        )
    }

    fun scheduleFingerprint(json: String): String {
        val canonical = try {
            val root = JSONObject(json)
            val records = collectDayRecords(root)
            val sortedDates = records.keys.sorted()
            val snapshot = JSONArray()
            for (date in sortedDates) {
                val record = records[date] ?: continue
                val sourceStatus = record.optString("sourceStatus", root.optString("sourceStatus", ""))
                val dayEntry = JSONObject()
                dayEntry.put("date", date)
                dayEntry.put("sourceStatus", sourceStatus)

                val queuesObj = record.optJSONObject("queues")
                val normalizedQueues = JSONObject()
                if (queuesObj != null) {
                    val queueNames = mutableListOf<String>()
                    val it = queuesObj.keys()
                    while (it.hasNext()) queueNames.add(it.next())
                    queueNames.sort()
                    for (q in queueNames) {
                        val qObj = queuesObj.optJSONObject(q) ?: continue
                        val intervals = normalizeIntervals(
                            qObj.optJSONArray("timeline") ?: qObj.optJSONArray("intervals"),
                            qObj.optJSONArray("outages"),
                            sourceStatus
                        )
                        val arr = JSONArray()
                        for (slot in intervals) {
                            arr.put("${slot.start}-${slot.end}:${slot.status.name}")
                        }
                        normalizedQueues.put(q, arr)
                    }
                }
                dayEntry.put("queues", normalizedQueues)
                snapshot.put(dayEntry)
            }
            snapshot.toString()
        } catch (_: Exception) {
            json
        }
        return sha256(canonical)
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
