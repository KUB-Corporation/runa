package com.kubcorporation.runa.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubcorporation.runa.RunaTimelineModel
import com.kubcorporation.runa.ui.theme.ManropeFontFamily
import com.kubcorporation.runa.ui.theme.RunaColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimelineCard(
    eyebrow: String,
    titlePrefix: String,
    titleHighlight: String,
    rightBadgeText: String,
    dayKey: RunaTimelineModel.DayKey,
    schedule: RunaTimelineModel.DaySchedule,
    changedIntervals: Map<Int, RunaTimelineModel.Interval?>,
    nowMinuteExact: Float,
    showLegend: Boolean = true,
    modifier: Modifier = Modifier
) {
    val changedRanges = remember(schedule, changedIntervals) {
        changedIntervals.keys.mapNotNull { idx ->
            schedule.intervals.getOrNull(idx)?.let { it.start to it.end }
        }.toSet()
    }
    val visualSegments = remember(schedule, changedRanges) {
        if (schedule.published && schedule.intervals.isNotEmpty()) {
            RunaTimelineModel.computeVisualSegments(schedule.intervals, changedRanges)
        } else {
            listOf(RunaTimelineModel.VisualSegment(0, 1440, RunaTimelineModel.SlotStatus.UNKNOWN, 0f, 1f))
        }
    }
    val boundaryItems = remember(visualSegments, schedule.published) {
        RunaTimelineModel.buildBoundaryItems(visualSegments, schedule.published)
    }

    var selectedSegment by remember(schedule.date, dayKey) {
        mutableStateOf<RunaTimelineModel.VisualSegment?>(null)
    }

    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RunaColors.BgSurface)
            .border(1.dp, RunaColors.GlassBorder, shape)
            .padding(18.dp)
            .testTag("timeline_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = eyebrow,
                    style = MaterialTheme.typography.labelSmall.copy(color = RunaColors.Muted)
                )
                Text(
                    text = "$titlePrefix$titleHighlight",
                    style = MaterialTheme.typography.titleMedium.copy(color = RunaColors.TextMain)
                )
            }
            Text(
                text = rightBadgeText,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = RunaColors.Muted,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        TimelineWithLabels(
            dayKey = dayKey,
            published = schedule.published,
            visualSegments = visualSegments,
            boundaryItems = boundaryItems,
            nowMinuteExact = nowMinuteExact,
            selectedSegment = selectedSegment,
            onSegmentTap = { tapped ->
                selectedSegment = if (selectedSegment == tapped) null else tapped
            }
        )

        if (showLegend) {
            Spacer(modifier = Modifier.height(14.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LegendItem(color = RunaColors.PowerOn, label = "Світло є")
                LegendItem(color = RunaColors.PowerOff, label = "Світла немає")
                LegendItem(color = RunaColors.PowerPossible, label = "Можливе")
                LegendItem(color = RunaColors.PowerUnknown, label = "Немає даних")
            }
        }
    }
}

private data class PlacedBoundaryLabel(
    val item: RunaTimelineModel.BoundaryItem,
    val text: String,
    val leftPx: Float,
    val rightPx: Float
)

@Composable
fun TimelineWithLabels(
    dayKey: RunaTimelineModel.DayKey,
    published: Boolean,
    visualSegments: List<RunaTimelineModel.VisualSegment>,
    boundaryItems: List<RunaTimelineModel.BoundaryItem>,
    nowMinuteExact: Float,
    selectedSegment: RunaTimelineModel.VisualSegment?,
    onSegmentTap: (RunaTimelineModel.VisualSegment) -> Unit,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontFamily = ManropeFontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum"
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val gapPx = with(density) { 6.dp.toPx() }
        val nudgeStepPxList = remember(density) {
            listOf(-8f, 8f, -14f, 14f, -20f, 20f).map { it * density.density }
        }
        val maxNudgePx = 22f * density.density

        val (bottomRow, topRow) = remember(boundaryItems, widthPx) {
            val measured = boundaryItems.map { item ->
                val text = RunaTimelineModel.formatTime(item.minute, item.minute == 1440)
                val tw = textMeasurer.measure(text, labelStyle).size.width.toFloat().coerceAtLeast(24f)
                val exactX = widthPx * item.frac
                Triple(item, text, Pair(tw, exactX))
            }.sortedWith(
                compareByDescending<Triple<RunaTimelineModel.BoundaryItem, String, Pair<Float, Float>>> { it.first.priority }
                    .thenBy { it.first.minute }
            )

            fun clampLeft(left: Float, tw: Float): Float =
                max(0f, min(max(0f, widthPx - tw), left))

            fun overlaps(row: List<PlacedBoundaryLabel>, candLeft: Float, tw: Float): Boolean {
                val candRight = candLeft + tw
                return row.any { candLeft < it.rightPx + gapPx && candRight + gapPx > it.leftPx }
            }

            fun tryFit(
                row: List<PlacedBoundaryLabel>,
                exactX: Float,
                tw: Float,
                allowNudge: Boolean
            ): Float? {
                val centered = clampLeft(exactX - tw / 2f, tw)
                if (!overlaps(row, centered, tw)) return centered
                if (!allowNudge) return null
                for (delta in nudgeStepPxList) {
                    val nudged = clampLeft(exactX - tw / 2f + delta, tw)
                    if (kotlin.math.abs(nudged + tw / 2f - exactX) <= maxNudgePx && !overlaps(row, nudged, tw)) {
                        return nudged
                    }
                }
                return null
            }

            val bRow = mutableListOf<PlacedBoundaryLabel>()
            val tRow = mutableListOf<PlacedBoundaryLabel>()
            for ((item, text, dims) in measured) {
                val (tw, exactX) = dims
                var placed = tryFit(bRow, exactX, tw, allowNudge = false)
                if (placed != null) {
                    bRow.add(PlacedBoundaryLabel(item, text, placed, placed + tw))
                    continue
                }
                placed = tryFit(tRow, exactX, tw, allowNudge = false)
                if (placed != null) {
                    tRow.add(PlacedBoundaryLabel(item, text, placed, placed + tw))
                    continue
                }
                placed = tryFit(bRow, exactX, tw, allowNudge = true)
                if (placed != null) {
                    bRow.add(PlacedBoundaryLabel(item, text, placed, placed + tw))
                    continue
                }
                placed = tryFit(tRow, exactX, tw, allowNudge = true)
                if (placed != null) {
                    tRow.add(PlacedBoundaryLabel(item, text, placed, placed + tw))
                }
            }
            bRow.sortedBy { it.item.minute } to tRow.sortedBy { it.item.minute }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            // Optional top labels row
            if (topRow.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                ) {
                    for (p in topRow) {
                        val color = if (p.item.isPowerOn) RunaColors.PowerOn else RunaColors.Muted
                        val tickX = (widthPx * p.item.frac).roundToInt()
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(tickX, with(density) { 18.dp.roundToPx() }) }
                                .size(width = 1.dp, height = 4.dp)
                                .background(color.copy(alpha = if (p.item.isPowerOn) 0.9f else 0.72f))
                        )
                        Text(
                            text = p.text,
                            style = labelStyle.copy(color = color),
                            modifier = Modifier.offset { IntOffset(p.leftPx.roundToInt(), 0) }
                        )
                    }
                }
            }

            // Timeline Capsule Bar + Now Marker
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .pointerInput(visualSegments) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val tapped = visualSegments.firstOrNull { frac >= it.vStartFrac && frac <= it.vEndFrac }
                                if (tapped != null) onSegmentTap(tapped)
                            }
                        }
                ) {
                    val barHeight = 28.dp.toPx()
                    val barTop = (size.height - barHeight) / 2f
                    val radius = barHeight / 2f

                    val clip = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                left = 0f,
                                top = barTop,
                                right = size.width,
                                bottom = barTop + barHeight,
                                radiusX = radius,
                                radiusY = radius
                            )
                        )
                    }

                    clipPath(clip) {
                        drawRect(
                            color = RunaColors.TimelineTrackBg,
                            topLeft = Offset(0f, barTop),
                            size = Size(size.width, barHeight)
                        )

                        for (seg in visualSegments) {
                            val phase = RunaTimelineModel.intervalPhase(
                                dayKey,
                                RunaTimelineModel.Interval(seg.start, seg.end, seg.status),
                                nowMinuteExact
                            )
                            val alpha = when {
                                seg.status == RunaTimelineModel.SlotStatus.UNKNOWN -> 0.55f
                                phase == RunaTimelineModel.IntervalPhase.PAST -> 0.62f
                                else -> 1f
                            }
                            val baseColor = when (seg.status) {
                                RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOn
                                RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOff
                                RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossible
                                RunaTimelineModel.SlotStatus.UNKNOWN -> RunaColors.PowerUnknown
                            }
                            val segLeft = size.width * seg.vStartFrac
                            val segWidth = max(1f, size.width * (seg.vEndFrac - seg.vStartFrac))
                            drawRect(
                                color = baseColor.copy(alpha = alpha),
                                topLeft = Offset(segLeft, barTop),
                                size = Size(segWidth + 0.5f, barHeight)
                            )

                            if (seg.status == RunaTimelineModel.SlotStatus.POSSIBLE) {
                                val stripeStep = 8.dp.toPx()
                                var sx = segLeft - barHeight
                                while (sx < segLeft + segWidth) {
                                    drawLine(
                                        color = RunaColors.BgBase.copy(alpha = 0.28f),
                                        start = Offset(sx, barTop + barHeight),
                                        end = Offset(sx + barHeight, barTop),
                                        strokeWidth = 3.dp.toPx()
                                    )
                                    sx += stripeStep
                                }
                            }
                        }

                        // Crisp 2dp dark seam ONLY between segments
                        val seamW = 2.dp.toPx()
                        for (i in 1 until visualSegments.size) {
                            val sx = size.width * visualSegments[i].vStartFrac
                            drawRect(
                                color = RunaColors.BgBase,
                                topLeft = Offset(sx - seamW / 2f, barTop),
                                size = Size(seamW, barHeight)
                            )
                        }
                    }

                    // Real-time gold "Now" vertical marker
                    if (dayKey == RunaTimelineModel.DayKey.TODAY && published) {
                        val markerFrac = RunaTimelineModel.interpolateVisualFrac(visualSegments, nowMinuteExact)
                        val mx = (size.width * markerFrac).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                        val lineW = 2.dp.toPx()
                        val borderW = 5.dp.toPx()
                        drawRoundRect(
                            color = RunaColors.BgBase,
                            topLeft = Offset(mx - borderW / 2f, 0f),
                            size = Size(borderW, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(borderW / 2f)
                        )
                        drawRoundRect(
                            color = RunaColors.FocusGold,
                            topLeft = Offset(mx - lineW / 2f, 1.dp.toPx()),
                            size = Size(lineW, size.height - 2.dp.toPx()),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(lineW / 2f)
                        )
                        drawCircle(
                            color = RunaColors.BgBase,
                            radius = 5.dp.toPx(),
                            center = Offset(mx, 3.5.dp.toPx())
                        )
                        drawCircle(
                            color = RunaColors.FocusGold,
                            radius = 3.5.dp.toPx(),
                            center = Offset(mx, 3.5.dp.toPx())
                        )
                    }
                }
            }

            // Bottom labels row
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
            ) {
                for (p in bottomRow) {
                    val color = if (p.item.isPowerOn) RunaColors.PowerOn else RunaColors.Muted
                    val tickX = (widthPx * p.item.frac).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(tickX, 0) }
                            .size(width = 1.dp, height = 4.dp)
                            .background(color.copy(alpha = if (p.item.isPowerOn) 0.9f else 0.72f))
                    )
                    Text(
                        text = p.text,
                        style = labelStyle.copy(color = color),
                        modifier = Modifier.offset {
                            IntOffset(p.leftPx.roundToInt(), with(density) { 6.dp.roundToPx() })
                        }
                    )
                }
            }
        }

        // Interactive Tooltip when segment is tapped
        if (selectedSegment != null) {
            val durStr = RunaTimelineModel.formatDuration(selectedSegment.end - selectedSegment.start)
            val stateLabel = selectedSegment.status.label.lowercase()
            val tooltipText = "${RunaTimelineModel.formatTime(selectedSegment.start)} – " +
                "${RunaTimelineModel.formatTime(selectedSegment.end, selectedSegment.end == 1440)} · $durStr $stateLabel"
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-6).dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RunaColors.ToastBg)
                    .border(1.dp, RunaColors.LineStrong, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = tooltipText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = RunaColors.TextMain,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = RunaColors.TextSoft,
                fontWeight = FontWeight.Medium
            )
        )
    }
}
