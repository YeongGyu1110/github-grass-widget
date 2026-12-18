package com.ghwidget.app.ui

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.annotation.PluralsRes
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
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
import com.ghwidget.app.data.ActivityItem
import com.ghwidget.app.data.ActivitySummary
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.ItemState
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.Repo
import com.ghwidget.app.data.activityRange
import com.ghwidget.app.ui.charts.CELL_RADIUS
import com.ghwidget.app.ui.charts.HeatmapLegend
import com.ghwidget.app.ui.charts.drawCellOutline
import com.ghwidget.app.ui.charts.readableOn
import com.ghwidget.app.ui.components.Alert
import com.ghwidget.app.ui.components.AppButton
import com.ghwidget.app.ui.components.AppDivider
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.components.ButtonVariant
import com.ghwidget.app.ui.components.ListGroup
import com.ghwidget.app.ui.components.ListRow
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.components.SectionTitle
import com.ghwidget.app.ui.components.Spinner
import com.ghwidget.app.ui.components.TopBar
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius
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
import kotlin.math.roundToInt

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
 * 날짜 칸을 누르면 그날을 고른다: 칸 둘레에 고리를 두르고, 달력 아래에 그날 한 일(커밋한 저장소, 연 PR·이슈 등)을 적는다.
 * 고르지 않았으면 그 달 전체의 한 일. 고른 날을 다시 누르면 고르지 않은 상태로.
 * 최근 7일 칸에서 열었으면 그 칸의 날이 처음부터 골라져 있다 (selected).
 * 한 일은 그 달을 볼 때(제자리에 멈췄을 때) 받아 온다 (onLoadActivity).
 * 잔디 화면의 1년 달력에서 달을 눌러 연다. 좌우로 밀거나 아래의 버튼으로 앞뒤 달로 넘긴다
 * (잔디 화면의 1년 달력과 같은 달들: 기록이 시작되는 1년 전 그달부터 이번 달까지).
 * 넘어간 달은 늘 맨 위(달력)부터 보인다: 떠난 달은 내려 둔 자리를 잊는다.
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
    /** 날짜를 고르거나(같은 날이면 고르지 않은 상태로) null 이면 고르지 않은 상태로 */
    onSelect: (LocalDate?) -> Unit,
    onMonthChange: (YearMonth) -> Unit,
    onBack: () -> Unit,
    /** 달마다 받아 온 한 일 */
    activity: Map<YearMonth, ActivityState> = emptyMap(),
    onLoadActivity: (month: YearMonth, retry: Boolean) -> Unit = { _, _ -> },
    onOpenUrl: (String) -> Unit = {},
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
    // 보는 달의 한 일을 받아 온다. 잔디 달력을 새로 받으면(동기화) 다시 확인한다
    val currentOnLoad by rememberUpdatedState(onLoadActivity)
    LaunchedEffect(resting, data) {
        snapshotFlow { resting.value }.collect { currentOnLoad(currentMonths[it], false) }
    }
    // 달력 쪽에 넘기는 동작은 같은 객체로: 받아 온 한 일이 바뀔 때마다 모든 달을 다시 만들지 않게
    val retry = remember { { m: YearMonth -> currentOnLoad(m, true) } }
    val currentOnOpenUrl by rememberUpdatedState(onOpenUrl)
    val openUrl = remember { { url: String -> currentOnOpenUrl(url) } }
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
            MonthPage(data, months[page], levels, today, selected, onSelect, look, current, activity[months[page]], retry, openUrl)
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
 * (위의 제목은 절반을 넘기면 바로 바뀐다).
 * 버튼 위의 경계선은 버튼이 아니라 달마다의 화면이 그린다 (cutLine)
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
    onSelect: (LocalDate?) -> Unit,
    look: CellLook,
    current: Boolean,
    activity: ActivityState?,
    onRetry: (YearMonth) -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val stats = remember(data, month, today) { data.monthStats(month, today) }
    val scroll = rememberScrollState()
    // 다른 달로 넘어가면 이 달은 맨 위(달력)로 되돌려 둔다: 다시 왔을 때 목록 한가운데가 아니라 달력부터 보이게.
    // 이 달이 화면 밖으로 완전히 나간 뒤에(current 는 달력이 멈춘 뒤에 바뀐다) 되돌리므로 움직이는 게 보이지 않는다
    LaunchedEffect(current) { if (!current) scroll.scrollTo(0) }

    val density = LocalDensity.current
    val pin = remember(density) {
        with(density) {
            WeekPin(
                gap = GRID_GAP.roundToPx(),
                top = PIN_TOP.roundToPx(),
                // 고른 날의 고리가 칸 밖으로 나오는 만큼 + 경계선
                below = (SELECT_GAP + SELECT_STROKE + PIN_BOTTOM).roundToPx() + 1.dp.roundToPx(),
            )
        }
    }
    val picked = selected?.takeIf { YearMonth.from(it) == month }
    val week = picked?.let { weekOf(month, it) }
    val stage by remember(pin, week) { derivedStateOf { pin.stage(scroll.value, week) } }

    // 반쯤 접힌 채(머리글만 붙고 앞 주들이 그 밑에 걸친 채) 멈추지 않게: 손을 떼면 가까운 쪽으로 마저 접거나 편다
    LaunchedEffect(pin, week) {
        if (week == null) return@LaunchedEffect
        snapshotFlow { scroll.isScrollInProgress }.collect { moving ->
            if (moving) return@collect
            val fold = pin.foldRange(week) ?: return@collect
            val v = scroll.value
            if (v > fold.first && v < fold.last) scroll.animateScrollTo(if (v - fold.first < fold.last - v) fold.first else fold.last)
        }
    }

    // 접힌 주에서 다른 날을 고르면(또는 고른 날을 다시 눌러 그 달 전체로) 새 목록을 처음부터: 지금 자리에 두면 목록 중간이나 끝이 보인다
    var jumpToList by remember { mutableStateOf(false) }
    val currentOnSelect by rememberUpdatedState(onSelect)
    val selectFromPin = remember { { d: LocalDate -> jumpToList = true; currentOnSelect(d) } }
    val sectionGap = with(density) { SECTION_GAP.roundToPx() }
    LaunchedEffect(picked) {
        if (!jumpToList) return@LaunchedEffect
        jumpToList = false
        withFrameNanos {} // 새 목록이 놓인 뒤에
        val above = if (picked != null) pin.foldedHeight else 0
        scroll.animateScrollTo((pin.sectionTop - above - sectionGap).coerceAtLeast(0))
    }

    // 고른 날이 있으면 목록이 짧아도 달력을 끝까지 접을 수 있게: 접힌 주 밑에 그날 제목이 섰을 때 화면이 차도록 목록 자리를 늘린다
    var viewport by remember { mutableIntStateOf(0) }
    val sectionMin = if (picked == null) 0.dp
    else with(density) { (viewport - pin.foldedHeight - sectionGap - PAGE_PADDING_Y.roundToPx()).coerceAtLeast(0).toDp() }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it.height }
            .cutLine(AppTheme.colors.border) { pin.sectionEnd - scroll.value },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .onPlaced { pin.content = it }
                .padding(horizontal = PagePadding, vertical = PAGE_PADDING_Y),
        ) {
            MonthStats(
                listOf(
                    stringResource(R.string.month_total) to stringResource(R.string.month_value_count, look.nf.format(stats.total)),
                    stringResource(R.string.month_active) to stringResource(R.string.month_value_days, stats.activeDays),
                    stringResource(R.string.month_best) to stringResource(R.string.month_value_count, look.nf.format(stats.bestDay)),
                ),
            )
            Spacer(Modifier.height(24.dp))
            // 공유 전환은 바깥 상자에만 건다: 지금 보이는 달이 바뀌어도 달력 칸은 다시 만들지 않는다
            Box(Modifier.sharedMonth(enabled = current)) {
                MonthGrid(data, month, levels, today, selected, onSelect, look, pin)
            }
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { HeatmapLegend(levels) }
            Spacer(Modifier.height(32.dp))
            Box(
                Modifier
                    .onPlaced { pin.placeSection(it) }
                    .heightIn(min = sectionMin)
                    // 늘린 자리를 뺀, 실제 내용의 높이
                    .wrapContentHeight(Alignment.Top)
                    .onSizeChanged { pin.sectionHeight = it.height },
            ) {
                ActivitySection(
                    data, month, today,
                    selected = picked,
                    state = activity,
                    nf = look.nf,
                    // 비율 막대는 잔디의 가장 진한 칸 색: 달력과 같은 '많음'의 색
                    barColor = Color(levels.last()),
                    onRetry = { onRetry(month) },
                    onOpenUrl = onOpenUrl,
                )
            }
        }
        if (stage != PinStage.None && week != null) {
            PinnedWeek(
                data, month, week, levels, today, selected, selectFromPin, look,
                showWeek = stage == PinStage.Week,
                scroll = scroll,
            )
        }
    }
}

/** 한 달 화면 내용의 위아래 여백 */
private val PAGE_PADDING_Y = 16.dp

/** 경계선이 흐려지기 시작하는, 남은 내용의 높이 */
private val CUT_LINE_FADE = 16.dp

/**
 * 아래 끝에서 내용이 잘리면 긋는 경계선 (그 밑은 달을 넘기는 버튼): 목록이 글자 중간에서 끝나 깨진 것처럼 보이지 않게.
 * 달마다의 화면에 그어 달력과 함께 넘어간다. 버튼 쪽에 하나만 두면 넘기는 동안 떠나는 달의 선이 남아 있다가
 * 멈춘 뒤에 따로 나타나거나 사라진다.
 * 짙기는 시간이 아니라 남은 내용을 따른다: 끝에 가까워질수록 흐려지고, 다 보이면 없다 (밑에 빈 자리만 남았을 때도 없다).
 *
 * contentEnd: 이 화면 위 끝에서 잰 내용의 아래 끝 (그리기 단계에서만 읽는다)
 */
private fun Modifier.cutLine(color: Color, contentEnd: () -> Int) = drawWithContent {
    drawContent()
    val hidden = contentEnd() - size.height
    if (hidden > 0f) {
        val stroke = 1.dp.toPx()
        drawRect(
            color.copy(alpha = color.alpha * (hidden / CUT_LINE_FADE.toPx()).coerceAtMost(1f)),
            topLeft = Offset(0f, size.height - stroke),
            size = Size(size.width, stroke),
        )
    }
}

/** 접힌 달력의 요일 머리글이 상단바 밑에서 띄울 틈 */
private val PIN_TOP = 8.dp

/** 접힌 주 밑, 경계선까지의 틈 (고른 날의 고리 바깥) */
private val PIN_BOTTOM = 4.dp

/** 접힌 달력에서 고른 날을 바꿨을 때 그날 제목 위에 남길 틈 */
private val SECTION_GAP = 16.dp

private enum class PinStage { None, Header, Week }

/**
 * 접히는 달력: 날짜를 고른 채 목록을 보려고 내리면 달력이 고른 날의 주 한 줄로 접혀 상단바 밑에 붙는다.
 * 달력은 그대로 올라가다가 요일 머리글이 위에 닿으면 거기 멈추고(Header), 그 밑으로 앞 주들이 지나가
 * 고른 날의 주가 머리글 밑에 닿으면 그 주도 멈춘다(Week). 다시 올리면 거꾸로 풀려 한 달 달력으로 펼쳐진다.
 * 고른 날이 없으면(그 달 전체) 접지 않고 달력이 그대로 올라간다.
 *
 * 자리는 내리는 내용(content) 안의 위치라 스크롤과 상관없다: 칸이 놓일 때 한 번 재 두고,
 * 접을지는 스크롤 값과 견주기만 한다 (매 프레임 다시 재지 않는다)
 */
@Stable
private class WeekPin(private val gap: Int, private val top: Int, private val below: Int) {
    /** 내리는 내용 전체의 좌표 (내릴 때 같이 움직인다): 여기에 견주면 자리가 스크롤과 상관없다 */
    var content: LayoutCoordinates? = null

    /** 요일 머리글의 위 끝 (내용 안의 y, 아직 모르면 -1)과 높이 (첫 주와의 틈 앞까지) */
    private var headerTop by mutableIntStateOf(-1)
    private var headerHeight by mutableIntStateOf(0)

    /** 한 주 줄의 높이 */
    private var rowHeight by mutableIntStateOf(0)

    /** 한 일 구역의 위 끝 */
    var sectionTop by mutableIntStateOf(0)
        private set

    /** 한 일 구역에 실제로 든 내용의 높이 (달력을 접을 수 있게 늘린 빈 자리는 뺀다) */
    var sectionHeight by mutableIntStateOf(0)

    /** 한 일 구역에 든 내용의 아래 끝: 그 밑은 여백과 빈 자리뿐 */
    val sectionEnd: Int get() = sectionTop + sectionHeight

    /** 다 접혔을 때 상단바 밑에 붙어 있는 높이 (머리글 + 고른 주 + 경계선) */
    val foldedHeight: Int get() = top + headerHeight + gap + rowHeight + below

    fun placeHeader(c: LayoutCoordinates) {
        headerTop = yOf(c) ?: return
        headerHeight = c.size.height
    }

    fun placeFirstWeek(c: LayoutCoordinates) {
        rowHeight = c.size.height
    }

    fun placeSection(c: LayoutCoordinates) {
        sectionTop = yOf(c) ?: return
    }

    /** 접히기 시작하는(머리글이 붙는) 스크롤부터 다 접히는(week 째 주가 붙는) 스크롤까지. 아직 자리를 모르면 null */
    fun foldRange(week: Int): IntRange? {
        if (headerTop < 0) return null
        val start = headerTop - top
        return start..(start + week * (rowHeight + gap))
    }

    /** week: 고른 날이 있는 주 (0부터, 고른 날이 없으면 null) */
    fun stage(scroll: Int, week: Int?): PinStage {
        val fold = week?.let { foldRange(it) } ?: return PinStage.None
        return when {
            scroll >= fold.last -> PinStage.Week
            scroll >= fold.first -> PinStage.Header
            else -> PinStage.None
        }
    }

    private fun yOf(c: LayoutCoordinates): Int? {
        val root = content?.takeIf { it.isAttached && c.isAttached } ?: return null
        return root.localPositionOf(c, Offset.Zero).y.roundToInt()
    }
}

/** 그 날이 그 달 달력의 몇째 줄에 있는지 (0부터) */
private fun weekOf(month: YearMonth, date: LocalDate): Int = (monthOffset(month) + date.dayOfMonth - 1) / 7

/** 그 달 1일 앞의 빈칸 수 (그 지역의 한 주 첫날부터) */
private fun monthOffset(month: YearMonth): Int {
    val firstDay = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    return (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
}

/**
 * 상단바 밑에 붙은 접힌 달력: 요일 머리글, 다 접히면 고른 날의 주 한 줄.
 * 달력의 그 줄과 같은 크기·같은 자리라 붙는 순간 바뀌는 게 보이지 않는다. 칸을 누르면 그날을 고르고,
 * 위아래로 밀면 아래 내용이 내려간다. 밑으로 내용이 지나가므로 아래에 경계선.
 * 화면 읽기에서는 뺀다: 같은 칸이 달력에 그대로 있다
 */
@Composable
private fun PinnedWeek(
    data: ContributionData,
    month: YearMonth,
    week: Int,
    levels: IntArray,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    look: CellLook,
    showWeek: Boolean,
    scroll: ScrollState,
) {
    val c = AppTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(c.background)
            .scrollable(scroll, Orientation.Vertical, reverseDirection = true)
            .clearAndSetSemantics {},
    ) {
        Column(Modifier.padding(start = PagePadding, end = PagePadding, top = PIN_TOP)) {
            WeekdayHeader(look)
            if (showWeek) {
                Spacer(Modifier.height(GRID_GAP))
                WeekRow(data, month, week, levels, today, selected, onSelect, look)
                Spacer(Modifier.height(SELECT_GAP + SELECT_STROKE + PIN_BOTTOM))
            }
        }
        AppDivider()
    }
}

/**
 * 고른 날(고르지 않았으면 그 달 전체)에 한 일. 줄을 누르면 GitHub 에서 그 커밋 목록·PR·이슈·저장소를 연다.
 * - 고른 날: 무엇을 했는지. GitHub 프로필의 'Contribution activity' 처럼 커밋한 저장소와 커밋 수,
 *   연 PR·이슈(상태는 GitHub 와 같은 모양·색의 아이콘), 리뷰한 PR, 새로 만든 저장소
 * - 그 달 전체: 어디에 힘을 썼는지. 저장소마다 한 줄 (커밋·PR·이슈 수와 비율 막대). PR·이슈 하나하나는 날짜를 골라서 본다
 * 비공개 저장소는 자물쇠 아이콘으로 구별한다. 앱에 연결하지 않은 저장소처럼 볼 수 없는 기여는 수만 적는다
 * (목록을 받을 때의 잔디 달력 수에서 목록에 있는 것을 뺀 나머지).
 * 그 뒤로 달력이 바뀌었으면 받아 둔 목록 아래에 불러오는 중(받지 못했으면 그 까닭)이라고 적는다: 아직 받지 못한 기여가 있다
 *
 * 제목은 고른 날 한 줄 "12월 2일 (수) · 27회 기여했어요" (오늘이면 날짜 뒤에 '오늘').
 * 그 달 전체로 돌아가려면 GitHub 처럼 고른 날을 한 번 더 누른다.
 * 고르지 않았으면 "12월 전체"와 날짜를 누르라는 안내.
 * 칸 안 글자는 크기에 한도가 있어 여기서 설정 크기 그대로 읽게 하므로, 넘치면 자르지 않고 줄을 바꾼다
 */
@Composable
private fun ActivitySection(
    data: ContributionData,
    month: YearMonth,
    today: LocalDate,
    /** 이 달에서 고른 날 */
    selected: LocalDate?,
    state: ActivityState?,
    nf: NumberFormat,
    barColor: Color,
    onRetry: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    val c = AppTheme.colors
    val monthFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMM")) }
    val dayFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMdEEE")) }
    val range = remember(data, month, selected, today) { data.activityRange(month, selected, today) }
    val from = range.start
    val to = range.endInclusive
    val count = remember(data, from, to) {
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.sumOf { data.byDate[it]?.count ?: 0 }
    }
    val known = state?.activity
    val summary = remember(known, from, to) { known?.summary(from, to) }
    // 이 기간에 아직 받지 못한 기여가 있는지: 받아 둔 것이 없거나, 받은 뒤로 달력의 수가 바뀌었다
    val missing = remember(known, from, to, count) { count > 0 && known?.calendarCount(from, to) != count }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (selected != null) {
            val dateText = selected.format(dayFormat) + if (selected == today) ", " + stringResource(R.string.today) else ""
            val countText = if (count == 0) stringResource(R.string.no_contributions)
            else pluralResource(R.plurals.day_contributions, count, nf.format(count))
            SectionTitle("$dateText · $countText")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionTitle(stringResource(R.string.activity_month_title, month.format(monthFormat)))
                Text(
                    stringResource(if (count == 0) R.string.no_contributions else R.string.activity_pick_day_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.mutedForeground,
                )
            }
        }
        // 받아 둔 것이 있으면 새로 받는 동안에도, 받지 못했어도 그것을 보여준다
        when {
            summary == null || summary.isEmpty -> Unit
            selected != null -> DayActivity(summary, data.username, nf, barColor, onOpenUrl)
            else -> MonthActivityList(summary, data.username, nf, barColor, onOpenUrl)
        }
        val error = state?.error?.takeIf { !state.loading }
        when {
            !missing -> Unit
            error != null -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Alert(stringResource(R.string.activity_failed), error)
                AppButton(stringResource(R.string.try_again), onRetry, variant = ButtonVariant.Outline)
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Spinner()
                Text(stringResource(R.string.activity_loading), style = MaterialTheme.typography.bodyMedium, color = c.mutedForeground)
            }
        }
    }
}

/**
 * 고른 날 한 일: 커밋 → PR → 이슈 → 리뷰 → 새 저장소 → 비공개 저장소 순.
 * 줄마다 앞에 무엇인지 아이콘(저장소, PR·이슈 상태)을 두어 제목이 모두 같은 열에 선다
 */
@Composable
private fun DayActivity(s: ActivitySummary, login: String, nf: NumberFormat, barColor: Color, onOpenUrl: (String) -> Unit) {
    val c = AppTheme.colors
    val openLabel = stringResource(R.string.open_on_github)
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (s.commits.isNotEmpty()) {
            val total = s.commits.sumOf { it.count }
            val most = s.commits.maxOf { it.count }
            // 저장소가 하나뿐이면 그 수는 묶음 제목("커밋 2회")과 같고 막대는 늘 가득이니 줄에는 둘 다 두지 않는다
            val perRepo = s.commits.size > 1
            ListGroup(pluralResource(R.plurals.activity_commits, total, nf.format(total))) {
                s.commits.forEachIndexed { i, rc ->
                    if (i > 0) AppDivider()
                    ListRow(
                        rc.repo.displayName(login),
                        value = if (perRepo) pluralResource(R.plurals.activity_commit_count, rc.count, nf.format(rc.count)) else null,
                        leading = { RepoIcon(rc.repo) },
                        below = if (perRepo) { { ShareBar(rc.count.toFloat() / most, barColor) } } else null,
                        alignTop = true,
                        onClick = { onOpenUrl(rc.url) },
                        onClickLabel = openLabel,
                    )
                }
            }
        }
        ActivityItems(R.plurals.activity_pull_requests, s.pullRequests, isIssue = false, login, nf, openLabel, onOpenUrl)
        ActivityItems(R.plurals.activity_issues, s.issues, isIssue = true, login, nf, openLabel, onOpenUrl)
        ActivityItems(R.plurals.activity_reviews, s.reviews, isIssue = false, login, nf, openLabel, onOpenUrl)
        if (s.repositories.isNotEmpty()) {
            ListGroup(pluralResource(R.plurals.activity_repositories, s.repositories.size, nf.format(s.repositories.size))) {
                s.repositories.forEachIndexed { i, item ->
                    if (i > 0) AppDivider()
                    ListRow(
                        item.repo.displayName(login),
                        leading = { RepoIcon(item.repo) },
                        alignTop = true,
                        onClick = { onOpenUrl(item.url) },
                        onClickLabel = openLabel,
                    )
                }
            }
        }
        OtherContributions(s, nf, onOpenUrl)
    }
}

/**
 * 그 달 전체: 저장소마다 한 줄, 기여가 많은 곳부터. 설명은 "커밋 86회 · PR 9건 · 이슈 6건", 오른쪽은 그 저장소의 기여 수,
 * 아래 막대는 가장 많은 저장소에 견준 비율. 누르면 GitHub 에서 그 저장소를 연다
 */
@Composable
private fun MonthActivityList(s: ActivitySummary, login: String, nf: NumberFormat, barColor: Color, onOpenUrl: (String) -> Unit) {
    val c = AppTheme.colors
    val openLabel = stringResource(R.string.open_on_github)
    val repos = remember(s) { s.byRepo() }
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        if (repos.isNotEmpty()) {
            val most = repos.first().total
            ListGroup(pluralResource(R.plurals.activity_month_repositories, repos.size, nf.format(repos.size))) {
                repos.forEachIndexed { i, r ->
                    if (i > 0) AppDivider()
                    val parts = listOfNotNull(
                        if (r.commits > 0) pluralResource(R.plurals.activity_commits, r.commits, nf.format(r.commits)) else null,
                        if (r.pullRequests > 0) pluralResource(R.plurals.activity_part_pull_requests, r.pullRequests, nf.format(r.pullRequests)) else null,
                        if (r.issues > 0) pluralResource(R.plurals.activity_issues, r.issues, nf.format(r.issues)) else null,
                        if (r.reviews > 0) pluralResource(R.plurals.activity_part_reviews, r.reviews, nf.format(r.reviews)) else null,
                        if (r.created) stringResource(R.string.activity_part_created) else null,
                    )
                    ListRow(
                        r.repo.displayName(login),
                        description = parts.joinToString(" · "),
                        value = pluralResource(R.plurals.value_contributions, r.total, nf.format(r.total)),
                        leading = { RepoIcon(r.repo) },
                        below = if (repos.size > 1) { { ShareBar(r.total.toFloat() / most, barColor) } } else null,
                        alignTop = true,
                        onClick = { onOpenUrl(r.repo.url) },
                        onClickLabel = openLabel,
                    )
                }
            }
        }
        OtherContributions(s, nf, onOpenUrl)
    }
}

/** PR·이슈·리뷰한 PR 묶음: 줄마다 상태 아이콘, 제목, "저장소 #번호" (비공개 저장소면 뒤에 '비공개') */
@Composable
private fun ActivityItems(
    @PluralsRes title: Int,
    items: List<ActivityItem>,
    isIssue: Boolean,
    login: String,
    nf: NumberFormat,
    openLabel: String,
    onOpenUrl: (String) -> Unit,
) {
    if (items.isEmpty()) return
    ListGroup(pluralResource(title, items.size, nf.format(items.size))) {
        items.forEachIndexed { i, item ->
            if (i > 0) AppDivider()
            val number = stringResource(R.string.activity_item_number, item.repo.displayName(login), item.number)
            ListRow(
                item.title,
                description = if (item.repo.isPrivate) "$number · ${stringResource(R.string.repo_private)}" else number,
                leading = { StateIcon(item.state, isIssue) },
                alignTop = true,
                onClick = { onOpenUrl(item.url) },
                onClickLabel = openLabel,
            )
        }
    }
}

/**
 * 목록에 없는 기여 수: 대개 볼 수 없는 비공개 저장소. 자물쇠는 다른 줄의 아이콘 자리에 두어 열 수 없는 줄임이 보이게.
 * 이 앱에 연결한 비공개 저장소가 하나도 없으면 연결하는 곳을 연다
 */
@Composable
private fun OtherContributions(s: ActivitySummary, nf: NumberFormat, onOpenUrl: (String) -> Unit) {
    if (s.other == 0) return
    val c = AppTheme.colors
    val value = pluralResource(R.plurals.value_contributions, s.other, nf.format(s.other))
    ListGroup(null) {
        if (s.otherIsPrivate) {
            ListRow(
                stringResource(R.string.activity_private),
                description = stringResource(if (s.notConnected) R.string.activity_private_connect else R.string.activity_private_hint),
                value = value,
                leading = { RowIcon(AppIcons.Lock, c.mutedForeground) },
                alignTop = true,
                onClick = if (s.notConnected) { { onOpenUrl(GITHUB_INSTALLATIONS_URL) } } else null,
                onClickLabel = stringResource(R.string.open_on_github),
            )
        } else {
            // 무엇인지 알 수 없어 아이콘 없이, 제목만 다른 줄과 같은 열에
            ListRow(stringResource(R.string.activity_other), value = value, leading = { Spacer(Modifier.size(ROW_ICON)) }, alignTop = true)
        }
    }
}

/** 한 일 줄 앞 아이콘의 크기 */
private val ROW_ICON = 18.dp

/** 한 일 줄 앞의 아이콘: 제목 첫 줄의 가운데에 (제목이 여러 줄이어도 첫 줄 옆에) */
@Composable
private fun RowIcon(icon: ImageVector, tint: Color, description: String? = null) {
    val line = with(LocalDensity.current) { MaterialTheme.typography.bodyLarge.lineHeight.toDp() }
    Icon(icon, description, tint = tint, modifier = Modifier.padding(top = ((line - ROW_ICON) / 2).coerceAtLeast(0.dp)).size(ROW_ICON))
}

/** 저장소 줄의 아이콘: 비공개면 자물쇠 (GitHub 처럼) */
@Composable
private fun RepoIcon(repo: Repo) = RowIcon(
    if (repo.isPrivate) AppIcons.Lock else AppIcons.Repo,
    AppTheme.colors.mutedForeground,
    if (repo.isPrivate) stringResource(R.string.repo_private) else null,
)

/**
 * PR·이슈의 상태를 GitHub 와 같은 모양·색으로: 열림은 초록, 병합한 PR·해결한 이슈는 보라,
 * 병합하지 않고 닫은 PR 은 빨강, 초안·계획 없음으로 닫은 이슈는 회색
 */
@Composable
private fun StateIcon(state: ItemState, isIssue: Boolean) {
    val c = AppTheme.colors
    val (icon, tint, label) = if (isIssue) when (state) {
        ItemState.CLOSED -> Triple(AppIcons.IssueClosed, c.done, R.string.activity_state_closed)
        ItemState.NOT_PLANNED -> Triple(AppIcons.IssueNotPlanned, c.mutedForeground, R.string.activity_state_not_planned)
        ItemState.NONE -> Triple(AppIcons.IssueOpened, c.mutedForeground, null)
        else -> Triple(AppIcons.IssueOpened, c.success, R.string.activity_state_open)
    } else when (state) {
        ItemState.OPEN -> Triple(AppIcons.PullRequest, c.success, R.string.activity_state_open)
        ItemState.DRAFT -> Triple(AppIcons.PullRequestDraft, c.mutedForeground, R.string.activity_state_draft)
        ItemState.MERGED -> Triple(AppIcons.Merge, c.done, R.string.activity_state_merged)
        ItemState.CLOSED, ItemState.NOT_PLANNED -> Triple(AppIcons.PullRequestClosed, c.destructive, R.string.activity_state_closed)
        ItemState.NONE -> Triple(AppIcons.PullRequest, c.mutedForeground, null)
    }
    RowIcon(icon, tint, label?.let { stringResource(it) })
}

/** 비율 막대의 두께 */
private val BAR_HEIGHT = 4.dp

/**
 * 비율 막대: 목록에서 가장 많은 줄을 가득으로 (GitHub 의 커밋 막대처럼). 아무리 작아도 점으로는 보이게.
 * 수는 같은 줄의 값으로 읽으므로 화면 읽기에는 알리지 않는다
 */
@Composable
private fun ShareBar(fraction: Float, color: Color) {
    Box(
        Modifier
            .padding(top = 6.dp)
            .widthIn(min = BAR_HEIGHT)
            .fillMaxWidth(fraction.coerceIn(0f, 1f))
            .height(BAR_HEIGHT)
            .background(color, Radius.pill),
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
    /** 접히는 달력이 쓸 머리글·주 줄의 자리를 여기에 재 둔다 */
    pin: WeekPin,
) {
    val weeks = (monthOffset(month) + month.lengthOfMonth() + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(GRID_GAP)) {
        WeekdayHeader(look, Modifier.onPlaced { pin.placeHeader(it) })
        for (week in 0 until weeks) {
            WeekRow(
                data, month, week, levels, today, selected, onSelect, look,
                if (week == 0) Modifier.onPlaced { pin.placeFirstWeek(it) } else Modifier,
            )
        }
    }
}

/** 요일 머리글. 칸마다 요일까지 읽어 주므로 화면 읽기에서 뺀다 */
@Composable
private fun WeekdayHeader(look: CellLook, modifier: Modifier = Modifier) {
    val locale = Locale.getDefault()
    val firstDay = remember { WeekFields.of(locale).firstDayOfWeek }
    Row(modifier.padding(bottom = 4.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(GRID_GAP)) {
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
}

/** 한 달 달력의 한 줄 (week: 0부터). 그 달이 아닌 칸은 비운다 */
@Composable
private fun WeekRow(
    data: ContributionData,
    month: YearMonth,
    week: Int,
    levels: IntArray,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    look: CellLook,
    modifier: Modifier = Modifier,
) {
    val offset = monthOffset(month)
    // 이 달에서 오늘이 아닌 날을 고르고 있으면 오늘 테두리를 흐리게: 눈에 띄는 테두리는 고른 날 하나만
    val dimToday = selected != null && selected != today && YearMonth.from(selected) == month
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(GRID_GAP)) {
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
