package com.ghwidget.app

import com.ghwidget.app.data.ActivityApi
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.GitHubClient
import com.ghwidget.app.data.ItemState
import com.ghwidget.app.data.MonthActivity
import com.ghwidget.app.data.Repo
import com.ghwidget.app.data.activityRange
import com.ghwidget.app.data.monthCounts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 한 달 화면의 '한 일': GraphQL 응답 해석, 날짜 나누기, 하루·한 달 묶기. org.json 이 필요해서 Robolectric 으로 실행 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActivityTest {

    private val seoul = ZoneId.of("Asia/Seoul")
    private val month = YearMonth.of(2026, 12)

    /** 실제 응답 모양: 커밋은 날짜별로 미국 태평양 자정(겨울 08:00Z), PR·이슈는 실제 시각 */
    private val response = """
        {"data":{"viewer":{"id":"U_1","login":"octocat","contributionsCollection":{
          "restrictedContributionsCount":1,
          "commitContributionsByRepository":[
            {"repository":{"nameWithOwner":"octocat/hello-world","url":"https://github.com/octocat/hello-world"},
             "contributions":{"nodes":[{"occurredAt":"2026-12-09T08:00:00Z","commitCount":3},{"occurredAt":"2026-12-02T08:00:00Z","commitCount":1}]}},
            {"repository":{"nameWithOwner":"github/docs","url":"https://github.com/github/docs"},
             "contributions":{"nodes":[{"occurredAt":"2026-12-09T08:00:00Z","commitCount":1}]}}
          ],
          "pullRequestContributions":{"nodes":[
            {"occurredAt":"2026-12-08T22:30:00Z","pullRequest":{"number":30,"title":"Fix toast position","state":"MERGED","isDraft":false,
              "url":"https://github.com/octocat/hello-world/pull/30","repository":{"nameWithOwner":"octocat/hello-world","url":"https://github.com/octocat/hello-world"}}},
            {"occurredAt":"2026-12-09T02:00:00Z","pullRequest":{"number":31,"title":"WIP: themes","state":"OPEN","isDraft":true,
              "url":"https://github.com/octocat/hello-world/pull/31","repository":{"nameWithOwner":"octocat/hello-world","url":"https://github.com/octocat/hello-world"}}},
            {"occurredAt":"2026-12-09T03:00:00Z","pullRequest":null}
          ]},
          "issueContributions":{"nodes":[
            {"occurredAt":"2026-12-05T15:58:54Z","issue":{"number":11,"title":"Show when a doc changed","state":"CLOSED","stateReason":"COMPLETED",
              "url":"https://github.com/github/docs/issues/11","repository":{"nameWithOwner":"github/docs","url":"https://github.com/github/docs"}}},
            {"occurredAt":"2026-12-20T05:00:00Z","issue":{"number":2,"title":"Dark icon","state":"CLOSED","stateReason":"NOT_PLANNED",
              "url":"https://github.com/octocat/new-app/issues/2","repository":{"nameWithOwner":"octocat/new-app","url":"https://github.com/octocat/new-app"}}}
          ]},
          "pullRequestReviewContributions":{"nodes":[]},
          "repositoryContributions":{"nodes":[
            {"occurredAt":"2026-12-09T01:00:00Z","repository":{"nameWithOwner":"octocat/new-app","url":"https://github.com/octocat/new-app"}}
          ]}
        }}}}
    """

    private fun parse(zone: ZoneId = seoul, calendar: List<Int> = List(31) { 0 }) =
        ActivityApi.load(onlyFirst(response), month, zone, calendar, now = 1L)

    /** 첫 요청에만 답하고 비공개 저장소 조회는 거절한다 (비공개 저장소는 PrivateActivityTest) */
    private fun onlyFirst(json: String): (String) -> String {
        var asked = 0
        return { if (asked++ == 0) json else """{"errors":[{"message":"Not here"}]}""" }
    }

    /** 날짜별 기여 수가 counts 이고 나머지 날은 0 인 12월 달력 */
    private fun calendarOf(vararg counts: Pair<Int, Int>) = List(31) { i -> counts.toMap()[i + 1] ?: 0 }

    @Test
    fun requestCoversTheWholeMonthInLocalTime() {
        val vars = JSONObject(ActivityApi.requestBody(month, seoul)).getJSONObject("variables")
        assertEquals("2026-12-01T00:00:00+09:00", vars.getString("from"))
        assertEquals("2026-12-31T23:59:59+09:00", vars.getString("to"))
        val utc = JSONObject(ActivityApi.requestBody(YearMonth.of(2026, 2), ZoneId.of("UTC"))).getJSONObject("variables")
        assertEquals("2026-02-01T00:00:00Z", utc.getString("from"))
        assertEquals("2026-02-28T23:59:59Z", utc.getString("to"))
    }

    @Test
    fun commitsKeepTheirDayInAnyTimeZone() {
        // 커밋은 날짜로만 묶여 온다: 시간대가 서쪽(하와이)이어도 전날로 밀리지 않는다
        for (zone in listOf(seoul, ZoneId.of("Pacific/Honolulu"), ZoneId.of("UTC"))) {
            val a = parse(zone)
            assertEquals(setOf(LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 2)), a.commits.map { it.date }.toSet())
        }
    }

    @Test
    fun eventsAreDatedInLocalTime() {
        val a = parse()
        // 12/8 22:30Z = 12/9 07:30 서울
        assertEquals(LocalDate.of(2026, 12, 9), a.pullRequests.first { it.number == 30 }.date)
        // 12/5 15:58Z = 12/6 00:58 서울 (UTC 로 나누면 하루 앞당겨진다)
        assertEquals(LocalDate.of(2026, 12, 6), a.issues.first { it.number == 11 }.date)
        assertEquals(LocalDate.of(2026, 12, 5), parse(ZoneId.of("UTC")).issues.first { it.number == 11 }.date)
    }

    @Test
    fun parsesStatesAndSkipsHiddenItems() {
        val a = parse()
        assertEquals("octocat", a.login)
        assertEquals(1, a.restricted)
        // 내용이 비어 온 PR(볼 수 없는 저장소)은 건너뛴다
        assertEquals(listOf(30, 31), a.pullRequests.map { it.number }.sorted())
        assertEquals(ItemState.MERGED, a.pullRequests.first { it.number == 30 }.state)
        assertEquals(ItemState.DRAFT, a.pullRequests.first { it.number == 31 }.state)
        // 이슈는 해결해서 닫았는지, 계획 없음으로 닫았는지 나눈다
        val docsIssue = a.issues.first { it.number == 11 }
        assertEquals(ItemState.CLOSED, docsIssue.state)
        assertEquals(ItemState.NOT_PLANNED, a.issues.first { it.number == 2 }.state)
        assertEquals("https://github.com/github/docs/issues/11", docsIssue.url)
        assertEquals("octocat/new-app", a.repositories.single().repo.nameWithOwner)
    }

    @Test
    fun graphqlErrorsAreReported() {
        try {
            ActivityApi.load({ """{"errors":[{"message":"Something went wrong"}]}""" }, month, seoul, emptyList(), 0L)
            fail()
        } catch (e: GitHubClient.FetchException) {
            assertEquals("Something went wrong", e.message)
        }
    }

    @Test
    fun daySummaryListsWhatWasDoneAndCountsTheRestAsPrivate() {
        val day = LocalDate.of(2026, 12, 9)
        // 커밋 4 (3 + 1) + PR 2 + 새 저장소 1 = 7, 달력에는 8 → 비공개 1
        val s = parse(calendar = calendarOf(8 to 3, 9 to 8)).summary(day, day)
        assertEquals(listOf("octocat/hello-world" to 3, "github/docs" to 1), s.commits.map { it.repo.nameWithOwner to it.count })
        assertEquals(
            "https://github.com/octocat/hello-world/commits?author=octocat&since=2026-12-09&until=2026-12-09",
            s.commits.first().url,
        )
        // 최근 것부터
        assertEquals(listOf(31, 30), s.pullRequests.map { it.number })
        assertTrue(s.issues.isEmpty())
        assertEquals(1, s.repositories.size)
        assertEquals(1, s.other)
        assertTrue(s.otherIsPrivate)
    }

    @Test
    fun monthSummaryAddsUpEachRepository() {
        val s = parse(calendar = calendarOf(9 to 5)).summary(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        assertEquals(listOf("octocat/hello-world" to 4, "github/docs" to 1), s.commits.map { it.repo.nameWithOwner to it.count })
        assertEquals(
            "https://github.com/octocat/hello-world/commits?author=octocat&since=2026-12-01&until=2026-12-31",
            s.commits.first().url,
        )
        assertEquals(2, s.issues.size)
        // 목록(커밋 5 + PR 2 + 이슈 2 + 저장소 1)이 달력보다 많아도 (달력을 받은 뒤의 기여) 음수가 되지 않는다
        assertEquals(0, s.other)
        assertFalse(s.isEmpty)
    }

    @Test
    fun monthByRepositoryPutsTheBusiestFirst() {
        val s = parse(calendar = calendarOf(2 to 1, 6 to 1, 9 to 7, 20 to 3)).summary(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31))
        val repos = s.byRepo()
        // hello-world: 커밋 4 + PR 2 = 6. docs: 커밋 1 + 이슈 1 = 2. new-app: 만듦 1 + 이슈 1 = 2 (같으면 이름순)
        assertEquals(listOf("octocat/hello-world", "github/docs", "octocat/new-app"), repos.map { it.repo.nameWithOwner })
        assertEquals(listOf(6, 2, 2), repos.map { it.total })
        val hello = repos[0]
        assertEquals(4, hello.commits)
        assertEquals(2, hello.pullRequests)
        assertFalse(hello.created)
        assertTrue(repos[2].created)
        // 저장소별 합이 목록 전체와 같다
        assertEquals(12 - s.other, repos.sumOf { it.total })
    }

    @Test
    fun calendarCountCoversOnlyTheRange() {
        val a = parse(calendar = calendarOf(1 to 2, 9 to 8, 31 to 4))
        assertEquals(8, a.calendarCount(LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 9)))
        assertEquals(0, a.calendarCount(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 10)))
        assertEquals(12, a.calendarCount(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 31)))
        assertEquals(14, a.calendarCount(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)))
    }

    @Test
    fun emptyDay() {
        val day = LocalDate.of(2026, 12, 3)
        assertTrue(parse().summary(day, day).isEmpty)
    }

    @Test
    fun repoNamesDropTheOwnerForOwnRepos() {
        assertEquals("hello-world", Repo("octocat/hello-world", "").displayName("octocat"))
        assertEquals("hello-world", Repo("Octocat/hello-world", "").displayName("octocat"))
        assertEquals("github/docs", Repo("github/docs", "").displayName("octocat"))
    }

    @Test
    fun savedActivityRoundTrips() {
        val a = parse(calendar = List(31) { it % 3 })
        assertEquals(a, MonthActivity.fromJson(a.toJson()))
    }

    @Test
    fun savedActivityOfAnOlderFormatIsNotRead() {
        // 이슈를 닫은 까닭이 없던 저장본: 읽지 않아야 새로 받는다
        val old = JSONObject(parse().toJson()).apply { remove("format") }.toString()
        assertTrue(runCatching { MonthActivity.fromJson(old) }.isFailure)
    }

    @Test
    fun monthRangeCoversOnlyDaysOnTheCalendar() {
        // 1년 전 그달: 기록이 2025-12-07(일)부터라 그 앞의 날은 달력에 없다
        val first = LocalDate.of(2025, 12, 7)
        val today = LocalDate.of(2026, 12, 11)
        val days = generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }
            .map { ContributionDay(it, 0, 0) }.toList()
        val data = ContributionData("octocat", days, 0, 0L)
        assertEquals(first..LocalDate.of(2025, 12, 31), data.activityRange(YearMonth.of(2025, 12), null, today))
        // 이번 달은 오늘까지, 그 사이 달은 한 달 전체
        assertEquals(LocalDate.of(2026, 12, 1)..today, data.activityRange(YearMonth.of(2026, 12), null, today))
        assertEquals(LocalDate.of(2026, 11, 1)..LocalDate.of(2026, 11, 30), data.activityRange(YearMonth.of(2026, 11), null, today))
        // 자정을 넘겼는데 달력을 아직 새로 받지 않았으면 달력에 있는 마지막 날까지
        assertEquals(LocalDate.of(2026, 12, 1)..today, data.activityRange(YearMonth.of(2026, 12), null, today.plusDays(1)))
        // 고른 날은 그날 하루
        val day = LocalDate.of(2025, 12, 23)
        assertEquals(day..day, data.activityRange(YearMonth.of(2025, 12), day, today))
    }

    @Test
    fun refetchWhenTheCalendarChanges() {
        val days = (1..31).map { ContributionDay(month.atDay(it), if (it == 9) 8 else 0, if (it == 9) 3 else 0) }
        val data = ContributionData("octocat", days, 8, 0L)
        val a = parse(calendar = data.monthCounts(month))
        assertTrue(a.matches(data))
        val later = data.copy(days = days.map { if (it.date.dayOfMonth == 10) it.copy(count = 1, level = 1) else it })
        assertFalse(a.matches(later))
    }
}
