package com.ghwidget.app.ui.charts

import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.foundation.layout.padding
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.R
import com.ghwidget.app.ui.MonthLink
import com.ghwidget.app.ui.components.AppIcons
import com.ghwidget.app.ui.pluralResource
import com.ghwidget.app.ui.sharedMonth
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.Radius
import com.ghwidget.app.ui.theme.TABULAR
import com.ghwidget.app.ui.theme.limitFontScale
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.delay

/** 잔디 칸 모서리: 칸 크기의 20% (GitHub 잔디와 같은 비율) */
internal const val CELL_RADIUS = 0.2f

/** 칸 색 위의 글자: 흰색과 짙은 색 중 대비가 큰 쪽 */
internal fun readableOn(fill: Color): Color {
    val dark = Color(0xFF1F2328)
    fun contrast(a: Color, b: Color): Float {
        val la = a.luminance() + 0.05f
        val lb = b.luminance() + 0.05f
        return maxOf(la, lb) / minOf(la, lb)
    }
    return if (contrast(fill, Color.White) >= contrast(fill, dark)) Color.White else dark
}

/**
 * 최근 7일을 큰 잔디 칸으로: 칸 안에 그날 기여 수, 아래에 요일 (마지막 칸은 '오늘').
 * 오늘 아직 기여가 없으면 오늘 칸은 점선 테두리만 있는 빈 칸 → 채워야 할 자리로 보인다.
 * 칸을 누르면 그날이 든 달을 크게 열고 그날을 골라 둔다 (onOpenDay).
 */
@Composable
fun WeekStrip(
    data: ContributionData,
    levels: IntArray,
    today: LocalDate,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }
    val shape = RoundedCornerShape(percent = (CELL_RADIUS * 100).toInt())
    // 칸과 그 아래 요일은 화면 폭의 1/7 이라 글자를 한도까지만 키운다 (넘치면 숫자 위가 잘렸다)
    val density = LocalDensity.current
    val countStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR).limitFontScale(density)
    val labelStyle = MaterialTheme.typography.labelSmall.limitFontScale(density)
    // 칸 사이 6dp (누르는 자리를 칸 둘레로 3dp씩 넓힌 만큼 뺀다)
    Row(modifier.fillMaxWidth().bleed(WEEK_PAD), horizontalArrangement = Arrangement.spacedBy(6.dp - WEEK_PAD * 2)) {
        for (back in 6 downTo 0) {
            val date = today.minusDays(back.toLong())
            val day = data.byDate[date]
            val count = day?.count ?: 0
            val isToday = back == 0
            val label = if (isToday) stringResource(R.string.today) else date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())
            val spoken = if (count == 0) stringResource(R.string.no_contributions) else pluralResource(R.plurals.value_contributions, count, nf.format(count))
            Column(
                Modifier
                    .weight(1f)
                    .clip(Radius.control)
                    .clickable(onClickLabel = stringResource(R.string.open_month), role = Role.Button) { onOpenDay(date) }
                    .semantics(mergeDescendants = true) { contentDescription = "$label, $spoken" }
                    .padding(WEEK_PAD),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val fill = Color(levels[if (count == 0) 0 else (day?.level ?: 1).coerceIn(1, 4)])
                val emptyToday = isToday && count == 0
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .then(if (emptyToday) Modifier.dashedOutline(c.mutedForeground) else Modifier.clip(shape).background(fill)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (count > 0) {
                        Text(
                            nf.format(count),
                            style = countStyle,
                            color = readableOn(fill),
                        )
                    }
                }
                Text(
                    label,
                    style = labelStyle.copy(fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (isToday) c.foreground else c.mutedForeground,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 점선 테두리 (모서리는 잔디 칸과 같게). 옆 칸과 같은 크기로 보이도록 선을 가장자리에 걸쳐 그린다 */
private fun Modifier.dashedOutline(color: Color): Modifier = drawBehind {
    val stroke = 1.5.dp.toPx()
    drawRoundRect(
        color = color,
        size = size,
        cornerRadius = CornerRadius(size.minDimension * CELL_RADIUS),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * 아직 오지 않은 날의 칸: 테두리만. 선을 칸 가장자리에 걸쳐 그린다.
 * 선을 칸 안쪽에 그리면 바깥 끝은 칠한 칸과 같아도 선의 가운데가 안으로 들어가 칸이 작아 보인다
 */
internal fun DrawScope.drawCellOutline(color: Color, topLeft: Offset, size: Size, radius: CornerRadius) {
    drawRoundRect(color, topLeft, size, radius, style = Stroke(1.dp.toPx()))
}

/** 칸 하나 크기의 상자에 drawCellOutline */
internal fun Modifier.cellOutline(color: Color): Modifier = drawBehind {
    drawCellOutline(color, Offset.Zero, size, CornerRadius(size.minDimension * CELL_RADIUS))
}

/** 돌아온 달 블록을 밝혀 두는 시간과 사라지는 시간 */
private const val HIGHLIGHT_HOLD_MS = 450L
private const val HIGHLIGHT_FADE_MS = 700

/** 달 블록의 누르는 자리: 달력 둘레로 이만큼 넓혀 물결이 글자·칸에 딱 붙지 않게 */
private val BLOCK_PAD = 6.dp

/** 최근 7일 칸의 누르는 자리: 칸과 요일 둘레로 이만큼 */
private val WEEK_PAD = 3.dp

/** 안쪽 여백을 둔 만큼 바깥으로 넓혀, 둘레의 자리와 화면 여백은 그대로 둔다 */
private fun Modifier.bleed(by: Dp): Modifier = layout { measurable, constraints ->
    val px = by.roundToPx()
    val placeable = measurable.measure(constraints.offset(px * 2, px * 2))
    layout(placeable.width - px * 2, placeable.height - px * 2) { placeable.place(-px, -px) }
}

/** 1년 달력의 달 블록 사이 (가로) */
private val BLOCK_SPACING = 16.dp

/** 달 이름 바로 뒤의 › 크기 */
private val BLOCK_CHEVRON = 12.dp

/**
 * 1년 달력을 몇 줄로, 달 머리를 어떻게 놓을지.
 * - columns: 한 줄에 몇 달. 보통 셋, 글자가 커서 셋으로는 달 이름과 합계가 한 줄에 들어가지 않으면 둘
 * - inlineTotal: 합계를 달 이름과 같은 줄 오른쪽에. 둘로도 모자라면 이름 아래 줄에
 *   (자리가 모자랄 때 달 이름이 "2025…"처럼 잘리지 않게: 어느 달인지가 합계보다 먼저)
 */
private data class YearLayout(val columns: Int, val inlineTotal: Boolean)

/**
 * 최근 1년을 벽걸이 달력처럼: 한 달씩 작은 달력(7열)으로 세 달씩 (글자가 크면 두 달씩, YearLayout).
 * 기록이 시작되는 1년 전 그달(일부만 있음)부터 이번 달까지라 대개 13달이고, 달마다 합계를 더하면
 * 제목의 최근 1년 합계와 같다. 이번 달이 마지막 줄 끝에 오도록 뒤에서부터 묶어,
 * 남는 1년 전 달은 맨 윗줄에 혼자 둔다. 기록 범위 앞의 날은 그리지 않는다.
 * 달 이름 옆에 그달 합계를 적고, 가장 많은 달은 진하게. 오늘 이후의 날은 테두리만 그려
 * 이번 달이 어디까지 왔는지 보인다. 달을 누르면 onOpenMonth 로 그 달을 크게 연다
 * (작은 칸 하나를 겨눠 누르지 않아도 되고, 아직 오지 않은 날을 눌러도 반응이 있다).
 */
@Composable
fun YearCalendar(
    data: ContributionData,
    levels: IntArray,
    today: LocalDate,
    link: MonthLink,
) {
    val thisMonth = YearMonth.from(today)
    val months = remember(data, thisMonth) { data.calendarMonths(today) }
    val firstDate = data.firstDate
    val totals = remember(data, thisMonth) {
        months.associateWith { ym -> data.days.filter { YearMonth.from(it.date) == ym }.sumOf { it.count } }
    }
    val best = totals.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    val firstDay = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val monthFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMM")) }
    // 첫 달과 1월에는 연도를 붙여 어디서 해가 바뀌는지 보이게 (작년 12월과 올해 12월을 헷갈리지 않게)
    val yearMonthFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMM")) }
    val labels = remember(months) {
        months.associateWith { ym -> ym.format(if (ym == months.first() || ym.monthValue == 1) yearMonthFormat else monthFormat) }
    }
    val nf = remember { NumberFormat.getIntegerInstance() }
    val labelStyle = MaterialTheme.typography.labelMedium
    val totalStyle = blockTotalStyle(isBest = true)
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 가장 긴 달 이름과 가장 긴 합계가 한 줄에 들어가는지 재서 정한다 (글자 크기 설정·언어·숫자 자릿수에 따라)
        val layout = remember(labels, totals, maxWidth, density, labelStyle, totalStyle) {
            with(density) {
                val labelW = labels.values.maxOfOrNull { measurer.measure(it, labelStyle).size.width } ?: 0
                val totalW = totals.values.maxOfOrNull { measurer.measure(nf.format(it), totalStyle).size.width } ?: 0
                val header = labelW + (BLOCK_CHEVRON + 4.dp).roundToPx() + totalW
                fun blockWidth(columns: Int) = ((maxWidth - BLOCK_SPACING * (columns - 1)) / columns).roundToPx()
                when {
                    header <= blockWidth(3) -> YearLayout(columns = 3, inlineTotal = true)
                    else -> YearLayout(columns = 2, inlineTotal = header <= blockWidth(2))
                }
            }
        }
        val columns = layout.columns
        // 이번 달이 마지막 줄 끝에 오도록 뒤에서부터 묶고, 남는 달은 맨 윗줄에
        val rows = remember(months, columns) {
            val lead = months.size % columns
            (if (lead > 0) listOf(months.take(lead)) else emptyList()) + months.drop(lead).chunked(columns)
        }
        // 블록 사이는 가로 16dp, 세로 20dp (누르는 자리의 여백을 빼고)
        Column(Modifier.bleed(BLOCK_PAD), verticalArrangement = Arrangement.spacedBy(20.dp - BLOCK_PAD * 2)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(BLOCK_SPACING - BLOCK_PAD * 2)) {
                    row.forEach { ym ->
                        MonthBlock(
                            Modifier.weight(1f).sharedMonth(enabled = link.linksBlock(ym)),
                            ym,
                            labels.getValue(ym),
                            totals[ym] ?: 0, ym == best,
                            layout.inlineTotal,
                            data, levels, today, firstDay, firstDate,
                            highlight = ym == link.highlight,
                            onHighlightShown = link.onHighlightShown,
                        ) { link.onOpen(ym) }
                    }
                    // 혼자 있는 1년 전 달도 다른 줄의 달과 같은 폭으로
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 달 블록의 합계 글자. 가장 많은 달은 진하게 */
@Composable
private fun blockTotalStyle(isBest: Boolean) = MaterialTheme.typography.labelSmall.copy(
    fontFeatureSettings = TABULAR,
    fontWeight = if (isBest) FontWeight.SemiBold else FontWeight.Medium,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthBlock(
    modifier: Modifier,
    month: YearMonth,
    label: String,
    total: Int,
    isBest: Boolean,
    /** 합계를 달 이름과 같은 줄에 (아니면 이름 아래 줄에. YearLayout) */
    inlineTotal: Boolean,
    data: ContributionData,
    levels: IntArray,
    today: LocalDate,
    firstDay: java.time.DayOfWeek,
    /** 기록이 시작되는 날. 그 앞의 날은 그리지 않는다 */
    firstDate: LocalDate?,
    /** 한 달 화면에서 막 돌아온 달: 보이는 자리로 가져와 잠깐 밝힌다 */
    highlight: Boolean,
    onHighlightShown: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }
    val totalText = nf.format(total)
    val spoken = pluralResource(R.plurals.value_contributions, total, totalText)
    val bringIntoView = remember { BringIntoViewRequester() }
    val glow = remember { Animatable(0f) }
    if (highlight) {
        LaunchedEffect(Unit) {
            // 다른 달로 넘겨 보고 돌아왔으면 그 달이 화면 밖일 수 있다
            bringIntoView.bringIntoView()
            glow.snapTo(1f)
            delay(HIGHLIGHT_HOLD_MS)
            glow.animateTo(0f, tween(HIGHLIGHT_FADE_MS))
            onHighlightShown()
        }
    }
    Column(
        modifier
            .bringIntoViewRequester(bringIntoView)
            .clip(Radius.control)
            .drawBehind { if (glow.value > 0f) drawRect(c.border.copy(alpha = glow.value * 0.6f)) }
            .clickable(onClickLabel = stringResource(R.string.open_month), role = Role.Button, onClick = onOpen)
            .semantics { contentDescription = "$label, $spoken" }
            .padding(BLOCK_PAD),
    ) {
        // › : 누르면 열린다는 표시 (설명 문장 없이)
        val chevron = @Composable {
            Icon(AppIcons.ChevronRight, null, tint = c.mutedForeground, modifier = Modifier.size(BLOCK_CHEVRON))
        }
        val totalLabel = @Composable {
            Text(totalText, style = blockTotalStyle(isBest), color = if (isBest) c.foreground else c.mutedForeground, maxLines = 1)
        }
        val name = @Composable { modifier: Modifier ->
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = c.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = modifier,
            )
        }
        if (inlineTotal) {
            // 달 이름 바로 뒤에 ›, 오른쪽 끝에 합계
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    name(Modifier.weight(1f, fill = false))
                    chevron()
                }
                Spacer(Modifier.width(4.dp))
                totalLabel()
            }
        } else {
            // 자리가 모자라면 이름은 한 줄을 다 쓰고, 합계와 › 는 그 아래 줄에
            name(Modifier)
            Row(verticalAlignment = Alignment.CenterVertically) {
                totalLabel()
                chevron()
            }
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 2.dp
            val cell = (maxWidth - gap * 6) / 7
            // 1일이 몇 번째 칸에서 시작하는지 (그 지역의 한 주 첫날 기준)
            val offset = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
            // 모든 달을 6주 높이로 맞춰 줄마다 달력 위치가 가지런하게
            Canvas(Modifier.fillMaxWidth().height(cell * 6 + gap * 5)) {
                val cellPx = cell.toPx()
                val step = (cell + gap).toPx()
                val size = Size(cellPx, cellPx)
                val radius = CornerRadius(cellPx * CELL_RADIUS)
                for (d in 1..month.lengthOfMonth()) {
                    val date = month.atDay(d)
                    val i = offset + d - 1
                    val topLeft = Offset((i % 7) * step, (i / 7) * step)
                    if (firstDate != null && date.isBefore(firstDate)) continue
                    if (date.isAfter(today)) drawCellOutline(c.border, topLeft, size, radius)
                    else drawRoundRect(Color(levels[data.byDate[date]?.level ?: 0]), topLeft, size, radius)
                }
            }
        }
    }
}

/** "적음 ■■■■■ 많음" 범례 */
@Composable
fun HeatmapLegend(levels: IntArray) {
    val c = AppTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(stringResource(R.string.legend_less), style = MaterialTheme.typography.labelSmall, color = c.mutedForeground)
        Spacer(Modifier.width(2.dp))
        levels.forEach { Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Color(it))) }
        Spacer(Modifier.width(2.dp))
        Text(stringResource(R.string.legend_more), style = MaterialTheme.typography.labelSmall, color = c.mutedForeground)
    }
}
