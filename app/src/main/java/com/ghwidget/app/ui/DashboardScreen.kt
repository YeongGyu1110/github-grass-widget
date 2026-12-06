package com.ghwidget.app.ui

import android.text.format.DateFormat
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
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
import com.ghwidget.app.data.insights
import com.ghwidget.app.R
import com.ghwidget.app.ui.charts.ContributionHeatmap
import com.ghwidget.app.ui.charts.HeatmapLegend
import com.ghwidget.app.ui.charts.MonthlyBars
import com.ghwidget.app.ui.charts.WeekdayBars
import com.ghwidget.app.ui.components.Alert
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppDivider
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.ButtonVariant
import com.ghwidget.app.ui.components.SectionTitle
import com.ghwidget.app.ui.components.Spinner
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.TABULAR
import com.ghwidget.app.widget.Palette
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(state: HomeState, actions: HomeActions, onOpenSettings: () -> Unit) {
    val c = AppTheme.colors
    val account = state.account as? Account.SignedIn
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = actions.onRefresh) {
        ScrollPage {
            // 계정 + 동기화 상태 + 설정
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Avatar(account?.login, state.avatar, size = 40.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(
                        account?.login ?: stringResource(R.string.checking_account),
                        style = MaterialTheme.typography.titleMedium,
                        color = c.foreground,
                    )
                    Text(
                        when {
                            state.refreshing -> stringResource(R.string.syncing)
                            state.waitingForNetwork -> stringResource(R.string.waiting_for_network)
                            state.data != null -> stringResource(R.string.dashboard_synced, relativeTime(LocalContext.current, state.data.fetchedAt))
                            else -> stringResource(R.string.no_data_yet)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.mutedForeground,
                    )
                }
                // 48dp 누를 자리의 아이콘이 화면 오른쪽 여백에 맞도록 살짝 민다
                IconButton(onClick = onOpenSettings, modifier = Modifier.offset(x = 12.dp)) {
                    Icon(AppIcons.Settings, stringResource(R.string.settings_title), tint = c.foreground, modifier = Modifier.size(24.dp))
                }
            }

            // 이 앱은 위젯이 본체라, 홈 화면에 아직 없을 때만 놓는 방법을 알려 준다 (놓고 나면 사라진다)
            if (!state.widgetPlaced) AddWidget(state.canPinWidget, actions.onPinWidget)

            val data = state.data
            when {
                data != null && data.days.isNotEmpty() -> {
                    if (state.error != null) Alert(stringResource(R.string.sync_failed), state.error)
                    Dashboard(data)
                }
                // 첫 동기화가 실패했으면 "불러오는 중"을 띄워 두지 않고 이유와 다시 시도 버튼을 보여준다
                state.error != null && !state.refreshing -> FirstSyncFailed(state.error, actions.onRefresh)
                else -> Loading()
            }
        }
    }
}

@Composable
private fun Dashboard(data: ContributionData) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }
    // 앱 화면은 GitHub 초록 그대로 (색을 고르는 건 배경화면에 맞춰야 하는 위젯뿐)
    val levels = Palette.of(PaletteId.GREEN, dark = c.isDark).levels
    val insights = remember(data) { data.insights() }
    var selected by rememberSaveable(data.fetchedAt) { mutableStateOf<String?>(null) }
    val selectedDay = selected?.let { data.byDate[LocalDate.parse(it)] }
    // 날짜는 언어에 맞는 형식 (한국어: 12월 1일 (월), 영어: Mon, Dec 1)
    val dayFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMdEEE")) }
    val monthDay = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMd")) }
    val numbers = MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = TABULAR)

    // 잔디 그래프: GitHub 프로필처럼 문장 제목 아래 그래프
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            pluralResource(R.plurals.graph_headline, data.total, nf.format(data.total)),
            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TABULAR),
            color = c.foreground,
            modifier = Modifier.semantics { heading() },
        )
        ContributionHeatmap(data, levels, selectedDay?.date) { day -> selected = day?.date?.toString() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                selectedDay?.let { day ->
                    val count = if (day.count == 0) null else pluralResource(R.plurals.value_contributions, day.count, nf.format(day.count))
                    if (count == null) stringResource(R.string.day_summary_none, day.date.format(dayFormat))
                    else stringResource(R.string.day_summary, day.date.format(dayFormat), count)
                } ?: stringResource(R.string.graph_hint),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = TABULAR),
                color = if (selectedDay != null) c.foreground else c.mutedForeground,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.width(12.dp))
            HeatmapLegend(levels)
        }
    }

    // 숫자 요약: 이름과 값 한 줄씩
    Column {
        val best = insights.bestDay
        val today = data.byDate[LocalDate.now()]?.count ?: 0
        val rows = listOf(
            stringResource(R.string.stat_today) to pluralResource(R.plurals.value_contributions, today, nf.format(today)),
            stringResource(R.string.stat_current_streak) to data.currentStreak().let { pluralResource(R.plurals.value_days, it, it) },
            stringResource(R.string.stat_longest_streak) to data.longestStreak().let { pluralResource(R.plurals.value_days, it, it) },
            stringResource(R.string.stat_best_day) to (
                best?.let {
                    stringResource(R.string.stat_best_day_value, it.date.format(monthDay), pluralResource(R.plurals.value_contributions, it.count, nf.format(it.count)))
                } ?: stringResource(R.string.stat_no_record)
            ),
            stringResource(R.string.stat_active_days) to pluralResource(R.plurals.value_days, insights.activeDays, insights.activeDays),
            stringResource(R.string.stat_daily_average) to stringResource(R.string.stat_daily_average_value, "%.1f".format(insights.dailyAverage)),
        )
        AppDivider()
        rows.forEach { (label, value) ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 13.dp).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge, color = c.mutedForeground, modifier = Modifier.weight(1f))
                Text(value, style = numbers, color = c.foreground)
            }
            AppDivider()
        }
    }

    // 월별: 가장 많은 달은 진하게, 진행 중인 이번 달은 옅게
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(stringResource(R.string.monthly_title))
        MonthlyBars(insights.monthly, Color(levels[2]), Color(levels[4]))
    }

    // 요일별 비율
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(stringResource(R.string.weekday_title))
        WeekdayBars(insights.weekdays, Color(levels[2]), Color(levels[4]))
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
