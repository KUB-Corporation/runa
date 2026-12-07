package com.kubcorporation.runa.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kubcorporation.runa.R
import com.kubcorporation.runa.RunaNotifications
import com.kubcorporation.runa.RunaScheduleRepository
import com.kubcorporation.runa.RunaTimelineModel
import com.kubcorporation.runa.ui.components.HeroCard
import com.kubcorporation.runa.ui.components.IntervalsGrid
import com.kubcorporation.runa.ui.components.IntervalsSection
import com.kubcorporation.runa.ui.components.QueueSelectorSheet
import com.kubcorporation.runa.ui.components.SettingsSheet
import com.kubcorporation.runa.ui.components.TimelineCard
import com.kubcorporation.runa.ui.theme.RunaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RunaScreen(
    viewModel: RunaViewModel,
    widthSizeClass: WindowWidthSizeClass,
    onRequestNotificationPermission: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val isExpanded = widthSizeClass == WindowWidthSizeClass.Expanded
    val isMedium = widthSizeClass == WindowWidthSizeClass.Medium
    val maxContentWidth = when (widthSizeClass) {
        WindowWidthSizeClass.Expanded -> 1140.dp
        WindowWidthSizeClass.Medium -> 780.dp
        else -> 560.dp
    }

    val topGlowColor by animateColorAsState(
        targetValue = when (uiState.heroData.status) {
            RunaTimelineModel.SlotStatus.ON -> RunaColors.PowerOn.copy(alpha = 0.14f)
            RunaTimelineModel.SlotStatus.OFF -> RunaColors.PowerOff.copy(alpha = 0.15f)
            RunaTimelineModel.SlotStatus.POSSIBLE -> RunaColors.PowerPossible.copy(alpha = 0.14f)
            RunaTimelineModel.SlotStatus.UNKNOWN -> RunaColors.Accent.copy(alpha = 0.08f)
        },
        animationSpec = tween(320),
        label = "ambientGlow"
    )

    val pullState = rememberPullToRefreshState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RunaColors.BgBase)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(topGlowColor, Color.Transparent),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.width * 0.95f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(RunaColors.Accent.copy(alpha = 0.05f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.9f),
                        radius = size.width * 0.7f
                    )
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TopBar(
                selectedQueue = uiState.selectedQueue,
                onQueueClick = { viewModel.openQueueDialog(true) },
                onSettingsClick = { viewModel.openSettingsDialog(true) },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxContentWidth)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.fetchLatest(manual = true) },
                state = pullState,
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullState,
                        isRefreshing = uiState.isRefreshing,
                        containerColor = RunaColors.BgDialog,
                        color = RunaColors.Accent,
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val hasSchedule = uiState.daySchedule.published && uiState.daySchedule.intervals.isNotEmpty()
                val scrollState = rememberScrollState()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = maxContentWidth)
                            .padding(horizontal = 16.dp)
                            .padding(top = 4.dp, bottom = 36.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (isExpanded) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                // Left dashboard column
                                Column(
                                    modifier = Modifier.width(370.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    HeroCard(
                                        heroData = uiState.heroData,
                                        nowMs = uiState.nowMs,
                                        isRefreshing = uiState.isRefreshing,
                                        onRefreshClick = { viewModel.fetchLatest(manual = true) }
                                    )
                                    QuickActionsCard(
                                        selectedQueue = uiState.selectedQueue,
                                        onChangeQueue = { viewModel.openQueueDialog(true) },
                                        onRefresh = { viewModel.fetchLatest(manual = true) },
                                        onShare = { viewModel.shareSchedule(context) }
                                    )
                                }

                                // Right detail column
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    DayPanel(
                                        selectedDay = uiState.selectedDay,
                                        daySchedule = uiState.daySchedule,
                                        publishedDays = uiState.publishedDays,
                                        syncStatusText = uiState.syncStatusText,
                                        syncTone = uiState.syncTone,
                                        isRefreshing = uiState.isRefreshing,
                                        onSelectDay = viewModel::selectDay,
                                        onShareClick = { viewModel.shareSchedule(context) },
                                        onRefreshClick = { viewModel.fetchLatest(manual = true) }
                                    )

                                    if (hasSchedule) {
                                        TimelineCard(
                                            eyebrow = "24-ГОДИННА ШКАЛА",
                                            titlePrefix = "Графік на ",
                                            titleHighlight = uiState.selectedDay.label.lowercase(),
                                            rightBadgeText = uiState.daySchedule.date,
                                            dayKey = uiState.selectedDay,
                                            schedule = uiState.daySchedule,
                                            changedIntervals = uiState.changedIntervals,
                                            nowMinuteExact = uiState.nowMinuteExact
                                        )
                                        IntervalsSection(
                                            dayKey = uiState.selectedDay,
                                            intervals = uiState.daySchedule.intervals,
                                            changedIntervals = uiState.changedIntervals,
                                            nowMinuteExact = uiState.nowMinuteExact,
                                            twoColumns = true
                                        )
                                    } else {
                                        ScheduleEmptyCard(
                                            selectedDay = uiState.selectedDay,
                                            onRefreshClick = { viewModel.fetchLatest(manual = true) }
                                        )
                                    }

                                    if (uiState.selectedDay == RunaTimelineModel.DayKey.TODAY) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        TomorrowForecastSection(
                                            tomorrowSchedule = uiState.tomorrowSchedule,
                                            nowMinuteExact = uiState.nowMinuteExact
                                        )
                                    }

                                    SourceNoteFooter(lastUpdatedAtRaw = uiState.lastUpdatedAtRaw)
                                }
                            }
                        } else {
                            HeroCard(
                                heroData = uiState.heroData,
                                nowMs = uiState.nowMs,
                                isRefreshing = uiState.isRefreshing,
                                onRefreshClick = { viewModel.fetchLatest(manual = true) }
                            )

                            DayPanel(
                                selectedDay = uiState.selectedDay,
                                daySchedule = uiState.daySchedule,
                                publishedDays = uiState.publishedDays,
                                syncStatusText = uiState.syncStatusText,
                                syncTone = uiState.syncTone,
                                isRefreshing = uiState.isRefreshing,
                                onSelectDay = viewModel::selectDay,
                                onShareClick = { viewModel.shareSchedule(context) },
                                onRefreshClick = { viewModel.fetchLatest(manual = true) }
                            )

                            if (hasSchedule) {
                                TimelineCard(
                                    eyebrow = "24-ГОДИННА ШКАЛА",
                                    titlePrefix = "Графік на ",
                                    titleHighlight = uiState.selectedDay.label.lowercase(),
                                    rightBadgeText = uiState.daySchedule.date,
                                    dayKey = uiState.selectedDay,
                                    schedule = uiState.daySchedule,
                                    changedIntervals = uiState.changedIntervals,
                                    nowMinuteExact = uiState.nowMinuteExact
                                )
                                IntervalsSection(
                                    dayKey = uiState.selectedDay,
                                    intervals = uiState.daySchedule.intervals,
                                    changedIntervals = uiState.changedIntervals,
                                    nowMinuteExact = uiState.nowMinuteExact,
                                    twoColumns = isMedium
                                )
                            } else {
                                ScheduleEmptyCard(
                                    selectedDay = uiState.selectedDay,
                                    onRefreshClick = { viewModel.fetchLatest(manual = true) }
                                )
                            }

                            SourceNoteFooter(lastUpdatedAtRaw = uiState.lastUpdatedAtRaw)
                        }
                    }
                }
            }
        }

        // Floating toast message
        AnimatedVisibility(
            visible = uiState.toastMessage != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            val toastText = uiState.toastMessage.orEmpty()
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(RunaColors.ToastBg)
                    .border(1.dp, RunaColors.LineStrong, CircleShape)
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("toast_banner")
            ) {
                Text(
                    text = toastText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = RunaColors.TextMain,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (uiState.showQueueDialog) {
        QueueSelectorSheet(
            selectedQueue = uiState.selectedQueue,
            isWideScreen = isExpanded,
            columns = if (isExpanded || isMedium) 6 else 4,
            onSelectQueue = viewModel::selectQueue,
            onDismiss = { viewModel.openQueueDialog(false) }
        )
    }

    if (uiState.showSettingsDialog) {
        SettingsSheet(
            isWideScreen = isExpanded,
            notifyScheduleEnabled = uiState.notifyScheduleEnabled,
            notifyPowerEventsEnabled = uiState.notifyPowerEventsEnabled,
            warn15MinEnabled = uiState.warn15MinEnabled,
            lastSyncDiagText = uiState.lastSyncDiagText,
            onToggleScheduleNotify = { enabled ->
                viewModel.setScheduleNotifyEnabled(enabled)
                if (enabled && !RunaNotifications.canPost(context)) {
                    onRequestNotificationPermission()
                }
            },
            onTogglePowerEvents = { enabled ->
                viewModel.setPowerEventsNotifyEnabled(enabled)
                if (enabled && !RunaNotifications.canPost(context)) {
                    onRequestNotificationPermission()
                }
            },
            onToggleWarn15Min = { enabled ->
                viewModel.setWarn15MinEnabled(enabled)
                if (enabled && !RunaNotifications.canPost(context)) {
                    onRequestNotificationPermission()
                }
            },
            onForceSync = {
                viewModel.fetchLatest(manual = true)
            },
            onSendTestNotification = {
                val posted = viewModel.sendTestNotification()
                if (!posted) {
                    onRequestNotificationPermission()
                }
            },
            onDismiss = { viewModel.openSettingsDialog(false) }
        )
    }
}

@Composable
private fun TopBar(
    selectedQueue: String,
    onQueueClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.runa_logo),
                contentDescription = stringResource(R.string.app_name),
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, RunaColors.LineSoft, RoundedCornerShape(10.dp))
            )
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = RunaColors.TextMain
                    )
                )
                Text(
                    text = stringResource(R.string.app_region),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Medium,
                        color = RunaColors.Muted
                    )
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(RunaColors.BgSurface2)
                    .border(1.dp, RunaColors.AccentBorder, CircleShape)
                    .clickable(onClick = onQueueClick)
                    .padding(horizontal = 14.dp)
                    .testTag("queue_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.queue_prefix),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = RunaColors.TextSoft,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = selectedQueue,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = RunaColors.Accent,
                        fontFeatureSettings = "tnum"
                    )
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Змінити чергу",
                    tint = RunaColors.TextSoft,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(RunaColors.BgSurface2)
                    .border(1.dp, RunaColors.GlassBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = RunaColors.TextSoft,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DayPanel(
    selectedDay: RunaTimelineModel.DayKey,
    daySchedule: RunaTimelineModel.DaySchedule,
    publishedDays: Map<RunaTimelineModel.DayKey, Boolean>,
    syncStatusText: String,
    syncTone: RunaScheduleRepository.SyncTone,
    isRefreshing: Boolean,
    onSelectDay: (RunaTimelineModel.DayKey) -> Unit,
    onShareClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spinTransition = rememberInfiniteTransition(label = "daySyncSpin")
    val spinAngle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "daySyncAngle"
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Segmented 3-day switch
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RunaColors.BgSurface)
                    .border(1.dp, RunaColors.GlassBorder, RoundedCornerShape(14.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (day in RunaTimelineModel.DayKey.entries) {
                    val active = day == selectedDay
                    val isPublished = publishedDays[day] == true
                    val tabBg by animateColorAsState(
                        targetValue = if (active) RunaColors.BgSurface2 else Color.Transparent,
                        animationSpec = tween(180),
                        label = "tabBg_${day.name}"
                    )
                    val tabBorder by animateColorAsState(
                        targetValue = if (active) RunaColors.AccentBorder else Color.Transparent,
                        animationSpec = tween(180),
                        label = "tabBorder_${day.name}"
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(tabBg)
                            .border(1.dp, tabBorder, RoundedCornerShape(10.dp))
                            .clickable { onSelectDay(day) }
                            .testTag("day_tab_${day.name.lowercase()}"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = day.label,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = if (active) RunaColors.Accent else RunaColors.TextSoft,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            maxLines = 1
                        )
                        if (isPublished) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(RunaColors.Accent)
                            )
                        }
                    }
                }
            }

            // Share button
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(RunaColors.BgSurface)
                    .border(1.dp, RunaColors.GlassBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = stringResource(R.string.share_schedule_cd),
                        tint = RunaColors.TextSoft,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Balance + Sync status row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hasSchedule = daySchedule.published && daySchedule.intervals.isNotEmpty()
            if (hasSchedule) {
                val onMinutes = daySchedule.intervals
                    .filter { it.status == RunaTimelineModel.SlotStatus.ON }
                    .sumOf { it.end - it.start }
                val offMinutes = daySchedule.intervals
                    .filter { it.status == RunaTimelineModel.SlotStatus.OFF || it.status == RunaTimelineModel.SlotStatus.POSSIBLE }
                    .sumOf { it.end - it.start }

                Text(
                    text = buildAnnotatedString {
                        append("Зі світлом: ")
                        withStyle(SpanStyle(color = RunaColors.TextMain, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")) {
                            append(RunaTimelineModel.formatDuration(onMinutes))
                        }
                        append(" • Без світла: ")
                        withStyle(SpanStyle(color = RunaColors.TextMain, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")) {
                            append(RunaTimelineModel.formatDuration(offMinutes))
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(color = RunaColors.TextSoft),
                    maxLines = 2,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    text = "Зі світлом: — • Без світла: —",
                    style = MaterialTheme.typography.bodySmall.copy(color = RunaColors.Muted),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                val toneColor = when (syncTone) {
                    RunaScheduleRepository.SyncTone.FRESH -> RunaColors.PowerOn
                    RunaScheduleRepository.SyncTone.ERROR -> RunaColors.PowerOff
                    RunaScheduleRepository.SyncTone.NEUTRAL -> RunaColors.Muted
                }
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(toneColor)
                )
                Text(
                    text = syncStatusText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = when (syncTone) {
                            RunaScheduleRepository.SyncTone.FRESH -> RunaColors.PowerOn
                            RunaScheduleRepository.SyncTone.ERROR -> RunaColors.PowerOff
                            RunaScheduleRepository.SyncTone.NEUTRAL -> RunaColors.Muted
                        },
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                IconButton(
                    onClick = onRefreshClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("sync_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.refresh_schedule_cd),
                        tint = RunaColors.TextSoft,
                        modifier = Modifier
                            .size(16.dp)
                            .rotate(if (isRefreshing) spinAngle else 0f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScheduleEmptyCard(
    selectedDay: RunaTimelineModel.DayKey,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val title = when (selectedDay) {
        RunaTimelineModel.DayKey.TOMORROW -> "Графік на завтра ще не опубліковано"
        RunaTimelineModel.DayKey.YESTERDAY -> "Графік за вчора відсутній"
        RunaTimelineModel.DayKey.TODAY -> "Графік на сьогодні ще не опубліковано"
    }
    val subtitle = if (selectedDay == RunaTimelineModel.DayKey.TOMORROW) {
        "Обленерго зазвичай оновлює дані ввечері. Перевірте трохи пізніше."
    } else {
        "Дані з’являться після наступного оновлення."
    }

    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RunaColors.BgSurface)
            .border(1.dp, RunaColors.GlassBorder, shape)
            .padding(horizontal = 22.dp, vertical = 28.dp)
            .testTag("schedule_empty_card"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(RunaColors.BgSurface2)
                .border(1.dp, RunaColors.GlassBorder, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.CalendarToday,
                contentDescription = null,
                tint = RunaColors.Accent,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                color = RunaColors.TextMain,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium.copy(color = RunaColors.TextSoft),
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(RunaColors.AccentSoft)
                .border(1.dp, RunaColors.AccentBorder, RoundedCornerShape(12.dp))
                .clickable(onClick = onRefreshClick)
                .padding(horizontal = 20.dp)
                .testTag("empty_refresh_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Оновити",
                style = MaterialTheme.typography.titleSmall.copy(color = RunaColors.Accent)
            )
        }
    }
}

@Composable
private fun QuickActionsCard(
    selectedQueue: String,
    onChangeQueue: () -> Unit,
    onRefresh: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(RunaColors.BgSurface)
            .border(1.dp, RunaColors.GlassBorder, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "КЕРУВАННЯ",
                style = MaterialTheme.typography.labelSmall.copy(color = RunaColors.Muted)
            )
            Text(
                text = "Черга $selectedQueue",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = RunaColors.Accent,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickActionTile(
                icon = Icons.Rounded.Tune,
                label = "Черга",
                onClick = onChangeQueue,
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_queue_button")
            )
            QuickActionTile(
                icon = Icons.Rounded.Refresh,
                label = "Оновити",
                onClick = onRefresh,
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_refresh_button")
            )
            QuickActionTile(
                icon = Icons.Rounded.Share,
                label = "Поділитися",
                onClick = onShare,
                modifier = Modifier
                    .weight(1f)
                    .testTag("quick_share_button")
            )
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .height(58.dp)
            .clip(shape)
            .background(RunaColors.BgSurface2)
            .border(1.dp, RunaColors.GlassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = RunaColors.Accent,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = RunaColors.TextSoft,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TomorrowForecastSection(
    tomorrowSchedule: RunaTimelineModel.DaySchedule,
    nowMinuteExact: Float,
    modifier: Modifier = Modifier
) {
    val hasSchedule = tomorrowSchedule.published && tomorrowSchedule.intervals.isNotEmpty()
    val rightBadge = if (hasSchedule) {
        val onMin = tomorrowSchedule.intervals
            .filter { it.status == RunaTimelineModel.SlotStatus.ON }
            .sumOf { it.end - it.start }
        val offMin = tomorrowSchedule.intervals
            .filter { it.status == RunaTimelineModel.SlotStatus.OFF || it.status == RunaTimelineModel.SlotStatus.POSSIBLE }
            .sumOf { it.end - it.start }
        "+${RunaTimelineModel.formatDuration(onMin)} / -${RunaTimelineModel.formatDuration(offMin)}"
    } else {
        "Очікується"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tomorrow_forecast_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (hasSchedule) {
            TimelineCard(
                eyebrow = "ПРОГНОЗ НА ЗАВТРА",
                titlePrefix = "Графік на ",
                titleHighlight = "завтра",
                rightBadgeText = "${tomorrowSchedule.date} · $rightBadge",
                dayKey = RunaTimelineModel.DayKey.TOMORROW,
                schedule = tomorrowSchedule,
                changedIntervals = emptyMap(),
                nowMinuteExact = nowMinuteExact,
                showLegend = false
            )
            IntervalsGrid(
                dayKey = RunaTimelineModel.DayKey.TOMORROW,
                intervals = tomorrowSchedule.intervals,
                changedIntervals = emptyMap(),
                nowMinuteExact = nowMinuteExact,
                twoColumns = true
            )
        } else {
            val shape = RoundedCornerShape(18.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(RunaColors.BgSurface)
                    .border(1.dp, RunaColors.GlassBorder, shape)
                    .padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "ПРОГНОЗ НА ЗАВТРА",
                        style = MaterialTheme.typography.labelSmall.copy(color = RunaColors.Muted)
                    )
                    Text(
                        text = "Графік на завтра ще не опубліковано",
                        style = MaterialTheme.typography.bodyMedium.copy(color = RunaColors.TextSoft)
                    )
                }
                Text(
                    text = rightBadge,
                    style = MaterialTheme.typography.labelMedium.copy(color = RunaColors.Muted)
                )
            }
        }
    }
}

@Composable
private fun SourceNoteFooter(lastUpdatedAtRaw: String?) {
    val updatedClock = RunaTimelineModel.formatUpdatedClock(lastUpdatedAtRaw)
    val base = stringResource(R.string.source_note_base)
    val text = if (updatedClock.isNotBlank()) "$base · оновлено $updatedClock" else base
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium.copy(
            color = RunaColors.Muted,
            fontWeight = FontWeight.Normal,
            fontFeatureSettings = "tnum"
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
    )
}
