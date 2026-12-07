package com.ghwidget.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** 하루치 기여 정보. level 은 GitHub 의 0(없음)~4(가장 많음) 단계. */
data class ContributionDay(
    val date: LocalDate,
    val count: Int,
    val level: Int,
)

/** 한 달 요약: 합계, 기여한 날 수, 하루에 가장 많이 한 기여 수 */
data class MonthStats(val total: Int, val activeDays: Int, val bestDay: Int)

data class ContributionData(
    val username: String,
    /** 날짜 오름차순 */
    val days: List<ContributionDay>,
    /** GitHub 가 표시하는 최근 1년 총 기여 수 */
    val total: Int,
    val fetchedAt: Long,
) {
    val byDate: Map<LocalDate, ContributionDay> by lazy { days.associateBy { it.date } }

    val lastDate: LocalDate? get() = days.lastOrNull()?.date

    /** 기록이 시작되는 날 (GitHub 의 1년 그래프는 1년 전 주의 일요일부터) */
    val firstDate: LocalDate? get() = days.firstOrNull()?.date

    /**
     * 달력에 보여줄 달: 기록이 시작되는 달(대개 일부만 있는 1년 전 그달)부터 이번 달까지.
     * 그래서 달마다 합계를 더하면 GitHub 의 최근 1년 합계(total)와 같다. 기록이 없으면 최근 12개월
     */
    fun calendarMonths(today: LocalDate): List<YearMonth> {
        val thisMonth = YearMonth.from(today)
        val start = firstDate?.let(YearMonth::from)?.takeIf { !it.isAfter(thisMonth) } ?: thisMonth.minusMonths(11)
        return generateSequence(start) { it.plusMonths(1) }.takeWhile { !it.isAfter(thisMonth) }.toList()
    }

    /** 오늘(또는 오늘 기여가 아직 없다면 어제)부터 거꾸로 이어지는 연속 기여 일수 */
    fun currentStreak(today: LocalDate = LocalDate.now()): Int {
        var d = today
        if ((byDate[d]?.count ?: 0) == 0) d = d.minusDays(1)
        var streak = 0
        while ((byDate[d]?.count ?: 0) > 0) {
            streak++
            d = d.minusDays(1)
        }
        return streak
    }

    /** 기간 안에서 가장 길게 이어진 연속 기여 일수 */
    fun longestStreak(): Int {
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for (day in days) {
            run = if (day.count > 0 && prev != null && day.date == prev.plusDays(1) && run > 0) run + 1
            else if (day.count > 0) 1 else 0
            best = maxOf(best, run)
            prev = day.date
        }
        return best
    }

    /** 한 달 요약. 아직 오지 않은 날은 세지 않는다 */
    fun monthStats(month: YearMonth, today: LocalDate): MonthStats {
        val counts = (1..month.lengthOfMonth())
            .map(month::atDay)
            .filter { !it.isAfter(today) }
            .map { byDate[it]?.count ?: 0 }
        return MonthStats(total = counts.sum(), activeDays = counts.count { it > 0 }, bestDay = counts.maxOrNull() ?: 0)
    }

    fun toJson(): String = JSONObject().apply {
        put("username", username)
        put("total", total)
        put("fetchedAt", fetchedAt)
        put("days", JSONArray().apply {
            days.forEach { put(JSONArray().put(it.date.toString()).put(it.count).put(it.level)) }
        })
    }.toString()

    companion object {
        fun fromJson(json: String): ContributionData {
            val o = JSONObject(json)
            val arr = o.getJSONArray("days")
            val days = (0 until arr.length()).map {
                val d = arr.getJSONArray(it)
                ContributionDay(LocalDate.parse(d.getString(0)), d.getInt(1), d.getInt(2))
            }
            return ContributionData(
                username = o.getString("username"),
                days = days,
                total = o.getInt("total"),
                fetchedAt = o.getLong("fetchedAt"),
            )
        }
    }
}
