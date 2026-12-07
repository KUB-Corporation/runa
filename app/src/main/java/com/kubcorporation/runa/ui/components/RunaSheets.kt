package com.kubcorporation.runa.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kubcorporation.runa.BuildConfig
import com.kubcorporation.runa.R
import com.kubcorporation.runa.RunaTimelineModel
import com.kubcorporation.runa.ui.theme.RunaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdaptiveSheetContainer(
    isWideScreen: Boolean,
    onDismiss: () -> Unit,
    content: @Composable (showCloseButton: Boolean) -> Unit
) {
    if (isWideScreen) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            val shape = RoundedCornerShape(22.dp)
            Box(
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
                    .clip(shape)
                    .background(RunaColors.BgDialog)
                    .border(1.dp, RunaColors.LineSoft, shape)
                    .padding(24.dp)
            ) {
                content(true)
            }
        }
    } else {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = RunaColors.BgDialog,
            contentColor = RunaColors.TextMain,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding()
            ) {
                content(false)
            }
        }
    }
}

@Composable
fun QueueSelectorSheet(
    selectedQueue: String,
    isWideScreen: Boolean,
    columns: Int,
    onSelectQueue: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AdaptiveSheetContainer(isWideScreen = isWideScreen, onDismiss = onDismiss) { showClose ->
        Column(modifier = Modifier.fillMaxWidth().testTag("queue_dialog")) {
            SheetHeader(
                eyebrow = "ВАША ЧЕРГА",
                title = "Оберіть підчергу",
                showCloseButton = showClose,
                onClose = onDismiss
            )
            Spacer(modifier = Modifier.height(16.dp))

            val rows = RunaTimelineModel.QUEUE_NAMES.chunked(columns)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (rowItems in rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (queue in rowItems) {
                            val selected = queue == selectedQueue
                            val shape = RoundedCornerShape(14.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(shape)
                                    .background(if (selected) RunaColors.AccentSoft else RunaColors.BgSurface2)
                                    .border(
                                        1.dp,
                                        if (selected) RunaColors.AccentBorder else RunaColors.GlassBorder,
                                        shape
                                    )
                                    .clickable { onSelectQueue(queue) }
                                    .testTag("queue_option_$queue"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = queue,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = if (selected) RunaColors.Accent else RunaColors.TextMain,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsSheet(
    isWideScreen: Boolean,
    notifyScheduleEnabled: Boolean,
    notifyPowerEventsEnabled: Boolean,
    warn15MinEnabled: Boolean,
    lastSyncDiagText: String,
    onToggleScheduleNotify: (Boolean) -> Unit,
    onTogglePowerEvents: (Boolean) -> Unit,
    onToggleWarn15Min: (Boolean) -> Unit,
    onForceSync: () -> Unit,
    onSendTestNotification: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val releasesUrl = stringResource(R.string.releases_url)

    AdaptiveSheetContainer(isWideScreen = isWideScreen, onDismiss = onDismiss) { showClose ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("settings_dialog")
        ) {
            SheetHeader(
                eyebrow = "НАЛАШТУВАННЯ",
                title = "Сповіщення та система",
                showCloseButton = showClose,
                onClose = onDismiss
            )
            Spacer(modifier = Modifier.height(16.dp))

            val cardShape = RoundedCornerShape(18.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(RunaColors.BgSurface)
                    .border(1.dp, RunaColors.GlassBorder, cardShape)
            ) {
                SettingsToggleRow(
                    icon = Icons.Rounded.CalendarMonth,
                    title = "Зміни графіка та розклад на завтра",
                    subtitle = "Публікація розкладу на наступний день і правки",
                    checked = notifyScheduleEnabled,
                    onCheckedChange = onToggleScheduleNotify,
                    testTag = "toggle_schedule_notify"
                )
                HorizontalDivider(color = RunaColors.LineSoft, thickness = 1.dp)
                SettingsToggleRow(
                    icon = Icons.Rounded.Bolt,
                    title = "Вимкнення та ввімкнення світла",
                    subtitle = "Сповіщення в момент початку або завершення відключення",
                    checked = notifyPowerEventsEnabled,
                    onCheckedChange = onTogglePowerEvents,
                    testTag = "toggle_power_events"
                )
                HorizontalDivider(color = RunaColors.LineSoft, thickness = 1.dp)
                SettingsToggleRow(
                    icon = Icons.Rounded.NotificationsActive,
                    title = "Попередження за 15 хв до вимкнення",
                    subtitle = "Нагадування перед найближчим плановим відключенням",
                    checked = warn15MinEnabled,
                    onCheckedChange = onToggleWarn15Min,
                    testTag = "toggle_warn_15min"
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsActionButton(
                    text = "Оновити графік зараз",
                    primary = true,
                    onClick = onForceSync,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("force_sync_button")
                )
                SettingsActionButton(
                    text = "Надіслати тестове сповіщення",
                    primary = false,
                    onClick = onSendTestNotification,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("test_notify_button")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            val diagShape = RoundedCornerShape(14.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(diagShape)
                    .background(RunaColors.BgSurface)
                    .border(1.dp, RunaColors.GlassBorder, diagShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiagRow("Джерело даних", "hoe.com.ua · KUB-Corporation/runa")
                DiagRow("Остання синхронізація", lastSyncDiagText)
                DiagRow("Версія додатка", BuildConfig.VERSION_NAME)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Релізи APK",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RunaColors.Muted,
                            fontWeight = FontWeight.Normal
                        )
                    )
                    Text(
                        text = "Завантажити Runa APK ↗",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RunaColors.Accent,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier
                            .clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releasesUrl)))
                                }
                            }
                            .padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetHeader(
    eyebrow: String,
    title: String,
    showCloseButton: Boolean,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall.copy(color = RunaColors.Muted)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = RunaColors.TextMain,
                    fontWeight = FontWeight.Bold
                )
            )
        }
        if (showCloseButton) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Закрити",
                    tint = RunaColors.TextSoft
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RunaColors.AccentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RunaColors.Accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = RunaColors.TextMain,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = RunaColors.Muted,
                    fontWeight = FontWeight.Normal
                )
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = RunaColors.BgBase,
                checkedTrackColor = RunaColors.Accent,
                uncheckedThumbColor = RunaColors.BgBase,
                uncheckedTrackColor = RunaColors.SwitchTrackBg,
                uncheckedBorderColor = RunaColors.SwitchTrackBg
            )
        )
    }
}

@Composable
private fun SettingsActionButton(
    text: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(if (primary) RunaColors.AccentSoft else RunaColors.BgSurface2)
            .border(1.dp, if (primary) RunaColors.AccentBorder else RunaColors.GlassBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                color = if (primary) RunaColors.Accent else RunaColors.TextMain,
                fontWeight = FontWeight.Bold
            ),
            textAlign = TextAlign.Center,
            maxLines = 2
        )
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = RunaColors.Muted,
                fontWeight = FontWeight.Normal
            )
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = RunaColors.TextSoft,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            textAlign = TextAlign.End
        )
    }
}
