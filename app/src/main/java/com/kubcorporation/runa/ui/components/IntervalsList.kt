package com.kubcorporation.runa.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubcorporation.runa.RunaTimelineModel
import com.kubcorporation.runa.ui.theme.RunaColors

@Composable
fun IntervalsSection(
    dayKey: RunaTimelineModel.DayKey,
    intervals: List<RunaTimelineModel.Interval>,
    changedIntervals: Map<Int, RunaTimelineModel.Interval?>,
    nowMinuteExact: Float,
    twoColumns: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("intervals_section")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "ДЕТАЛІЗАЦІЯ ДОБИ",
                    style = MaterialTheme.typography.labelSmall.copy(color = RunaColors.Muted)
                )
                Text(
                    text = "Інтервали",
                    style = MaterialTheme.typography.titleMedium.copy(color = RunaColors.TextMain)
                )
            }
            Text(
                text = RunaTimelineModel.formatIntervalCount(intervals.size),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = RunaColors.Muted,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        IntervalsGrid(
            dayKey = dayKey,
            intervals = intervals,
            changedIntervals = changedIntervals,
            nowMinuteExact = nowMinuteExact,
            twoColumns = twoColumns
        )
    }
}

@Composable
fun IntervalsGrid(
    dayKey: RunaTimelineModel.DayKey,
    intervals: List<RunaTimelineModel.Interval>,
    changedIntervals: Map<Int, RunaTimelineModel.Interval?>,
    nowMinuteExact: Float,
    twoColumns: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (twoColumns) {
            val rows = intervals.withIndex().chunked(2)
            for (pair in rows) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (indexed in pair) {
                        IntervalRowCard(
                            interval = indexed.value,
                            previousInterval = changedIntervals[indexed.index],
                            isChanged = indexed.index in changedIntervals,
                            phase = RunaTimelineModel.intervalPhase(dayKey, indexed.value, nowMinuteExact),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            for ((index, interval) in intervals.withIndex()) {
                IntervalRowCard(
                    interval = interval,
                    previousInterval = changedIntervals[index],
                    isChanged = index in changedIntervals,
                    phase = RunaTimelineModel.intervalPhase(dayKey, interval, nowMinuteExact),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun IntervalRowCard(
    interval: RunaTimelineModel.Interval,
    previousInterval: RunaTimelineModel.Interval?,
    isChanged: Boolean,
    phase: RunaTimelineModel.IntervalPhase,
    modifier: Modifier = Modifier
) {
    val isPast = phase == RunaTimelineModel.IntervalPhase.PAST
    val isCurrent = phase == RunaTimelineModel.IntervalPhase.CURRENT

    val bgColor = when {
        interval.status == RunaTimelineModel.SlotStatus.OFF && !isPast -> RunaColors.PowerOffSoft
        interval.status == RunaTimelineModel.SlotStatus.POSSIBLE && !isPast -> RunaColors.PowerPossibleSoft
        else -> RunaColors.BgSurface
    }
    val borderColor = when {
        isCurrent -> RunaColors.AccentBorder
        interval.status == RunaTimelineModel.SlotStatus.OFF && !isPast -> RunaColors.PowerOffBorder
        interval.status == RunaTimelineModel.SlotStatus.POSSIBLE && !isPast -> RunaColors.PowerPossibleBorder
        isChanged -> RunaColors.AccentBorder
        else -> RunaColors.GlassBorder
    }
    val dotColor = when (interval.status) {
        RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOn
        RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOff
        RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossible
        RunaTimelineModel.SlotStatus.UNKNOWN -> RunaColors.PowerUnknown
    }

    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .alpha(if (isPast) 0.56f else 1f)
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
    ) {
        if (isCurrent) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(RunaColors.Accent)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "${RunaTimelineModel.formatTime(interval.start)} — ${RunaTimelineModel.formatTime(interval.end, interval.end == 1440)}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = RunaColors.TextMain,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        text = RunaTimelineModel.formatDuration(interval.end - interval.start),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RunaColors.Muted,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
                if (previousInterval != null) {
                    Text(
                        text = "було ${RunaTimelineModel.formatTime(previousInterval.start)} — ${RunaTimelineModel.formatTime(previousInterval.end, previousInterval.end == 1440)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RunaColors.Muted,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.LineThrough,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCurrent) {
                    PillBadge("Зараз")
                }
                if (isChanged) {
                    PillBadge("Змінено")
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = interval.status.label,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = RunaColors.TextSoft,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PillBadge(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(RunaColors.AccentSoft)
            .border(1.dp, RunaColors.AccentBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = RunaColors.Accent,
                fontSize = 10.sp,
                letterSpacing = 0.2.sp
            )
        )
    }
}
