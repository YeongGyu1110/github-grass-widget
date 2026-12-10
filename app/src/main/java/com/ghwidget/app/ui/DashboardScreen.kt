package com.ghwidget.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.R
import com.ghwidget.app.ui.charts.HeatmapLegend
import com.ghwidget.app.ui.components.Alert
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppDivider
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.ButtonVariant
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.Spinner
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.TABULAR
import com.ghwidget.app.widget.GraphRenderer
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
    // 이 앱은 위젯이 본체라 잔디 화면에 위젯 자리를 둔다: 아직 없으면 놓는 방법,
    // 놓았으면 위젯마다 그 위젯의 설정으로 가는 줄 (홈 화면에서 길게 누르는 길을 몰라도 찾을 수 있게)
    val widgets: @Composable () -> Unit = {
        HomeWidgets(state.widgets, state.data, state.canPinWidget, actions.onPinWidget, actions.onOpenWidgetSettings)
    }
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = actions.onRefresh) {
        ScrollPage(scrollState = scrollState) {
            // 동기화 상태 + 설정 한 줄. 계정 이름·사진은 나에게 새 정보가 아니라 설정 시트에만 둔다
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        state.refreshing -> stringResource(R.string.syncing)
                        state.waitingForNetwork -> stringResource(R.string.waiting_for_network)
                        state.data != null -> syncedText(LocalContext.current, state.data.fetchedAt)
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
                    Dashboard(data, state, monthLink, onOpenReminder, widgets)
                }
                // 첫 동기화가 실패했으면 "불러오는 중"을 띄워 두지 않고 이유와 다시 시도 버튼을 보여준다
                state.error != null && !state.refreshing -> {
                    FirstSyncFailed(state.error, actions.onRefresh)
                    widgets()
                }
                else -> {
                    Loading()
                    widgets()
                }
            }
        }
    }
}

/**
 * 잔디 화면: 위는 "지금"(연속 기록, 오늘, 최근 7일, 잔디 알림), 아래는 "1년"(달마다 작은 달력).
 * 이 앱의 일은 위젯과 연속 기록 알림이라, 열자마자 오늘 칸을 채웠는지부터 보이게 한다.
 * 위젯 자리는 놓았는지에 따라 다르다:
 * - 아직 없으면 '위젯 추가' 버튼을 두 덩어리 사이에: 처음 쓰는 사람에게 보이되 연속 기록을 밀어내지 않게
 * - 놓았으면 위젯마다 설정 줄을 맨 아래에: 가끔 여는 설정이 "지금"과 "1년" 사이를 가르지 않게
 */
@Composable
private fun Dashboard(
    data: ContributionData,
    state: HomeState,
    monthLink: MonthLink,
    onOpenReminder: () -> Unit,
    widgets: @Composable () -> Unit,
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
            // 칸을 누르면 그날이 든 달을 크게 열고 그날을 골라 둔다 (화면 가운데, 엄지가 닿는 자리의 입구)
            WeekStrip(
                data, levels, today,
                onOpenDay = monthLink.onOpenFromWeek,
                modifier = Modifier.sharedMonth(enabled = monthLink.fromWeek && monthLink.linked != null),
            )
            ReminderRow(state, todayEmpty = (data.byDate[today]?.count ?: 0) == 0, onClick = onOpenReminder)
        }
        if (state.widgets.isEmpty()) {
            Spacer(Modifier.height(28.dp))
            widgets()
        }
        Spacer(Modifier.height(44.dp))
        YearSection(data, levels, today, monthLink)
        if (state.widgets.isNotEmpty()) {
            Spacer(Modifier.height(44.dp))
            widgets()
        }
    }
}

/** 큰 숫자로 연속 기여 일수, 오른쪽에 최장 기록 */
@Composable
private fun StreakHeader(data: ContributionData, today: LocalDate) {
    val c = AppTheme.colors
    val streak = remember(data, today) { data.currentStreak(today) }
    val longest = remember(data) { data.longestStreak() }
    val isBest = streak > 0 && streak >= longest
    val best = if (isBest) stringResource(R.string.streak_is_best) else pluralResource(R.plurals.streak_best, longest, longest)
    // 화면 읽기는 "48, 일 연속, 최장 95일"처럼 끊어 읽지 않도록 한 문장으로
    val spoken = pluralResource(R.plurals.streak_spoken, streak, streak) + ", " + best
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) {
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
            best,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFeatureSettings = TABULAR,
                fontWeight = if (isBest) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (isBest) c.foreground else c.mutedForeground,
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

/**
 * 최근 1년: 제목, 달마다 작은 달력, 범례(한 달 화면처럼 달력 아래 오른쪽).
 * 달을 누를 수 있다는 건 안내 문장 대신 달 이름 옆의 › 로 보인다
 */
@Composable
private fun YearSection(data: ContributionData, levels: IntArray, today: LocalDate, monthLink: MonthLink) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            pluralResource(R.plurals.graph_headline, data.total, nf.format(data.total)),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR),
            color = c.foreground,
            modifier = Modifier.semantics { heading() },
        )
        YearCalendar(data, levels, today, monthLink)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { HeatmapLegend(levels) }
    }
}

/**
 * 홈 화면 위젯 자리. 아직 하나도 없으면 놓는 버튼만,
 * 놓았으면 위젯마다 작은 그림과 모양 요약을 보여주고 누르면 그 위젯의 설정을 연다.
 * 줄 제목은 위젯마다 다르게: 얼마나 보여주는지(크기에 따라 "최근 23주")와 색. 모두 "위젯 설정"이면
 * 위젯이 여럿일 때 작은 그림으로만 구별해야 한다.
 * 다른 크기·모양으로 하나 더 놓을 수 있게 제목 줄 오른쪽에 '추가'를 둔다
 */
@Composable
private fun HomeWidgets(
    widgets: List<PlacedWidget>,
    data: ContributionData?,
    canPin: Boolean,
    onPin: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    if (widgets.isEmpty()) {
        AddWidget(canPin, onPin)
        return
    }
    val c = AppTheme.colors
    val themeLabels = mapOf(
        ThemeMode.SYSTEM to stringResource(R.string.theme_system),
        ThemeMode.LIGHT to stringResource(R.string.theme_light),
        ThemeMode.DARK to stringResource(R.string.theme_dark),
    )
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.home_widgets_title),
                style = MaterialTheme.typography.labelMedium,
                color = c.mutedForeground,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            if (canPin) {
                // 글자 버튼의 안쪽 여백만큼 밀어 글자가 화면 오른쪽 여백에 맞게
                AppButton(
                    stringResource(R.string.add_widget_short), onPin,
                    variant = ButtonVariant.Ghost,
                    icon = AppIcons.Plus,
                    modifier = Modifier.offset(x = 16.dp),
                )
            }
        }
        // 실제 위젯과 같은 밀도로 계산해야 보여주는 주 수가 위젯과 같다
        val density = LocalContext.current.resources.displayMetrics.density
        widgets.forEachIndexed { i, w ->
            if (i > 0) AppDivider()
            val weeks = remember(w, data, density) { GraphRenderer.weeksShown(w.widthDp, w.heightDp, density, w.style, data) }
            val color = stringResource(w.style.palette.label)
            ListRow(
                if (weeks > 0) pluralResource(R.plurals.widget_row_title, weeks, weeks, color) else color,
                description = stringResource(R.string.widget_row_detail, themeLabels.getValue(w.style.theme), w.style.bgOpacity),
                showChevron = true,
                onClick = { onOpen(w.id) },
                onClickLabel = stringResource(R.string.widget_settings_title),
                leading = { WidgetThumb(w, data) },
            )
        }
    }
}

/**
 * 홈 화면에 놓인 위젯의 작은 그림: 실제 위젯과 같은 GraphRenderer 로, 그 위젯의 크기·모양 그대로 줄여서.
 * 바탕은 위젯 설정의 미리보기와 같은 홈 화면 바탕 (rememberHomeBackdrop)
 */
@Composable
private fun WidgetThumb(widget: PlacedWidget, data: ContributionData?) {
    val c = AppTheme.colors
    val res = LocalContext.current.resources
    val screenDensity = LocalDensity.current.density
    val dark = when (widget.style.theme) {
        ThemeMode.SYSTEM -> c.isDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val maxW = 64f
    val maxH = 36f
    val bmp = remember(widget, data, dark, screenDensity, res) {
        // 위젯 크기(dp)로 배치하되 픽셀은 그림 크기만큼만: 글자·칸 비율이 실제 위젯과 같다
        val scale = minOf(maxW / widget.widthDp, maxH / widget.heightDp)
        GraphRenderer.render(res, widget.widthDp, widget.heightDp, screenDensity * scale, dark, widget.style, data, null).asImageBitmap()
    }
    Box(
        Modifier
            .size(width = 72.dp, height = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(rememberHomeBackdrop())
            .border(1.dp, c.border, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bmp,
            contentDescription = null,
            modifier = Modifier
                .sizeIn(maxWidth = maxW.dp, maxHeight = maxH.dp)
                .aspectRatio(widget.widthDp / widget.heightDp),
        )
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
