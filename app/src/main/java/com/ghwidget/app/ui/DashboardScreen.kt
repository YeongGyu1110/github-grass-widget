package com.ghwidget.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.R
import com.ghwidget.app.ui.charts.HeatmapLegend
import com.ghwidget.app.ui.components.Alert
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.ButtonVariant
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.Spinner
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.TABULAR
import com.ghwidget.app.widget.Palette
import java.text.NumberFormat
import java.time.LocalDate
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ghwidget.app.reminder.Reminders
import com.ghwidget.app.ui.charts.WeekStrip
import com.ghwidget.app.ui.charts.YearCalendar
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    state: HomeState,
    actions: HomeActions,
    scrollState: ScrollState,
    onOpenSettings: () -> Unit,
    onOpenReminder: () -> Unit,
    monthLink: MonthLink,
) {
    val c = AppTheme.colors
    // 이 앱은 위젯이 본체라, 홈 화면에 아직 없을 때만 놓는 방법을 알려 준다 (놓고 나면 사라진다)
    val addWidget: (@Composable () -> Unit)? =
        if (state.widgetPlaced) null else ({ AddWidget(state.canPinWidget, actions.onPinWidget) })
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = actions.onRefresh) {
        ScrollPage(scrollState = scrollState) {
            // 동기화 상태 + 설정 한 줄. 계정 이름·사진은 나에게 새 정보가 아니라 설정 시트에만 둔다
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        state.refreshing -> stringResource(R.string.syncing)
                        state.waitingForNetwork -> stringResource(R.string.waiting_for_network)
                        state.data != null -> stringResource(R.string.dashboard_synced, relativeTime(LocalContext.current, state.data.fetchedAt))
                        else -> stringResource(R.string.no_data_yet)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.mutedForeground,
                    modifier = Modifier.weight(1f),
                )
                // 48dp 누를 자리의 아이콘이 화면 오른쪽 여백에 맞도록 살짝 민다
                IconButton(onClick = onOpenSettings, modifier = Modifier.offset(x = 12.dp)) {
                    Icon(AppIcons.Settings, stringResource(R.string.settings_title), tint = c.foreground, modifier = Modifier.size(24.dp))
                }
            }

            val data = state.data
            when {
                data != null && data.days.isNotEmpty() -> {
                    if (state.error != null) Alert(stringResource(R.string.sync_failed), state.error)
                    Dashboard(data, state, monthLink, onOpenReminder, addWidget)
                }
                // 첫 동기화가 실패했으면 "불러오는 중"을 띄워 두지 않고 이유와 다시 시도 버튼을 보여준다
                state.error != null && !state.refreshing -> {
                    FirstSyncFailed(state.error, actions.onRefresh)
                    addWidget?.invoke()
                }
                else -> {
                    Loading()
                    addWidget?.invoke()
                }
            }
        }
    }
}

/**
 * 잔디 화면: 위는 "지금"(연속 기록, 오늘, 최근 7일, 잔디 알림), 아래는 "1년"(달마다 작은 달력).
 * 이 앱의 일은 위젯과 연속 기록 알림이라, 열자마자 오늘 칸을 채웠는지부터 보이게 한다.
 * 위젯 추가(아직 홈 화면에 없을 때)는 두 덩어리 사이에: 처음 쓰는 사람에게 보이되 연속 기록을 밀어내지 않게
 */
@Composable
private fun Dashboard(
    data: ContributionData,
    state: HomeState,
    monthLink: MonthLink,
    onOpenReminder: () -> Unit,
    addWidget: (@Composable () -> Unit)?,
) {
    val c = AppTheme.colors
    val levels = Palette.of(PaletteId.GREEN, dark = c.isDark).levels
    // 자정까지 남은 시간을 보여주므로 1분마다 다시 그린다
    val now by produceState(LocalDateTime.now(), state.resumedAt) {
        while (true) {
            value = LocalDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val today = now.toLocalDate()

    // 두 덩어리 사이는 덩어리 안 간격(20dp)보다 확실히 넓게
    Column {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            StreakHeader(data, today)
            TodayStatus(data, today, now)
            // 칸을 누르면 그날이 든 달을 크게 (화면 가운데, 엄지가 닿는 자리의 입구)
            WeekStrip(
                data, levels, today,
                onOpenMonth = monthLink.onOpenFromWeek,
                modifier = Modifier.sharedMonth(enabled = monthLink.fromWeek && monthLink.linked != null),
            )
            ReminderRow(state, todayEmpty = (data.byDate[today]?.count ?: 0) == 0, onClick = onOpenReminder)
        }
        if (addWidget != null) {
            Spacer(Modifier.height(28.dp))
            addWidget()
        }
        Spacer(Modifier.height(44.dp))
        YearSection(data, levels, today, monthLink)
    }
}

/** 큰 숫자로 연속 기여 일수, 오른쪽에 최장 기록 */
@Composable
private fun StreakHeader(data: ContributionData, today: LocalDate) {
    val c = AppTheme.colors
    val streak = remember(data, today) { data.currentStreak(today) }
    val longest = remember(data) { data.longestStreak() }
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(
            "$streak",
            style = TextStyle(fontSize = 64.sp, lineHeight = 64.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-2).sp, fontFeatureSettings = TABULAR),
            color = c.foreground,
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            pluralResource(R.plurals.streak_unit, streak),
            style = MaterialTheme.typography.titleLarge,
            color = c.foreground,
            modifier = Modifier.alignByBaseline().padding(start = 4.dp),
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (streak > 0 && streak >= longest) stringResource(R.string.streak_is_best)
            else pluralResource(R.plurals.streak_best, longest, longest),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFeatureSettings = TABULAR,
                fontWeight = if (streak > 0 && streak >= longest) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (streak > 0 && streak >= longest) c.foreground else c.mutedForeground,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/** 오늘 한 줄: 기여했으면 몇 번인지, 아니면 자정까지 남은 시간(연속 기록이 걸려 있을 때) */
@Composable
private fun TodayStatus(data: ContributionData, today: LocalDate, now: LocalDateTime) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }
    val count = data.byDate[today]?.count ?: 0
    val atRisk = count == 0 && data.currentStreak(today) > 0
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            if (count > 0) pluralResource(R.plurals.today_done, count, nf.format(count)) else stringResource(R.string.today_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = c.foreground,
        )
        if (atRisk) {
            val left = Duration.between(now, today.plusDays(1).atStartOfDay()).toMinutes().coerceAtLeast(0)
            val leftText = if (left >= 60) stringResource(R.string.left_hm, left / 60, left % 60) else stringResource(R.string.left_m, left)
            Text(stringResource(R.string.today_left, leftText), style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TABULAR), color = c.mutedForeground)
        }
    }
}

/**
 * 잔디 알림 한 줄: 오늘 칸과 붙어 있는 기능이라 설정 깊숙이가 아니라 여기에 둔다.
 * 켜져 있으면 언제부터 얼마마다인지(오늘 칸이 비어 있으면 다음 확인 시각도), 누르면 알림 시트
 */
@Composable
private fun ReminderRow(state: HomeState, todayEmpty: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    val s = state.settings
    val blocked = s.reminderEnabled && !state.notificationsAllowed
    val status = when {
        !s.reminderEnabled -> stringResource(R.string.reminder_row_off)
        blocked -> stringResource(R.string.notif_off_title)
        else -> {
            val hour = LocalTime.of(s.reminderStartHour, 0).format(DateTimeFormatter.ofPattern(stringResource(R.string.reminder_hour_pattern)))
            val schedule = stringResource(if (s.reminderIntervalMin <= 30) R.string.reminder_row_every_30 else R.string.reminder_row_every_60, hour)
            if (todayEmpty && state.reminderNextAt > 0) {
                val next = Instant.ofEpochMilli(state.reminderNextAt).atZone(ZoneId.systemDefault()).toLocalDateTime()
                schedule + " · " + stringResource(R.string.reminder_next_check, Reminders.describe(LocalContext.current, next))
            } else {
                schedule
            }
        }
    }
    ListRow(
        stringResource(R.string.reminder_title),
        description = status,
        descriptionColor = if (blocked) c.destructive else null,
        showChevron = true,
        onClick = onClick,
        leading = {
            Icon(
                AppIcons.Bell, null,
                tint = if (s.reminderEnabled && !blocked) c.foreground else c.mutedForeground,
                modifier = Modifier.size(20.dp),
            )
        },
    )
}

/** 최근 1년: 제목, 고른 날(또는 안내)과 범례, 달마다 작은 달력 */
@Composable
private fun YearSection(data: ContributionData, levels: IntArray, today: LocalDate, monthLink: MonthLink) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            pluralResource(R.plurals.graph_headline, data.total, nf.format(data.total)),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR),
            color = c.foreground,
            modifier = Modifier.semantics { heading() },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.graph_hint),
                style = MaterialTheme.typography.bodySmall,
                color = c.mutedForeground,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            HeatmapLegend(levels)
        }
        Spacer(Modifier.height(4.dp))
        YearCalendar(data, levels, today, monthLink)
    }
}

/** 홈 화면에 위젯 놓기. 런처가 바로 놓기를 지원하지 않으면 직접 놓는 방법 */
@Composable
private fun AddWidget(canPin: Boolean, onPin: () -> Unit) {
    if (canPin) {
        AppButton(
            stringResource(R.string.add_widget),
            onPin,
            variant = ButtonVariant.Outline,
            icon = AppIcons.Plus,
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        Text(stringResource(R.string.add_widget_manual), style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.mutedForeground)
    }
}

@Composable
private fun FirstSyncFailed(message: String, onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Alert(stringResource(R.string.sync_failed), message)
        AppButton(stringResource(R.string.try_again), onRetry, variant = ButtonVariant.Outline, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Loading() {
    Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spinner(size = 20.dp)
            Text(stringResource(R.string.loading_contributions), style = MaterialTheme.typography.bodySmall, color = AppTheme.colors.mutedForeground)
        }
    }
}
