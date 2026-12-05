package com.ghwidget.app.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ghwidget.app.data.DiagLog
import com.ghwidget.app.data.ThemeMode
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
import com.ghwidget.app.ui.components.PageHeader
import com.ghwidget.app.ui.components.SegmentedControl
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius
import java.time.format.DateTimeFormatter
import java.time.LocalTime

private val REMINDER_HOURS = listOf(18, 20, 21, 22)
private val REMINDER_INTERVALS = listOf(30, 60)

/** 설정은 한 화면. 진단 기록만 따로 연다 */
private enum class SettingsPage { HOME, DIAGNOSTICS }

@Composable
fun SettingsTab(state: HomeState, actions: HomeActions) {
    // rememberSaveable: 언어를 바꿔 화면이 다시 만들어져도 보던 화면에 머문다
    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    when (page) {
        SettingsPage.HOME -> SettingsHome(state, actions) { page = SettingsPage.DIAGNOSTICS }
        SettingsPage.DIAGNOSTICS -> DiagnosticsPage(actions) { page = SettingsPage.HOME }
    }
}

@Composable
private fun SettingsHome(state: HomeState, actions: HomeActions, openDiagnostics: () -> Unit) {
    val c = AppTheme.colors
    val s = state.settings
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    TabPage {
        PageHeader(stringResource(R.string.settings_title))

        ListGroup(stringResource(R.string.settings_section_display)) {
            Column(Modifier.padding(top = 8.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FieldLabel(stringResource(R.string.field_theme))
                val themes = listOf(ThemeMode.SYSTEM, ThemeMode.LIGHT, ThemeMode.DARK)
                SegmentedControl(
                    listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
                    themes.indexOf(s.appTheme),
                    { actions.onSettingsChange(s.copy(appTheme = themes[it])) },
                )
            }
            if (state.languageSupported) {
                Column(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldLabel(stringResource(R.string.language_title))
                    val languages = listOf("", "en", "ko")
                    SegmentedControl(
                        listOf(stringResource(R.string.language_system), stringResource(R.string.lang_english), stringResource(R.string.lang_korean)),
                        languages.indexOf(state.appLanguage).coerceAtLeast(0),
                        { actions.onLanguageChange(languages[it]) },
                    )
                }
            }
        }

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

        ListGroup(stringResource(R.string.about_title)) {
            ListRow(stringResource(R.string.diagnostics), showChevron = true, onClick = openDiagnostics)
            AppDivider()
            ListRow(stringResource(R.string.source_code), trailingIcon = AppIcons.ExternalLink, onClick = { actions.onOpenUrl(REPO_URL) })
            AppDivider()
            ListRow(stringResource(R.string.version), value = state.versionName.ifEmpty { "-" })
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

/**
 * 진단 기록: 동기화·로그인·토큰 갱신·잔디 알림 기록 (최신순).
 * 필터는 서로 독립인 두 가지:
 * - 종류 칩(여러 개 선택 가능): "전체"는 아무 종류도 고르지 않은 상태이고, 누르면 종류 선택을 지운다.
 *   네 종류를 다 골라도 "전체"로 바꾸지 않는다 (고른 상태에서 하나만 빼는 경우가 있으므로)
 * - 제목 옆 "오류만": 종류와 다른 기준이라 따로 둔다
 * 칩의 건수는 다른 쪽 필터를 반영해, 누르면 몇 건이 보일지 알려 준다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticsPage(actions: HomeActions, onBack: () -> Unit) {
    val c = AppTheme.colors
    val context = LocalContext.current
    var entries by remember { mutableStateOf(actions.loadDiagnostics()) }
    var kinds by remember { mutableStateOf(emptySet<DiagLog.Kind>()) }
    var errorsOnly by remember { mutableStateOf(false) }
    val ofSeverity = if (errorsOnly) entries.filter { it.isError } else entries
    val ofKinds = if (kinds.isEmpty()) entries else entries.filter { it.kind in kinds }
    val shown = ofKinds.filter { !errorsOnly || it.isError }
    val filtered = kinds.isNotEmpty() || errorsOnly
    BackHandler(onBack = onBack)

    TabPage {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
            // 48dp 누를 자리, 아이콘은 왼쪽 여백에 맞춰 살짝 당긴다
            IconButton(onClick = onBack, modifier = Modifier.padding(end = 4.dp)) {
                Icon(AppIcons.ChevronLeft, stringResource(R.string.back), tint = c.foreground, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.diagnostics),
                    style = MaterialTheme.typography.headlineSmall,
                    color = c.foreground,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    if (filtered) stringResource(R.string.diag_summary_filtered, shown.size, entries.size) else pluralResource(R.plurals.diag_summary, entries.size, entries.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.mutedForeground,
                )
            }
            FilterChip(
                stringResource(R.string.diag_errors_only), ofKinds.count { it.isError }, selected = errorsOnly,
                destructive = true, icon = AppIcons.AlertCircle,
            ) { errorsOnly = !errorsOnly }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(stringResource(R.string.diag_all), ofSeverity.size, selected = kinds.isEmpty()) { kinds = emptySet() }
                DiagLog.Kind.entries.forEach { kind ->
                    FilterChip(stringResource(kind.label), ofSeverity.count { it.kind == kind }, selected = kind in kinds) {
                        kinds = if (kind in kinds) kinds - kind else kinds + kind
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppButton(
                    if (filtered) stringResource(R.string.diag_copy_shown) else stringResource(R.string.diag_copy),
                    {
                        actions.onCopyDiagnostics(shown.reversed().joinToString("\n") { it.line })
                        Toast.makeText(context, context.resources.getQuantityString(R.plurals.diag_copied, shown.size, shown.size), Toast.LENGTH_SHORT).show()
                    },
                    variant = ButtonVariant.Outline,
                    icon = AppIcons.Copy,
                    enabled = shown.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
                AppButton(
                    stringResource(R.string.diag_clear_all),
                    { actions.onClearDiagnostics(); entries = emptyList() },
                    variant = ButtonVariant.Outline,
                    destructive = true,
                    enabled = entries.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        // 기록은 한 덩어리 글이라 한 단계 들어간 면에 모아 둔다
        Column(
            Modifier
                .fillMaxWidth()
                .clip(Radius.card)
                .background(c.surface)
                .border(1.dp, c.border, Radius.card)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (shown.isEmpty()) {
                Text(
                    if (entries.isEmpty()) stringResource(R.string.diag_empty) else stringResource(R.string.diag_empty_filtered),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.mutedForeground,
                )
            } else {
                shown.forEach { DiagnosticsEntry(it) }
            }
        }
    }
}

/** 기록 한 건: 시각과 종류 한 줄 + 내용 */
@Composable
private fun DiagnosticsEntry(entry: DiagLog.Entry) {
    val c = AppTheme.colors
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "${entry.time}   ${stringResource(entry.kind.label)}",
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            color = c.mutedForeground,
        )
        Text(
            entry.message,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = if (entry.isError) c.destructive else c.foreground,
        )
    }
}

/** 골라 보기 칩: 고르면 채워진다 */
@Composable
private fun FilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    destructive: Boolean = false,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val c = AppTheme.colors
    val fill = if (destructive) c.destructive else c.foreground
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(Radius.pill)
            .then(if (selected) Modifier.background(fill) else Modifier.border(1.dp, c.border, Radius.pill))
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // 채워진 칩의 글자는 바탕색 (라이트: 흰색, 다크: 짙은 색)
        val fg = if (selected) c.background else c.foreground
        if (icon != null) {
            Icon(icon, null, Modifier.size(14.dp), tint = if (selected) fg else if (destructive) c.destructive else c.mutedForeground)
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
        Text("$count", style = MaterialTheme.typography.labelMedium, color = if (selected) fg.copy(alpha = 0.75f) else c.mutedForeground)
    }
}
