package com.ghwidget.app

import com.ghwidget.app.data.ActivityApi
import com.ghwidget.app.data.GitHubClient
import com.ghwidget.app.data.GitHubClient.FetchException.Kind
import com.ghwidget.app.data.ItemState
import com.ghwidget.app.data.MonthActivity
import com.ghwidget.app.data.PrivateActivityApi
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 비공개 저장소를 직접 조회해 '한 일'에 합치기 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivateActivityTest {

    private val seoul = ZoneId.of("Asia/Seoul")
    private val month = YearMonth.of(2026, 12)
    private val from = LocalDate.of(2026, 12, 1)
    private val to = LocalDate.of(2026, 12, 31)

    /** GitHub 가 모아 준 기여: 공개 저장소에 커밋 1, 비공개는 수만 */
    private fun contributions(restricted: Int) = """
        {"data":{"viewer":{"id":"U_1","login":"octocat","contributionsCollection":{
          "restrictedContributionsCount":$restricted,
          "commitContributionsByRepository":[
            {"repository":{"nameWithOwner":"octocat/open","url":"https://github.com/octocat/open","isPrivate":false},
             "contributions":{"nodes":[{"occurredAt":"2026-12-09T08:00:00Z","commitCount":1}]}}],
          "pullRequestContributions":{"nodes":[]},"issueContributions":{"nodes":[]},
          "pullRequestReviewContributions":{"nodes":[]},"repositoryContributions":{"nodes":[]}}}}}
    """

    private fun page(next: String?) = """{"hasNextPage":${next != null},"endCursor":${next?.let { "\"$it\"" }}}"""

    private fun history(vararg authored: String, next: String? = null) =
        """{"target":{"history":{"pageInfo":${page(next)},"nodes":[${authored.joinToString { """{"authoredDate":"$it"}""" }}]}}}"""

    private fun repoFields(name: String) = """"nameWithOwner":"octocat/$name","url":"https://github.com/octocat/$name","isPrivate":true"""

    private fun repo(name: String, branch: String? = history(), pushed: String = "2026-12-20T00:00:00Z") =
        """{"id":"R_$name",${repoFields(name)},"pushedAt":"$pushed","defaultBranchRef":$branch}"""

    private fun repositories(vararg repos: String, next: String? = null, more: String = "", errors: String = "") =
        """{"data":{"viewer":{"repositories":{"pageInfo":${page(next)},"nodes":[${repos.joinToString()}]}$more}$extra}$errors}"""

    /** 첫 요청에만 오는 PR·이슈 */
    private var extra = ""

    private val sent = ArrayList<JSONObject>()

    /** 요청을 기록하고 차례대로 답한다 */
    private fun replies(vararg json: String): (String) -> String = { body ->
        sent += JSONObject(body).getJSONObject("variables")
        json[sent.size - 1]
    }

    private fun load(send: (String) -> String, calendar: Int = 0): MonthActivity =
        ActivityApi.load(send, month, seoul, List(31) { if (it == 8) calendar else 0 }, now = 1L)

    @Test
    fun privateWorkIsListedWithPublicWork() {
        extra = ""","prs":{"nodes":[
            {"number":7,"title":"Secret feature","state":"OPEN","isDraft":true,"url":"https://github.com/octocat/vault/pull/7",
             "createdAt":"2026-12-08T22:30:00Z","repository":{${repoFields("vault")}}},{}]},
          "issues":{"nodes":[
            {"number":3,"title":"Leak","state":"CLOSED","stateReason":"NOT_PLANNED","url":"https://github.com/octocat/vault/issues/3",
             "createdAt":"2026-12-09T01:00:00Z","repository":{${repoFields("vault")}}}]}"""
        // 서울 날짜로: 12/8 16:00Z = 12/9. 11월과 1월에 쓴 커밋은 뺀다
        val vault = repo("vault", history("2026-12-09T03:00:00Z", "2026-12-08T16:00:00Z", "2026-11-30T14:59:59Z", "2026-12-31T15:00:00Z"))
        val created = ""","created":{"nodes":[{${repoFields("vault")},"createdAt":"2026-12-09T00:00:00Z"},{${repoFields("old")},"createdAt":"2026-11-01T00:00:00Z"}]}"""
        val a = load(replies(contributions(restricted = 6), repositories(vault, repo("empty", branch = null), more = created)), calendar = 7)

        val day = LocalDate.of(2026, 12, 9)
        val s = a.summary(day, day)
        assertEquals(listOf("octocat/vault" to 2, "octocat/open" to 1), s.commits.map { it.repo.nameWithOwner to it.count })
        assertEquals(listOf(true, false), s.commits.map { it.repo.isPrivate })
        assertEquals(listOf("Secret feature" to ItemState.DRAFT), s.pullRequests.map { it.title to it.state })
        assertEquals(listOf("Leak" to ItemState.NOT_PLANNED), s.issues.map { it.title to it.state })
        assertEquals(listOf("octocat/vault"), s.repositories.map { it.repo.nameWithOwner })
        // 달력의 7 가운데 커밋 3 + PR 1 + 이슈 1 + 새 저장소 1 을 찾았고, 볼 수 없는 것이 하나 남는다
        assertEquals(1, s.other)
        assertTrue(s.otherIsPrivate)
        assertFalse(s.notConnected)
        assertEquals(a, MonthActivity.fromJson(a.toJson()))

        val v = sent[1]
        assertEquals("author:octocat is:private is:pr created:2026-12-01T00:00:00+09:00..2026-12-31T23:59:59+09:00", v.getString("prs"))
        assertEquals("U_1", v.getString("me"))
        assertTrue(v.getBoolean("first"))
    }

    @Test
    fun nothingMoreIsAskedWithoutPrivateContributions() {
        val a = load(replies(contributions(restricted = 0)))
        assertEquals(1, sent.size)
        assertFalse(a.notConnected)
    }

    @Test
    fun followsEveryPage() {
        val a = load(replies(
            contributions(restricted = 4),
            repositories(repo("busy", history("2026-12-02T01:00:00Z", next = "c1")), next = "r1"),
            """{"data":{"node":{"defaultBranchRef":${history("2026-12-03T01:00:00Z", next = "c2")}}}}""",
            """{"data":{"node":{"defaultBranchRef":${history("2026-12-03T02:00:00Z")}}}}""",
            // 12월이 되기 전에 푸시가 끝난 저장소가 나오면 그다음 쪽은 보지 않는다
            repositories(repo("second", history("2026-12-04T01:00:00Z")), repo("quiet", pushed = "2026-11-20T00:00:00Z"), next = "r2"),
        ))
        assertEquals(5, sent.size)
        assertEquals(listOf("c1", "c2"), sent.slice(2..3).map { it.getString("commits") })
        assertEquals(listOf("R_busy", "R_busy"), sent.slice(2..3).map { it.getString("repo") })
        assertEquals("r1", sent[4].getString("repos"))
        assertFalse(sent[4].getBoolean("first"))
        assertEquals(
            listOf("octocat/busy" to 3, "octocat/open" to 1, "octocat/second" to 1),
            a.summary(from, to).commits.map { it.repo.nameWithOwner to it.count },
        )
    }

    /** 이 앱을 설치하지 않았으면 볼 수 있는 비공개 저장소가 없다 */
    @Test
    fun noVisibleRepositoryMeansNotConnected() {
        val a = load(replies(contributions(restricted = 2), repositories()), calendar = 3)
        assertTrue(a.notConnected)
        val s = a.summary(from, to)
        assertEquals(2, s.other)
        assertTrue(s.notConnected)
    }

    /** 저장소 하나가 막혀 오류가 섞여 와도 나머지는 보여준다 */
    @Test
    fun oneBlockedRepositoryDoesNotHideTheRest() {
        val errors = ""","errors":[{"type":"FORBIDDEN","message":"Resource not accessible"}]"""
        val a = load(replies(
            contributions(restricted = 2),
            repositories("null", repo("fine", history("2026-12-02T01:00:00Z")), errors = errors),
        ))
        assertTrue(a.commits.any { it.repo.nameWithOwner == "octocat/fine" })
    }

    /** GitHub 가 조회를 거절하면 공개 기여만이라도. 비공개는 예전처럼 수로 남고, 연결하라고 하지 않는다 */
    @Test
    fun refusedLookupKeepsPublicWork() {
        var reason: Kind? = null
        val a = ActivityApi.load(
            replies(contributions(restricted = 2), """{"errors":[{"message":"Something went wrong"}]}"""),
            month, seoul, List(31) { 0 }, now = 1L,
        ) { reason = it.kind }
        assertEquals(Kind.GRAPHQL, reason)
        assertEquals(listOf("octocat/open"), a.commits.map { it.repo.nameWithOwner })
        assertFalse(a.notConnected)
    }

    /** 잠깐의 서버 오류는 실패로 둔다: 다시 받으면 되는 것을 볼 수 없는 기여로 저장하지 않게 */
    @Test
    fun serverErrorsAreNotSwallowed() {
        val first = replies(contributions(restricted = 2))
        try {
            load({ if (sent.isEmpty()) first(it) else throw GitHubClient.FetchException("502", Kind.SERVER, 502, retryable = true) })
            fail()
        } catch (e: GitHubClient.FetchException) {
            assertEquals(Kind.SERVER, e.kind)
        }
    }

    /** GitHub 가 비공개 저장소의 내용도 알려주기 시작하면 두 번 세지 않는다 */
    @Test
    fun alreadyKnownRepositoryIsNotCountedTwice() {
        val open = """{"id":"R_open",${repoFields("open")},"pushedAt":"2026-12-20T00:00:00Z","defaultBranchRef":${history("2026-12-09T01:00:00Z")}}"""
        val a = load(replies(contributions(restricted = 1), repositories(open)))
        assertEquals(1, a.summary(from, to).commits.single().count)
    }

    /** 실제 토큰으로 확인하고 싶을 때만: 환경 변수 GITHUB_TOKEN 이 있으면 실행. 이름은 빼고 수만 적는다 */
    @Test
    fun liveFetchWithToken() {
        val token = System.getenv("GITHUB_TOKEN")
        assumeTrue("GITHUB_TOKEN 없음 - 건너뜀", !token.isNullOrBlank())
        val send = { body: String -> GitHubClient.graphql(token!!, body) }
        val viewer = JSONObject(send("""{"query":"{viewer{id login}}"}""")).getJSONObject("data").getJSONObject("viewer")
        for (back in 0L..2L) {
            val m = YearMonth.now().minusMonths(back)
            val p = PrivateActivityApi.fetch(send, viewer.getString("id"), viewer.getString("login"), m, ZoneId.systemDefault())
            println("$m 비공개: 커밋 ${p.commits.sumOf { it.count }}, PR ${p.pullRequests.size}, 이슈 ${p.issues.size}, 새 저장소 ${p.repositories.size}")
            assertTrue((p.pullRequests + p.issues + p.repositories).all { it.repo.isPrivate })
        }
    }
}
