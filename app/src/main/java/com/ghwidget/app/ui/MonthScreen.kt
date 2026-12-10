package com.ghwidget.app.ui

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.ghwidget.app.R
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.ui.charts.CELL_RADIUS
import com.ghwidget.app.ui.charts.HeatmapLegend
import com.ghwidget.app.ui.charts.drawCellOutline
import com.ghwidget.app.ui.charts.readableOn
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.ButtonVariant
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.components.TopBar
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.TABULAR
import com.ghwidget.app.ui.theme.limitFontScale
import com.ghwidget.app.widget.Palette
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 큰 달력의 칸 사이 */
private val GRID_GAP = 4.dp

/** 칸 안 글자의 여백 (요일 머리글도 같은 자리에 맞춘다) */
private val CELL_INSET = 6.dp
private val CELL_INSET_Y = 4.dp

/** 오늘 칸의 안쪽 테두리 */
private val TODAY_STROKE = 2.dp

/** 고른 날의 고리: 칸 바깥으로 SELECT_GAP 띄워 그린다 (칸 사이 간격 안에 들어간다) */
private val SELECT_GAP = 2.dp
private val SELECT_STROKE = 2.dp

/** 칸 안의 날짜와 기여 수 사이에 남길 틈 */
private val COUNT_GAP = 2.dp

/** 숫자 글자의 높이 (글자 크기에 대한 비율, 기준선부터 위로) */
private const val DIGIT_HEIGHT = 0.72f

/** 날짜와 닿지 않게 기여 수를 줄일 때 가장 작게 */
private const val MIN_COUNT_SCALE = 0.6f

/**
 * 한 달을 크게: 칸마다 날짜와 그날 기여 수, 위에 그달 합계·기여한 날·하루 최고.
 * 날짜 칸을 누르면 그날을 고른다: 칸 둘레에 고리를 두르고, 달력 위에 그날을 한 줄로 적는다.
 * 최근 7일 칸에서 열었으면 그 칸의 날이 처음부터 골라져 있다 (selected).
 * 잔디 화면의 1년 달력에서 달을 눌러 연다. 좌우로 밀거나 아래의 버튼으로 앞뒤 달로 넘긴다
 * (잔디 화면의 1년 달력과 같은 달들: 기록이 시작되는 1년 전 그달부터 이번 달까지).
 *
 * 넘길 때 버벅이지 않게:
 * - 지금 보이는 달(페이지 번호)은 제목·아래 버튼·공유 전환처럼 그 값이 필요한 작은 부분만 읽는다.
 *   여기서 읽으면 달을 넘길 때마다 보이는 달력 전체를 다시 만든다.
 * - 아래 버튼·공유 전환·잔디 화면에 알리는 '본 달'은 달력이 제자리에 완전히 멈춘 뒤에 바꾼다 (restingPage).
 *   pager.settledPage 는 손을 떼는 순간 바뀌어, 미끄러지는 애니메이션 첫 프레임에 그 일들이 몰렸다.
 * - 오늘·색 단계처럼 달력에 넘기는 값은 기억해 둔 같은 객체를 넘긴다. 매번 새로 만들면 31칸을 모두 다시 그린다.
 * - 칸은 글자 컴포저블 없이 노드 하나에 직접 그린다. 날짜·기여 수 글자는 한 번 재 둔 것을 모든 달이 함께 쓴다.
 * - 화면이 다 열리면 넘기지 않는 동안 한 프레임에 앞뒤로 한 달씩 넓혀 가며 모든 달(1년 남짓, 13달)을
 *   미리 만들어 둔다. 옆 달 하나만 만들어 두면 넘기기 시작하는 순간 그다음 달이 필요해져 그때 만들게 된다.
 */
@Composable
fun MonthScreen(
    data: ContributionData,
    month: YearMonth,
    /** 고른 날 (없으면 null). 다른 달에 있으면 그 달을 볼 때만 보인다 */
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onBack: () -> Unit,
) {
    val c = AppTheme.colors
    val levels = remember(c.isDark) { Palette.of(PaletteId.GREEN, dark = c.isDark).levels }
    // 기록을 새로 받아 올 때 다시 잡는다 (자정을 넘겨 새로 고치면 오늘도 바뀐다)
    val today = remember(data) { LocalDate.now() }
    val months = remember(data, today) { data.calendarMonths(today) }
    val pager = rememberPagerState(initialPage = months.indexOf(month).coerceAtLeast(0)) { months.size }
    val scope = rememberCoroutineScope()
    val look = rememberCellLook()

    // 달력이 제자리에 완전히 멈춘 달: 넘기는 중(손을 뗀 뒤 미끄러지는 동안 포함)에는 바뀌지 않는다
    val resting = produceState(pager.currentPage, pager) {
        snapshotFlow { pager.currentPage.takeIf { !pager.isScrollInProgress && pager.currentPageOffsetFraction == 0f } }
            .filterNotNull()
            .collect { value = it }
    }
    // 넘긴 달을 기억해 두면 화면을 돌려도 그 달에 머문다
    val currentMonths by rememberUpdatedState(months)
    val currentOnMonthChange by rememberUpdatedState(onMonthChange)
    LaunchedEffect(resting) {
        snapshotFlow { resting.value }.collect { currentOnMonthChange(currentMonths[it]) }
    }
    // 열리는 동안에는 지금 달만 만들어 전환을 가볍게. 다 열리면 넘기지 않는 틈에 한 프레임에 한 달씩 넓힌다
    val screen = LocalScreenAnimationScope.current
    var neighbors by remember { mutableIntStateOf(0) }
    LaunchedEffect(months.size) {
        screen?.let { s -> snapshotFlow { s.transition.currentState == s.transition.targetState }.first { it } }
        while (neighbors < months.size - 1) {
            snapshotFlow { pager.isScrollInProgress }.first { !it }
            withFrameNanos {}
            neighbors++
        }
    }

    Column(Modifier.fillMaxSize().background(c.background)) {
        MonthTopBar(pager, months, onBack)
        HorizontalPager(
            pager, Modifier.fillMaxWidth().weight(1f),
            beyondViewportPageCount = neighbors,
            verticalAlignment = Alignment.Top,
        ) { page ->
            // 보고 있는 달의 달력만 잔디 화면의 그 달 블록과 이어진다 (돌아갈 때 그 블록으로 줄어든다)
            val current by remember(resting, page) { derivedStateOf { page == resting.value } }
            MonthPage(data, months[page], levels, today, selected, onSelect, look, current)
        }
        MonthNav(resting, months, onGo = { target -> scope.launch { pager.animateScrollToPage(months.indexOf(target)) } })
    }
}

@Composable
private fun MonthTopBar(pager: PagerState, months: List<YearMonth>, onBack: () -> Unit) {
    val format = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMM")) }
    TopBar(months[pager.currentPage].format(format), onBack)
}

/**
 * 앞뒤 달로 넘기는 버튼: 엄지가 닿는 화면 아래에 고정하고, 넘어갈 달 이름을 적어 어디로 가는지 보이게 한다.
 * 끝 달에서는 그쪽 버튼을 비우되 자리는 지켜, 남은 버튼이 옮겨 다니지 않게 한다.
 * 버튼은 제자리에 멈춘 달(resting)을 따른다: 넘기는 도중에 버튼을 새로 만들거나 고쳐 그리느라 멈추지 않게
 * (위의 제목은 절반을 넘기면 바로 바뀐다)
 */
@Composable
private fun MonthNav(resting: State<Int>, months: List<YearMonth>, onGo: (YearMonth) -> Unit) {
    val format = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMM")) }
    val prev = months.getOrNull(resting.value - 1)
    val next = months.getOrNull(resting.value + 1)
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = PagePadding, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1f)) {
            if (prev != null) {
                AppButton(
                    prev.format(format), { onGo(prev) },
                    variant = ButtonVariant.Outline,
                    icon = AppIcons.ChevronLeft,
                    iconDescription = stringResource(R.string.month_prev),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Box(Modifier.weight(1f)) {
            if (next != null) {
                AppButton(
                    next.format(format), { onGo(next) },
                    variant = ButtonVariant.Outline,
                    trailingIcon = AppIcons.ChevronRight,
                    iconDescription = stringResource(R.string.month_next),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun MonthPage(
    data: ContributionData,
    month: YearMonth,
    levels: IntArray,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    look: CellLook,
    current: Boolean,
) {
    val stats = remember(data, month, today) { data.monthStats(month, today) }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PagePadding, vertical = 16.dp),
    ) {
        MonthStats(
            listOf(
                stringResource(R.string.month_total) to stringResource(R.string.month_value_count, look.nf.format(stats.total)),
                stringResource(R.string.month_active) to stringResource(R.string.month_value_days, stats.activeDays),
                stringResource(R.string.month_best) to stringResource(R.string.month_value_count, look.nf.format(stats.bestDay)),
            ),
        )
        Spacer(Modifier.height(20.dp))
        // 고른 날 한 줄. 아직 고르지 않았어도 자리는 지켜, 고를 때 달력이 밀려 내려가지 않게
        Box(Modifier.fillMaxWidth().heightIn(min = 24.dp), contentAlignment = Alignment.CenterStart) {
            if (selected != null && YearMonth.from(selected) == month) SelectedDay(selected, data.byDate[selected], today, look.nf)
        }
        Spacer(Modifier.height(12.dp))
        // 공유 전환은 바깥 상자에만 건다: 지금 보이는 달이 바뀌어도 달력 칸은 다시 만들지 않는다
        Box(Modifier.sharedMonth(enabled = current)) {
            MonthGrid(data, month, levels, today, selected, onSelect, look)
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { HeatmapLegend(levels) }
    }
}

/**
 * 고른 날 한 줄: "12월 2일 (수) · 27회 기여했어요". 오늘이면 날짜 뒤에 '오늘'.
 * 칸 안 글자는 크기에 한도가 있어 여기서 설정 크기 그대로 읽게 하므로, 넘치면 자르지 않고 줄을 바꾼다
 */
@Composable
private fun SelectedDay(date: LocalDate, day: ContributionDay?, today: LocalDate, nf: NumberFormat) {
    val c = AppTheme.colors
    val dayFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMdEEE")) }
    val count = day?.count ?: 0
    val dateText = date.format(dayFormat) + if (date == today) ", " + stringResource(R.string.today) else ""
    val countText = if (count == 0) stringResource(R.string.no_contributions)
    else pluralResource(R.plurals.day_contributions, count, nf.format(count))
    Text(
        "$dateText · $countText",
        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = TABULAR),
        color = c.foreground,
    )
}

/** 요약 숫자 사이 */
private val STAT_GAP = 12.dp

/**
 * 요약 숫자 셋 (이름 to 값). 셋이 나란히 들어가면 값 아래에 이름을 둔 세 칸으로,
 * 글자가 커서 한 칸에 들어가지 않으면 "이름 ... 값" 줄 셋으로 (값이 잘리거나 이름끼리 붙어 한 말처럼 읽히지 않게)
 */
@Composable
private fun MonthStats(stats: List<Pair<String, String>>) {
    val c = AppTheme.colors
    val valueStyle = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = TABULAR)
    val labelStyle = MaterialTheme.typography.bodySmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fits = remember(stats, maxWidth, valueStyle, labelStyle, density) {
            val column = with(density) { ((maxWidth - STAT_GAP * (stats.size - 1)) / stats.size).roundToPx() }
            stats.all { (label, value) ->
                measurer.measure(value, valueStyle).size.width <= column && measurer.measure(label, labelStyle).size.width <= column
            }
        }
        if (fits) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(STAT_GAP)) {
                stats.forEach { (label, value) ->
                    // 화면 읽기 프로그램은 이름부터
                    Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$label, $value" }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(value, style = valueStyle, color = c.foreground, maxLines = 1)
                        Text(label, style = labelStyle, color = c.mutedForeground, maxLines = 1)
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.forEach { (label, value) ->
                    Row(
                        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$label, $value" },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(STAT_GAP),
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.mutedForeground, modifier = Modifier.weight(1f))
                        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = TABULAR), color = c.foreground)
                    }
                }
            }
        }
    }
}

/**
 * 칸을 그리는 데 쓰는 것들: 글자 모양·색·숫자/날짜 형식, 그리고 글자를 재는 도구.
 * 화면에서 한 번 만들어 모든 달의 모든 칸이 함께 쓴다 (날짜 "1"~"31"과 기여 수는 달마다 되풀이되므로
 * 한 번 잰 글자를 다시 쓴다)
 */
private class CellLook(
    val measurer: TextMeasurer,
    /** 요일 머리글 */
    val weekday: TextStyle,
    val day: TextStyle,
    val dayToday: TextStyle,
    val count: TextStyle,
    val foreground: Color,
    val muted: Color,
    val border: Color,
    val nf: NumberFormat,
    /** 칸마다 읽어 줄 날짜 (한국어: 12월 1일 (월), 영어: Mon, Dec 1) */
    val dayFormat: DateTimeFormatter,
)

@Composable
private fun rememberCellLook(): CellLook {
    val c = AppTheme.colors
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer(cacheSize = 128)
    // 칸은 화면 폭의 1/7 로 크기가 정해지므로 칸 안 글자는 한도까지만 키운다 (limitFontScale)
    val density = LocalDensity.current
    return remember(c, type, measurer, density) {
        val day = type.labelSmall.copy(fontFeatureSettings = TABULAR, fontWeight = FontWeight.Medium).limitFontScale(density)
        CellLook(
            measurer = measurer,
            weekday = type.labelSmall.limitFontScale(density),
            day = day,
            dayToday = day.copy(fontWeight = FontWeight.Bold),
            count = type.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR).limitFontScale(density),
            foreground = c.foreground,
            muted = c.mutedForeground,
            border = c.border,
            nf = NumberFormat.getIntegerInstance(),
            dayFormat = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMdEEE")),
        )
    }
}

/** 요일 머리글 + 한 달 칸들 (그 지역의 한 주 첫날부터) */
@Composable
private fun MonthGrid(
    data: ContributionData,
    month: YearMonth,
    levels: IntArray,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    look: CellLook,
) {
    val locale = Locale.getDefault()
    val firstDay = remember { WeekFields.of(locale).firstDayOfWeek }
    val offset = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
    val weeks = (offset + month.lengthOfMonth() + 6) / 7
    // 이 달에서 오늘이 아닌 날을 고르고 있으면 오늘 테두리를 흐리게: 눈에 띄는 테두리는 고른 날 하나만
    val dimToday = selected != null && selected != today && YearMonth.from(selected) == month

    Column(verticalArrangement = Arrangement.spacedBy(GRID_GAP)) {
        // 칸마다 요일까지 읽어 주므로 머리글은 화면 읽기에서 뺀다
        Row(Modifier.padding(bottom = 4.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(GRID_GAP)) {
            for (i in 0..6) {
                Text(
                    firstDay.plus(i.toLong()).getDisplayName(JTextStyle.SHORT, locale),
                    style = look.weekday,
                    color = look.muted,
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
                        // 오늘 칸에만 넘긴다: 고른 날이 바뀌어도 나머지 칸은 다시 그리지 않게
                        DayCell(
                            date, data.byDate[date], levels, today, data.firstDate, date == selected,
                            dimToday = dimToday && date == today,
                            onSelect, look, cell,
                        )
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
 * 아직 오지 않은 날은 1년 달력처럼 테두리만, 기록이 시작되기 전의 날(1년 전 그달 앞부분)은 날짜만 흐리게.
 * 지난 날은 눌러 고를 수 있고, 고른 날은 칸 바깥에 한 칸 띄운 고리.
 * 눈에 띄는 테두리는 늘 하나만: 오늘을 고르면 고리만 (안쪽 오늘 테두리와 두 겹이 되지 않게. 오늘인 것은
 * 굵은 날짜와 고른 날 한 줄의 '오늘'로 보인다), 오늘이 아닌 날을 고르는 동안은 오늘 테두리를 흐린 글자색으로 (dimToday).
 * 글자가 커서 날짜와 기여 수가 닿으면 기여 수를 줄인다.
 * 글자 컴포저블·자르기·물결 없이 노드 하나에 모두 그린다 (한 달에 31칸이라 새 달을 만들 때의 비용이 크다)
 */
@Composable
private fun DayCell(
    date: LocalDate,
    day: ContributionDay?,
    levels: IntArray,
    today: LocalDate,
    firstDate: LocalDate?,
    isSelected: Boolean,
    /** 오늘 칸인데 다른 날을 고르고 있음: 테두리를 흐리게 */
    dimToday: Boolean,
    onSelect: (LocalDate) -> Unit,
    look: CellLook,
    modifier: Modifier,
) {
    val res = LocalContext.current.resources
    val before = firstDate != null && date.isBefore(firstDate)
    val future = date.isAfter(today)
    val isToday = date == today
    val selectable = !before && !future
    val count = if (selectable) day?.count ?: 0 else 0
    val fill = Color(levels[if (count == 0) 0 else (day?.level ?: 1).coerceIn(1, 4)])

    Spacer(
        modifier
            .then(if (selectable) Modifier.pointerInput(date, onSelect) { detectTapGestures { onSelect(date) } } else Modifier)
            .clearAndSetSemantics {
                contentDescription = spokenDay(res, look, date, isToday, future, before, count)
                if (selectable) {
                    role = Role.Button
                    this.selected = isSelected
                    onClick { onSelect(date); true }
                }
            }
            .drawWithCache {
                val dayText = look.measurer.measure("${date.dayOfMonth}", if (isToday) look.dayToday else look.day)
                fun measureCount(scale: Float) = look.measurer.measure(
                    look.nf.format(count),
                    if (scale == 1f) look.count else look.count.copy(
                        fontSize = look.count.fontSize * scale,
                        lineHeight = if (look.count.lineHeight.isSpecified) look.count.lineHeight * scale else look.count.lineHeight,
                    ),
                    softWrap = false, maxLines = 1,
                )
                val countText = if (count == 0) null else {
                    // 날짜(왼쪽 위)와 기여 수(오른쪽 아래)가 가로로도 세로로도 닿으면 기여 수를 줄인다.
                    // 세로는 글자 상자가 아니라 숫자 모양(기준선과 그 위 숫자 높이)으로 잰다: 상자의 빈 위아래끼리는 겹쳐도 된다
                    val full = measureCount(1f)
                    val gap = COUNT_GAP.toPx()
                    val dayRight = CELL_INSET.toPx() + dayText.size.width
                    val dayBottom = CELL_INSET_Y.toPx() + dayText.firstBaseline
                    val countLeft = size.width - CELL_INSET.toPx() - full.size.width
                    val countBaseline = size.height - CELL_INSET_Y.toPx() - full.size.height + full.firstBaseline
                    val digitHeight = look.count.fontSize.toPx() * DIGIT_HEIGHT
                    if (dayRight + gap > countLeft && dayBottom + gap > countBaseline - digitHeight) {
                        // 날짜 아래로 비키거나 옆으로 비키거나, 덜 줄여도 되는 쪽
                        val byHeight = (countBaseline - dayBottom - gap) / digitHeight
                        val byWidth = (size.width - CELL_INSET.toPx() * 2 - dayText.size.width - gap) / full.size.width
                        measureCount(maxOf(byHeight, byWidth).coerceIn(MIN_COUNT_SCALE, 1f))
                    } else full
                }
                val radius = CornerRadius(size.minDimension * CELL_RADIUS)
                val ink = readableOn(fill)
                val dayColor = when {
                    before -> look.muted.copy(alpha = 0.5f)
                    count > 0 -> ink
                    isToday -> look.foreground
                    else -> look.muted
                }
                val inX = CELL_INSET.toPx()
                val inY = CELL_INSET_Y.toPx()
                onDrawBehind {
                    if (isSelected) drawSelectionRing(look.foreground)
                    when {
                        before -> Unit
                        future -> drawCellOutline(look.border, Offset.Zero, size, radius)
                        else -> drawRoundRect(fill, cornerRadius = radius)
                    }
                    if (isToday && !isSelected) {
                        val w = TODAY_STROKE.toPx()
                        drawRoundRect(
                            if (dimToday) look.muted else look.foreground,
                            topLeft = Offset(w / 2, w / 2),
                            size = Size(size.width - w, size.height - w),
                            cornerRadius = CornerRadius(radius.x - w / 2),
                            style = Stroke(w),
                        )
                    }
                    drawText(dayText, color = dayColor, topLeft = Offset(inX, inY))
                    if (countText != null) {
                        drawText(
                            countText,
                            color = ink,
                            topLeft = Offset(size.width - inX - countText.size.width, size.height - inY - countText.size.height),
                        )
                    }
                }
            },
    )
}

/** 칸마다 읽어 줄 문장: "12월 1일 (월), 오늘, 5회" (화면 읽기 프로그램이 물을 때만 만든다) */
private fun spokenDay(
    res: Resources, look: CellLook, date: LocalDate,
    isToday: Boolean, future: Boolean, before: Boolean, count: Int,
): String {
    val parts = mutableListOf(date.format(look.dayFormat))
    if (before) {
        parts += res.getString(R.string.before_records)
    } else {
        if (isToday) parts += res.getString(R.string.today)
        if (!future) {
            parts += if (count == 0) res.getString(R.string.no_contributions)
            else res.getQuantityString(R.plurals.value_contributions, count, look.nf.format(count))
        }
    }
    return parts.joinToString(", ")
}

private fun DrawScope.drawSelectionRing(color: Color) {
    val out = (SELECT_GAP + SELECT_STROKE / 2).toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(-out, -out),
        size = Size(size.width + out * 2, size.height + out * 2),
        cornerRadius = CornerRadius(size.minDimension * CELL_RADIUS + out),
        style = Stroke(SELECT_STROKE.toPx()),
    )
}
