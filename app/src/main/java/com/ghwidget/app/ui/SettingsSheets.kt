package com.ghwidget.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.components.SegmentedControl
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius
import java.time.format.DateTimeFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

private val REMINDER_HOURS = listOf(18, 20, 21, 22)
private val REMINDER_INTERVALS = listOf(30, 60)

/**
 * 잔디 화면 위로 아래에서 올라오는 시트. 조작이 엄지 가까이 오고, 뒤의 잔디 화면이 보여
 * 어디서 열었는지 잃지 않는다. 아래로 쓸어내리거나 바깥을 누르거나 뒤로 가면 닫힌다
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.background,
        contentColor = AppTheme.colors.foreground,
        tonalElevation = 0.dp,
        // 다크 모드에서는 시트와 뒤 화면이 같은 색이라 뒤를 더 어둡게 해 경계를 보이게 한다
        scrimColor = if (AppTheme.colors.isDark) Color.Black.copy(alpha = 0.6f) else BottomSheetDefaults.ScrimColor,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = PagePadding, end = PagePadding, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            content = content,
        )
    }
}

/** 설정(오른쪽 위 톱니바퀴): 계정과 버전. 잔디 알림은 잔디 화면의 알림 줄에서 연다 */
@Composable
fun SettingsSheet(state: HomeState, actions: HomeActions, onDismiss: () -> Unit) {
    AppSheet(onDismiss) { SettingsContent(state, actions) }
}

/** 잔디 알림 (잔디 화면의 알림 줄을 눌러 연다) */
@Composable
fun ReminderSheet(state: HomeState, actions: HomeActions, onDismiss: () -> Unit) {
    AppSheet(onDismiss) { ReminderContent(state, actions) }
}

@Composable
fun SettingsContent(state: HomeState, actions: HomeActions) {
    val c = AppTheme.colors
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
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
fun ReminderContent(state: HomeState, actions: HomeActions) {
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
                        Instant.ofEpochMilli(state.reminderNextAt).atZone(ZoneId.systemDefault()).toLocalDateTime(),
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
            val times = Reminders.slots(LocalDate.now(), s).map { it.format(timeFormat) }
            Text(
                stringResource(R.string.reminder_times, times.joinToString(", ")),
                style = MaterialTheme.typography.bodySmall,
                color = AppTheme.colors.mutedForeground,
            )
        }
    }
}
