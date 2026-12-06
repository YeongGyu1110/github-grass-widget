package com.ghwidget.app.ui.charts

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.R
import com.ghwidget.app.ui.pluralResource
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.TABULAR
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as JTextStyle
import java.time.LocalDate
import java.time.temporal.WeekFields
import java.time.YearMonth
import java.util.Locale

/** 잔디 칸 모서리: 칸 크기의 20% (GitHub 잔디와 같은 비율) */
private const val CELL_RADIUS = 0.2f

/** 칸 색 위의 글자: 흰색과 짙은 색 중 대비가 큰 쪽 */
private fun readableOn(fill: Color): Color {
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
 */
@Composable
fun WeekStrip(data: ContributionData, levels: IntArray, today: LocalDate) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }
    val shape = RoundedCornerShape(percent = (CELL_RADIUS * 100).toInt())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (back in 6 downTo 0) {
            val date = today.minusDays(back.toLong())
            val day = data.byDate[date]
            val count = day?.count ?: 0
            val isToday = back == 0
            val label = if (isToday) stringResource(R.string.today) else date.dayOfWeek.getDisplayName(JTextStyle.SHORT, Locale.getDefault())
            val spoken = if (count == 0) stringResource(R.string.no_contributions) else pluralResource(R.plurals.value_contributions, count, nf.format(count))
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "$label, $spoken" },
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
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR),
                            color = readableOn(fill),
                        )
                    }
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium),
                    color = if (isToday) c.foreground else c.mutedForeground,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 점선 테두리 (모서리는 잔디 칸과 같게) */
private fun Modifier.dashedOutline(color: Color): Modifier = drawBehind {
    val stroke = 1.5.dp.toPx()
    val inset = stroke / 2
    drawRoundRect(
        color = color,
        topLeft = Offset(inset, inset),
        size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(size.minDimension * CELL_RADIUS),
        style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
    )
}

/**
 * 최근 12개월을 벽걸이 달력처럼: 한 달씩 작은 달력(7열)으로 세 달씩 네 줄.
 * 달 이름 옆에 그달 합계를 적고, 가장 많은 달은 진하게. 오늘 이후의 날은 테두리만 그려
 * 이번 달이 어디까지 왔는지 보인다. 칸을 누르면 onSelect 로 그날을 알려준다.
 */
@Composable
fun YearCalendar(
    data: ContributionData,
    levels: IntArray,
    today: LocalDate,
    selected: LocalDate?,
    onSelect: (LocalDate) -> Unit,
) {
    val thisMonth = YearMonth.from(today)
    val months = remember(thisMonth) { (11 downTo 0).map { thisMonth.minusMonths(it.toLong()) } }
    val totals = remember(data, thisMonth) {
        months.associateWith { ym -> data.days.filter { YearMonth.from(it.date) == ym }.sumOf { it.count } }
    }
    val best = totals.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    val firstDay = remember { WeekFields.of(Locale.getDefault()).firstDayOfWeek }
    val monthFormat = remember { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMM")) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        months.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { ym ->
                    MonthBlock(
                        Modifier.weight(1f), ym, ym.format(monthFormat), totals[ym] ?: 0, ym == best,
                        data, levels, today, selected, firstDay, onSelect,
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthBlock(
    modifier: Modifier,
    month: YearMonth,
    label: String,
    total: Int,
    isBest: Boolean,
    data: ContributionData,
    levels: IntArray,
    today: LocalDate,
    selected: LocalDate?,
    firstDay: java.time.DayOfWeek,
    onSelect: (LocalDate) -> Unit,
) {
    val c = AppTheme.colors
    val nf = remember { NumberFormat.getIntegerInstance() }
    val totalText = nf.format(total)
    val spoken = pluralResource(R.plurals.value_contributions, total, totalText)
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "$label, $spoken" }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = c.foreground, maxLines = 1, modifier = Modifier.weight(1f))
            Text(
                totalText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = TABULAR,
                    fontWeight = if (isBest) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isBest) c.foreground else c.mutedForeground,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 2.dp
            val cell = (maxWidth - gap * 6) / 7
            // 1일이 몇 번째 칸에서 시작하는지 (그 지역의 한 주 첫날 기준)
            val offset = (month.atDay(1).dayOfWeek.value - firstDay.value + 7) % 7
            Canvas(
                Modifier
                    .fillMaxWidth()
                    // 모든 달을 6주 높이로 맞춰 줄마다 달력 위치가 가지런하게
                    .height(cell * 6 + gap * 5)
                    .pointerInput(month) {
                        detectTapGestures { o ->
                            val step = (cell + gap).toPx()
                            val index = (o.y / step).toInt() * 7 + (o.x / step).toInt() - offset
                            if (index in 0 until month.lengthOfMonth()) {
                                val date = month.atDay(index + 1)
                                if (!date.isAfter(today)) onSelect(date)
                            }
                        }
                    },
            ) {
                val cellPx = cell.toPx()
                val step = (cell + gap).toPx()
                val radius = CornerRadius(cellPx * CELL_RADIUS)
                val hairline = 1.dp.toPx()
                for (d in 1..month.lengthOfMonth()) {
                    val date = month.atDay(d)
                    val i = offset + d - 1
                    val topLeft = Offset((i % 7) * step, (i / 7) * step)
                    if (date.isAfter(today)) {
                        drawRoundRect(
                            c.border, topLeft + Offset(hairline / 2, hairline / 2), Size(cellPx - hairline, cellPx - hairline),
                            radius, style = Stroke(hairline),
                        )
                        continue
                    }
                    drawRoundRect(Color(levels[data.byDate[date]?.level ?: 0]), topLeft, Size(cellPx, cellPx), radius)
                    if (date == selected) {
                        val ring = 1.5.dp.toPx()
                        val out = 1.dp.toPx() + ring / 2
                        drawRoundRect(
                            c.foreground, topLeft - Offset(out, out), Size(cellPx + out * 2, cellPx + out * 2),
                            CornerRadius(cellPx * 0.3f), style = Stroke(ring),
                        )
                    }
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
