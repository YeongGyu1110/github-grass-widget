package com.ghwidget.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.R
import com.ghwidget.app.ui.charts.CELL_RADIUS
import com.ghwidget.app.ui.charts.cellOutline
import com.ghwidget.app.ui.charts.HeatmapLegend
import com.ghwidget.app.ui.charts.readableOn
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.components.TopBar
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.TABULAR
import com.ghwidget.app.widget.Palette
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.launch

/** 큰 달력의 칸 사이 */
private val GRID_GAP = 4.dp

/** 칸 안 글자의 여백 (요일 머리글도 같은 자리에 맞춘다) */
private val CELL_INSET = 6.dp

/**
 * 한 달을 크게: 칸마다 날짜와 그날 기여 수, 위에 그달 합계·기여한 날·하루 최고.
 * 잔디 화면의 1년 달력에서 달을 눌러 연다. 좌우로 밀거나 위의 화살표로 앞뒤 달로 넘긴다
 * (잔디 화면과 같은 최근 12개월 안에서).
 */
@Composable
fun MonthScreen(data: ContributionData, month: YearMonth, onMonthChange: (YearMonth) -> Unit, onBack: () -> Unit) {
    val c = AppTheme.colors
    val levels = Palette.of(PaletteId.GREEN, dark = c.isDark).levels
    val today = LocalDate.now()
    val thisMonth = YearMonth.from(today)
    val months = remember(thisMonth) { (11 downTo 0).map { thisMonth.minusMonths(it.toLong()) } }
    val pager = rememberPagerState(initialPage = months.indexOf(month).coerceAtLeast(0)) { months.size }
    val scope = rememberCoroutineScope()
    val titleFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMM")) }
    // 넘긴 달을 기억해 두면 화면을 돌려도 그 달에 머문다
    LaunchedEffect(pager.settledPage) { onMonthChange(months[pager.settledPage]) }

    Column(Modifier.fillMaxSize().background(c.background)) {
        TopBar(months[pager.currentPage].format(titleFormat), onBack) {
            MonthArrow(AppIcons.ChevronLeft, stringResource(R.string.month_prev), enabled = pager.currentPage > 0) {
                scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
            }
            MonthArrow(AppIcons.ChevronRight, stringResource(R.string.month_next), enabled = pager.currentPage < months.lastIndex) {
                scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.Top) { page ->
            MonthPage(data, months[page], levels, today)
        }
    }
}

@Composable
private fun MonthArrow(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = AppTheme.colors
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(icon, label, tint = if (enabled) c.foreground else c.border, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun MonthPage(data: ContributionData, month: YearMonth, levels: IntArray, today: LocalDate) {
    val nf = remember { NumberFormat.getIntegerInstance() }
    val stats = remember(data, month, today) { data.monthStats(month, today) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = PagePadding, vertical = 16.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Stat(stringResource(R.string.month_total), stringResource(R.string.month_value_count, nf.format(stats.total)), Modifier.weight(1f))
            Stat(stringResource(R.string.month_active), stringResource(R.string.month_value_days, stats.activeDays), Modifier.weight(1f))
            Stat(stringResource(R.string.month_best), stringResource(R.string.month_value_count, nf.format(stats.bestDay)), Modifier.weight(1f))
        }
        Spacer(Modifier.height(32.dp))
        MonthGrid(data, month, levels, today)
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { HeatmapLegend(levels) }
    }
}

/** 요약 숫자 하나: 값 아래에 이름 (화면 읽기 프로그램은 이름부터) */
@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    val c = AppTheme.colors
    Column(modifier.clearAndSetSemantics { contentDescription = "$label, $value" }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TABULAR), color = c.foreground, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.mutedForeground, maxLines = 1)
    }
}

/** 요일 머리글 + 한 달 칸들 (그 지역의 한 주 첫날부터) */
@Composable
private fun MonthGrid(data: ContributionData, month: YearMonth, levels: IntArray, today: LocalDate) {
    val c = AppTheme.colors
    val locale = Locale.getDefault()
    val firstDay = remember { WeekFields.of(locale).firstDayOfWeek }
    val nf = remember { NumberFormat.getIntegerInstance() }
    // 칸마다 읽어 줄 날짜 (한국어: 12월 1일 (월), 영어: Mon, Dec 1)
    val dayFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMdEEE")) }
    val offset = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val weeks = (offset + month.lengthOfMonth() + 6) / 7

    Column(verticalArrangement = Arrangement.spacedBy(GRID_GAP)) {
        // 칸마다 요일까지 읽어 주므로 머리글은 화면 읽기에서 뺀다
        Row(Modifier.padding(bottom = 4.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(GRID_GAP)) {
            for (i in 0..6) {
                Text(
                    firstDay.plus(i.toLong()).getDisplayName(JTextStyle.SHORT, locale),
                    style = MaterialTheme.typography.labelSmall,
                    color = c.mutedForeground,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = CELL_INSET),
                )
            }
        }
        for (week in 0 until weeks) {
            Row(horizontalArrangement = Arrangement.spacedBy(GRID_GAP)) {
                for (col in 0..6) {
                    val d = week * 7 + col - offset + 1
                    val cell = Modifier.weight(1f).aspectRatio(1f)
                    if (d in 1..month.lengthOfMonth()) {
                        val date = month.atDay(d)
                        DayCell(date, data.byDate[date], levels, today, nf, dayFormat, cell)
                    } else {
                        Spacer(cell)
                    }
                }
            }
        }
    }
}

/**
 * 하루 칸: 잔디 색 위에 왼쪽 위 날짜, 오른쪽 아래 기여 수. 오늘은 테두리,
 * 아직 오지 않은 날은 1년 달력처럼 테두리만
 */
@Composable
private fun DayCell(
    date: LocalDate,
    day: ContributionDay?,
    levels: IntArray,
    today: LocalDate,
    nf: NumberFormat,
    dayFormat: DateTimeFormatter,
    modifier: Modifier,
) {
    val c = AppTheme.colors
    val future = date.isAfter(today)
    val isToday = date == today
    val count = if (future) 0 else day?.count ?: 0
    val shape = RoundedCornerShape(percent = (CELL_RADIUS * 100).toInt())
    val fill = Color(levels[if (count == 0) 0 else (day?.level ?: 1).coerceIn(1, 4)])
    val ink = readableOn(fill)

    val parts = mutableListOf(date.format(dayFormat))
    if (isToday) parts += stringResource(R.string.today)
    if (!future) {
        parts += if (count == 0) stringResource(R.string.no_contributions)
        else pluralResource(R.plurals.value_contributions, count, nf.format(count))
    }
    val spoken = parts.joinToString(", ")

    Box(
        modifier
            .then(if (future) Modifier.cellOutline(c.border) else Modifier.clip(shape).background(fill))
            .then(if (isToday) Modifier.border(2.dp, c.foreground, shape) else Modifier)
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(horizontal = CELL_INSET, vertical = 4.dp),
    ) {
        Text(
            "${date.dayOfMonth}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFeatureSettings = TABULAR,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            ),
            // 칠한 칸 위에서는 기여 수와 같은 색 (흐리게 하면 중간 초록 위에서 읽기 어렵다), 빈 칸은 흐린 글자색
            color = when {
                count > 0 -> ink
                isToday -> c.foreground
                else -> c.mutedForeground
            },
            modifier = Modifier.align(Alignment.TopStart),
        )
        if (count > 0) {
            Text(
                nf.format(count),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
                color = ink,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.BottomEnd),
            )
        }
    }
}
