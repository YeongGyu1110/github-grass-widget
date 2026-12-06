package com.ghwidget.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.ghwidget.app.R
import com.ghwidget.app.reminder.Reminders
import com.ghwidget.app.ui.components.Alert
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppDivider
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.ButtonVariant
import com.ghwidget.app.ui.components.FieldLabel
import com.ghwidget.app.ui.components.ListGroup
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.SegmentedControl
import com.ghwidget.app.ui.components.TopBar
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius
import java.time.format.DateTimeFormatter
import java.time.LocalTime

private val REMINDER_HOURS = listOf(18, 20, 21, 22)
private val REMINDER_INTERVALS = listOf(30, 60)

/** 설정: 잔디 화면 위로 열린다. 잔디 알림과 계정, 맨 아래 버전 */
@Composable
fun SettingsScreen(state: HomeState, actions: HomeActions, onBack: () -> Unit) {
    val c = AppTheme.colors
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(stringResource(R.string.settings_title), onBack)
        ScrollPage(Modifier.weight(1f), belowStatusBar = false) {
            ReminderGroup(state, actions)

            ListGroup(stringResource(R.string.account_title)) {
                val login = (state.account as? Account.SignedIn)?.login
                ListRow(
                    login ?: stringResource(R.string.checking_account),
                    leading = { Avatar(login, state.avatar, size = 32.dp) },
                )
                AppDivider()
                ListRow(
                    stringResource(R.string.manage_access),
                    trailingIcon = AppIcons.ExternalLink,
                    onClick = { actions.onOpenUrl(GITHUB_APPS_URL) },
                )
                AppDivider()
                ListRow(stringResource(R.string.sign_out), destructive = true, onClick = { confirmSignOut = true })
            }

            Text(
                stringResource(R.string.version_footer, state.versionName.ifEmpty { "-" }),
                style = MaterialTheme.typography.bodySmall,
                color = c.mutedForeground,
            )
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            containerColor = c.background,
            shape = Radius.card,
            title = { Text(stringResource(R.string.sign_out_confirm_title), style = MaterialTheme.typography.titleMedium, color = c.foreground) },
            text = {
                Text(
                    stringResource(R.string.sign_out_confirm_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.mutedForeground,
                )
            },
            confirmButton = {
                AppButton(stringResource(R.string.sign_out), { confirmSignOut = false; actions.onSignOut() }, destructive = true)
            },
            dismissButton = {
                AppButton(stringResource(R.string.cancel), { confirmSignOut = false }, variant = ButtonVariant.Ghost)
            },
        )
    }
}

/** 잔디 알림: 켜고 끄는 줄 하나. 켜면 시각·간격을 고르고, 권한이 꺼져 있을 때만 안내를 보인다 */
@Composable
private fun ReminderGroup(state: HomeState, actions: HomeActions) {
    val s = state.settings
    ListGroup(stringResource(R.string.reminder_title), footer = if (s.reminderEnabled) stringResource(R.string.reminder_footer) else null) {
        ListRow(
            stringResource(R.string.reminder_toggle),
            description = when {
                !s.reminderEnabled -> stringResource(R.string.reminder_toggle_off_desc)
                state.reminderNextAt > 0 -> stringResource(
                    R.string.reminder_next_check,
                    Reminders.describe(
                        LocalContext.current,
                        java.time.Instant.ofEpochMilli(state.reminderNextAt).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime(),
                    ),
                )
                else -> null
            },
            checked = s.reminderEnabled,
            onCheckedChange = actions.onReminderToggle,
        )
        if (!s.reminderEnabled) return@ListGroup
        if (!state.notificationsAllowed) {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Alert(stringResource(R.string.notif_off_title), stringResource(R.string.notif_off_body))
                AppButton(
                    stringResource(R.string.open_notification_settings),
                    actions.onOpenNotificationSettings,
                    variant = ButtonVariant.Outline,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 시각 표시는 언어에 맞게 (한국어: 21시, 영어: 9 PM)
            val hourFormat = DateTimeFormatter.ofPattern(stringResource(R.string.reminder_hour_pattern))
            FieldLabel(stringResource(R.string.reminder_first_time))
            SegmentedControl(
                REMINDER_HOURS.map { LocalTime.of(it, 0).format(hourFormat) },
                REMINDER_HOURS.indexOf(s.reminderStartHour).coerceAtLeast(0),
                { actions.onSettingsChange(s.copy(reminderStartHour = REMINDER_HOURS[it])) },
            )
        }
        Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FieldLabel(stringResource(R.string.reminder_interval))
            SegmentedControl(
                listOf(stringResource(R.string.reminder_every_30), stringResource(R.string.reminder_every_60)),
                REMINDER_INTERVALS.indexOf(s.reminderIntervalMin).coerceAtLeast(0),
                { actions.onSettingsChange(s.copy(reminderIntervalMin = REMINDER_INTERVALS[it])) },
            )
            val timeFormat = Reminders.timeFormat(LocalContext.current)
            val times = Reminders.slots(java.time.LocalDate.now(), s).map { it.format(timeFormat) }
            Text(
                stringResource(R.string.reminder_times, times.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.mutedForeground,
            )
        }
    }
}
