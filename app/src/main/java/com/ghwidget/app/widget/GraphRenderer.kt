package com.ghwidget.app.widget

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.ghwidget.app.R
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.WidgetStyle
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 위젯 한 장을 통째로 비트맵으로 그린다: 배경 + 헤더(이름/총합/연속일) + 잔디 그래프.
 * 위젯 크기에 맞춰 칸 크기와 표시할 주(week) 수를 자동으로 정한다.
 */
object GraphRenderer {

    private const val PAD = 12f
    private const val HEADER_H = 16f
    private const val HEADER_GAP = 6f
    private const val MONTH_H = 12f
    private const val GAP_RATIO = 0.22f
    private const val CORNER = 20f
    /**
     * 칸 크기는 높이를 채우도록 정한다. 그래서 요약 줄이나 월 이름을 끄면 비는 자리만큼 칸이 커진다.
     * 다만 BASE_CELL 보다 커지는 건 그래도 MIN_WEEKS 주 이상 보일 때까지만, 그리고 MAX_CELL 까지만
     * (큰 위젯에서는 칸을 키우는 대신 더 많은 주를 보여 준다)
     */
    private const val BASE_CELL = 16f
    private const val MAX_CELL = 24f
    private const val MIN_WEEKS = 12

    /** 비트맵 한 장 최대 픽셀 수 (RemoteViews 비트맵 메모리 제한 대비) */
    private const val MAX_PIXELS = 1_200_000f

    /**
     * 위젯이 보여주는 주(week) 수. 그릴 때와 같은 계산이라 실제 위젯과 같다.
     * 잔디 화면의 위젯 목록에서 크기가 다른 위젯끼리 구별하는 데 쓴다 ("최근 23주").
     * 기록이 없어 잔디 대신 안내 문구를 그릴 때는 0
     */
    fun weeksShown(widthDp: Float, heightDp: Float, density: Float, style: WidgetStyle, data: ContributionData?): Int {
        if (data == null || data.days.isEmpty()) return 0
        val d = effectiveDensity(widthDp, heightDp, density)
        val area = contentArea(pixelSize(widthDp, d).toFloat(), pixelSize(heightDp, d).toFloat(), heightDp, d, style, data)
        return gridLayout(area, d, style, maxWeeks(data))?.weeks ?: 0
    }

    /** 비트맵이 너무 크면 밀도를 낮춰 픽셀 수를 줄인다 */
    private fun effectiveDensity(widthDp: Float, heightDp: Float, density: Float): Float {
        val pixels = widthDp * density * heightDp * density
        return if (pixels > MAX_PIXELS) density * sqrt(MAX_PIXELS / pixels) else density
    }

    private fun pixelSize(dp: Float, d: Float): Int = max(1, (dp * d).toInt())

    /** 그래프가 들어갈 자리: 둘레 여백을 빼고, 요약 줄을 보이면 그 아래부터 */
    private class Area(val headerTop: Float, val left: Float, val top: Float, val right: Float, val bottom: Float)

    private fun contentArea(w: Float, h: Float, heightDp: Float, d: Float, style: WidgetStyle, data: ContributionData?): Area {
        val pad = (if (heightDp < 90f) 8f else PAD) * d
        val top = if (style.showHeader && data != null) pad + (HEADER_H + HEADER_GAP) * d else pad
        return Area(headerTop = pad, left = pad, top = top, right = w - pad, bottom = h - pad)
    }

    /** 기록에 있는 주 수 (위젯이 이보다 많이 보여줄 수는 없다). 기록이 없으면 GitHub 1년 그래프의 53주 */
    private fun maxWeeks(data: ContributionData?): Int {
        val first = data?.days?.firstOrNull()?.date ?: return 53
        val last = data.lastDate ?: return 53
        return (ChronoUnit.WEEKS.between(weekStart(first), weekStart(last)) + 1).toInt()
    }

    /** 잔디 칸 배치: 몇 주를, 어떤 칸 크기로, 어디에 (월 이름 줄 포함) */
    private class Grid(val weeks: Int, val cell: Float, val gap: Float, val x0: Float, val y0: Float, val monthH: Float)

    private fun gridLayout(a: Area, d: Float, style: WidgetStyle, maxWeeks: Int): Grid? {
        val areaW = a.right - a.left
        var monthH = if (style.showMonths) MONTH_H * d else 0f
        if (a.bottom - a.top - monthH < 35f * d) monthH = 0f   // 너무 낮으면 월 표시 생략
        val areaH = a.bottom - a.top - monthH
        if (areaW <= 0f || areaH <= 0f) return null

        val r = GAP_RATIO
        val growCap = max(BASE_CELL * d, areaW / (MIN_WEEKS + (MIN_WEEKS - 1) * r))
        val sH = min(areaH / (7 + 6 * r), min(MAX_CELL * d, growCap))
        // 칸 크기가 딱 N주에 맞춰진 경우 부동소수점 오차로 N-1 주가 되지 않도록 조금 여유를 둔다
        val weeks = floor((areaW + sH * r) / (sH * (1 + r)) + 1e-3f).toInt().coerceIn(1, maxWeeks)
        val s = min(sH, areaW / (weeks + (weeks - 1) * r))
        val g = s * r
        val gridW = weeks * s + (weeks - 1) * g
        val gridH = 7 * s + 6 * g
        return Grid(
            weeks = weeks, cell = s, gap = g,
            x0 = a.left + (areaW - gridW) / 2f,
            y0 = a.top + monthH + (areaH - gridH) / 2f,
            monthH = monthH,
        )
    }

    fun render(
        res: Resources,
        widthDp: Float,
        heightDp: Float,
        density: Float,
        dark: Boolean,
        style: WidgetStyle,
        data: ContributionData?,
        message: String?,
    ): Bitmap {
        val d = effectiveDensity(widthDp, heightDp, density)
        val w = pixelSize(widthDp, d)
        val h = pixelSize(heightDp, d)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val pal = Palette.of(style.palette, dark)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 배경
        val alpha = (style.bgOpacity.coerceIn(0, 100) * 255 / 100)
        if (alpha > 0) {
            paint.color = pal.background
            paint.alpha = alpha
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), CORNER * d, CORNER * d, paint)
            paint.alpha = 255
        }

        val area = contentArea(w.toFloat(), h.toFloat(), heightDp, d, style, data)
        val text = TextPaint(Paint.ANTI_ALIAS_FLAG)

        if (style.showHeader && data != null) {
            drawHeader(res, canvas, text, pal, d, area.left, area.right, area.headerTop, data.username, data)
        }

        if (data == null || data.days.isEmpty()) {
            drawMessage(canvas, text, pal, d, area.left, area.top, area.right, area.bottom, message ?: res.getString(R.string.loading))
            return bmp
        }

        drawGraph(canvas, paint, text, pal, d, style, data, area)
        return bmp
    }

    private fun drawHeader(
        res: Resources,
        canvas: Canvas, text: TextPaint, pal: Palette, d: Float,
        left: Float, right: Float, top: Float, username: String, data: ContributionData?,
    ) {
        val baseline = top + HEADER_H * d * 0.8f

        text.typeface = Typeface.DEFAULT
        text.textSize = 11f * d
        text.color = pal.textSecondary
        var rightText = ""
        var rightW = 0f
        if (data != null) {
            val nf = NumberFormat.getIntegerInstance()
            val total = nf.format(data.total)
            val streak = data.currentStreak().let { if (it > 0) res.getString(R.string.widget_header_streak, it) else "" }
            val short = res.getQuantityString(R.plurals.widget_header_short, data.total, total)
            val maxRight = (right - left) * 0.62f
            // 자리가 모자라면 짧은 문구로
            rightText = listOf(
                res.getQuantityString(R.plurals.widget_header_long, data.total, total) + streak,
                short + streak,
                short,
                res.getString(R.string.widget_header_compact, total),
            ).firstOrNull { text.measureText(it) <= maxRight } ?: ""
            rightW = text.measureText(rightText)
            canvas.drawText(rightText, right - rightW, baseline, text)
        }

        text.typeface = Typeface.DEFAULT_BOLD
        text.textSize = 13f * d
        text.color = pal.textPrimary
        val avail = right - left - rightW - (if (rightText.isEmpty()) 0f else 8f * d)
        canvas.drawText(ellipsize(username, text, avail), left, baseline, text)
    }

    private fun ellipsize(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var end = s.length
        while (end > 0 && p.measureText(s, 0, end) + p.measureText("…") > maxW) end--
        return if (end == 0) "" else s.substring(0, end) + "…"
    }

    private fun drawMessage(
        canvas: Canvas, text: TextPaint, pal: Palette, d: Float,
        left: Float, top: Float, right: Float, bottom: Float, message: String,
    ) {
        text.typeface = Typeface.DEFAULT
        text.textSize = 12f * d
        text.color = pal.textSecondary
        val width = max(1, (right - left).toInt())
        val layout = StaticLayout.Builder.obtain(message, 0, message.length, text, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setMaxLines(3)
            .build()
        canvas.save()
        canvas.translate(left, top + max(0f, (bottom - top - layout.height) / 2f))
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawGraph(
        canvas: Canvas, paint: Paint, text: TextPaint, pal: Palette, d: Float,
        style: WidgetStyle, data: ContributionData, area: Area,
    ) {
        val first = data.days.first().date
        val last = data.lastDate!!
        val lastWeekStart = weekStart(last)
        val grid = gridLayout(area, d, style, maxWeeks(data)) ?: return
        val weeks = grid.weeks
        val s = grid.cell
        val g = grid.gap
        val x0 = grid.x0
        val y0 = grid.y0
        val monthH = grid.monthH
        val radius = s * 0.22f

        val firstColStart = lastWeekStart.minusWeeks((weeks - 1).toLong())
        val cell = RectF()
        for (c in 0 until weeks) {
            val colStart = firstColStart.plusWeeks(c.toLong())
            val x = x0 + c * (s + g)
            for (row in 0 until 7) {
                val date = colStart.plusDays(row.toLong())
                if (date.isAfter(last) || date.isBefore(first)) continue
                val level = data.byDate[date]?.level ?: 0
                paint.color = pal.levels[level]
                val y = y0 + row * (s + g)
                cell.set(x, y, x + s, y + s)
                canvas.drawRoundRect(cell, radius, radius, paint)
            }
        }

        if (monthH > 0f) drawMonths(canvas, text, pal, d, firstColStart, weeks, x0, s + g, y0 - 3f * d)
    }

    private fun drawMonths(
        canvas: Canvas, text: TextPaint, pal: Palette, d: Float,
        firstColStart: LocalDate, weeks: Int, x0: Float, step: Float, baseline: Float,
    ) {
        text.typeface = Typeface.DEFAULT
        text.textSize = 9f * d
        text.color = pal.textSecondary

        // 각 열의 첫날(일요일) 기준으로 월이 바뀌는 열을 후보로
        val candidates = ArrayList<Pair<Int, LocalDate>>()
        for (c in 0 until weeks) {
            val date = firstColStart.plusWeeks(c.toLong())
            if (c == 0 || date.month != date.minusWeeks(1).month) candidates += c to date
        }
        // 첫 열의 월이 바로 다음에 바뀌면 라벨이 겹치므로 생략
        if (candidates.size > 1 && candidates[1].first - candidates[0].first < 3) candidates.removeAt(0)

        val locale = Locale.getDefault()
        var lastEnd = -Float.MAX_VALUE
        for ((c, date) in candidates) {
            val label = date.month.getDisplayName(TextStyle.SHORT, locale)
            val x = x0 + c * step
            val lw = text.measureText(label)
            if (x < lastEnd + 4f * d || x + lw > canvas.width) continue
            canvas.drawText(label, x, baseline, text)
            lastEnd = x + lw
        }
    }

    /** GitHub 처럼 일요일 시작 주 */
    private fun weekStart(date: LocalDate): LocalDate =
        date.minusDays((date.dayOfWeek.value % 7).toLong())
}
