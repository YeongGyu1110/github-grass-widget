package com.ghwidget.app

import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.MonthStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** 한 달 크게 보기 위의 요약: 합계, 기여한 날, 하루 최고 */
class MonthStatsTest {

    private fun data(vararg days: Pair<String, Int>) = ContributionData(
        "octocat",
        days.map { (d, n) -> ContributionDay(LocalDate.parse(d), n, if (n == 0) 0 else 1) },
        days.sumOf { it.second },
        0L,
    )

    @Test
    fun countsOnlyThatMonth() {
        val d = data("2026-10-31" to 9, "2026-11-01" to 3, "2026-11-02" to 0, "2026-11-15" to 7, "2026-12-01" to 4)
        assertEquals(MonthStats(total = 10, activeDays = 2, bestDay = 7), d.monthStats(YearMonth.of(2026, 11), LocalDate.of(2026, 12, 6)))
    }

    /** 이번 달은 오늘까지만 센다 (미리 받아 둔 미래 날짜가 있어도) */
    @Test
    fun ignoresDaysAfterToday() {
        val d = data("2026-12-01" to 2, "2026-12-06" to 5, "2026-12-07" to 8)
        assertEquals(MonthStats(total = 7, activeDays = 2, bestDay = 5), d.monthStats(YearMonth.of(2026, 12), LocalDate.of(2026, 12, 6)))
    }

    /** 달력은 기록이 시작되는 1년 전 그달부터: 달마다 합계를 더하면 최근 1년 합계와 같다 */
    @Test
    fun calendarStartsAtFirstRecordedMonth() {
        val d = data("2025-12-07" to 21, "2026-01-02" to 5, "2026-12-07" to 4)
        val today = LocalDate.of(2026, 12, 7)
        val months = d.calendarMonths(today)
        assertEquals(13, months.size)
        assertEquals(YearMonth.of(2025, 12), months.first())
        assertEquals(YearMonth.of(2026, 12), months.last())
        assertEquals(d.total, months.sumOf { d.monthStats(it, today).total })
    }

    @Test
    fun emptyMonth() {
        assertEquals(MonthStats(0, 0, 0), data().monthStats(YearMonth.of(2026, 1), LocalDate.of(2026, 12, 6)))
    }
}
