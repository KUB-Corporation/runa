package com.kubcorporation.runa.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kubcorporation.runa.RunaTimelineModel
import com.kubcorporation.runa.ui.theme.ManropeFontFamily
import com.kubcorporation.runa.ui.theme.RunaColors
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun HeroCard(
    heroData: RunaTimelineModel.HeroUiData,
    nowMs: Long,
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stripeColor by animateColorAsState(
        targetValue = when (heroData.status) {
            RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOn
            RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOff
            RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossible
            RunaTimelineModel.SlotStatus.UNKNOWN -> RunaColors.PowerUnknown
        },
        animationSpec = tween(240),
        label = "heroStripe"
    )
    val borderColor by animateColorAsState(
        targetValue = when (heroData.status) {
            RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOnBorder
            RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOffBorder
            RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossibleBorder
            RunaTimelineModel.SlotStatus.UNKNOWN -> RunaColors.GlassBorder
        },
        animationSpec = tween(240),
        label = "heroBorder"
    )
    val glintColor = when (heroData.status) {
        RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOnGlow
        RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOffGlow
        RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossibleGlow
        RunaTimelineModel.SlotStatus.UNKNOWN -> Color.Transparent
    }
    val badgeBg = when (heroData.status) {
        RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOnSoft
        RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOffSoft
        RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossibleSoft
        RunaTimelineModel.SlotStatus.UNKNOWN -> RunaColors.PowerUnknownSoft
    }

    val spinTransition = rememberInfiniteTransition(label = "refreshSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refreshAngle"
    )

    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RunaColors.BgSurface)
            .drawBehind {
                if (glintColor != Color.Transparent) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(glintColor, Color.Transparent),
                            center = Offset(size.width * 0.5f, 0f),
                            radius = size.width * 0.72f
                        )
                    )
                }
            }
            .border(1.dp, borderColor, shape)
            .testTag("hero_card")
    ) {
        // Top 3.dp accent stripe
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(stripeColor)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 21.dp, bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Status pill
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(badgeBg)
                        .border(1.dp, borderColor.copy(alpha = 0.55f), CircleShape)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(stripeColor)
                    )
                    Text(
                        text = heroData.statusText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (heroData.status == RunaTimelineModel.SlotStatus.UNKNOWN) RunaColors.TextSoft else stripeColor
                        ),
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (heroData.updatedText.isNotBlank()) {
                        Text(
                            text = heroData.updatedText,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = RunaColors.Muted,
                                fontWeight = FontWeight.Medium,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onRefreshClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("hero_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Оновити графік",
                            tint = RunaColors.TextSoft,
                            modifier = Modifier
                                .size(20.dp)
                                .rotate(if (isRefreshing) spinAngle else 0f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = heroData.caption,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = RunaColors.TextSoft,
                    fontWeight = FontWeight.Medium
                )
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Highlight green power-on time when currently OFF
            if (heroData.status == RunaTimelineModel.SlotStatus.OFF) {
                val match = Regex("(\\b\\d{1,2}:\\d{2}\\b)").find(heroData.eventText)
                if (match != null) {
                    val start = match.range.first
                    val end = match.range.last + 1
                    Text(
                        text = buildAnnotatedString {
                            append(heroData.eventText.substring(0, start))
                            withStyle(SpanStyle(color = RunaColors.PowerOn, fontFeatureSettings = "tnum")) {
                                append(heroData.eventText.substring(start, end))
                            }
                            append(heroData.eventText.substring(end))
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(color = RunaColors.TextMain)
                    )
                } else {
                    Text(
                        text = heroData.eventText,
                        style = MaterialTheme.typography.headlineSmall.copy(color = RunaColors.TextMain)
                    )
                }
            } else {
                Text(
                    text = heroData.eventText,
                    style = MaterialTheme.typography.headlineSmall.copy(color = RunaColors.TextMain)
                )
            }

            if (heroData.countdownToEpochMs != null) {
                val remainingSec = ceil(max(0L, heroData.countdownToEpochMs - nowMs) / 1000.0).toLong()
                val hours = remainingSec / 3600
                val minutes = (remainingSec % 3600) / 60
                val seconds = remainingSec % 60
                val countdownStr = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = countdownStr,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontFamily = ManropeFontFamily,
                        fontFeatureSettings = "tnum",
                        color = RunaColors.TextMain
                    ),
                    modifier = Modifier.testTag("hero_countdown")
                )
            }

            if (heroData.periodStartEpochMs != null && heroData.periodEndEpochMs != null) {
                val duration = (heroData.periodEndEpochMs - heroData.periodStartEpochMs).coerceAtLeast(1L)
                val targetProgress = ((nowMs - heroData.periodStartEpochMs).toFloat() / duration.toFloat())
                    .coerceIn(0f, 1f)
                val progress by animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = tween(240),
                    label = "heroProgress"
                )

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(RunaColors.TimelineTrackBg)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(stripeColor)
                    )
                }

                Spacer(modifier = Modifier.height(7.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = heroData.periodStartLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RunaColors.Muted,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Text(
                        text = heroData.periodEndLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RunaColors.Muted,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }
        }
    }
}
