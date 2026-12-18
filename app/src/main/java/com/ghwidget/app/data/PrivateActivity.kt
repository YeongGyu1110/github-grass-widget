package com.ghwidget.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** 비공개 저장소를 직접 조회해 모은 그 달의 기여 */
class PrivateActivity(
    val commits: List<CommitDay>,
    val pullRequests: List<ActivityItem>,
    val issues: List<ActivityItem>,
    val repositories: List<ActivityItem>,
    /** 볼 수 있는 비공개 저장소가 하나라도 있는지 (없으면 이 앱을 설치하지 않은 것) */
    val anyVisible: Boolean,
)

/**
 * 비공개 저장소에서 한 일을 저장소마다 조회해 모은다.
 *
 * GitHub 가 모아 주는 기여(contributionsCollection)에 비공개 저장소의 내용이 들어가려면 OAuth 의 read:user scope 가
 * 필요한데 GitHub App 에는 그에 맞는 권한이 없다. 그래서 비공개 기여는 수(restrictedContributionsCount)만 온다.
 * 대신 이 앱을 설치한 저장소는 읽을 수 있으므로, GitHub 가 기여로 세는 기준대로 직접 모은다:
 * 포크가 아닌 저장소의 기본 브랜치에 내가 쓴 커밋(쓴 날짜로), 내가 연 PR·이슈, 내가 만든 저장소.
 * 리뷰는 언제 했는지 모아서 물을 수 없어 넣지 않는다 (수로 남는다)
 */
internal object PrivateActivityApi {

    private const val REPO = "nameWithOwner url isPrivate"

    /** 커밋은 커밋한 날짜로 찾아 쓴 날짜로 센다. 둘이 다를 수 있어 앞뒤로 넉넉히 찾는다 */
    private const val MARGIN_DAYS = 2L

    /** 한 저장소의 커밋을 100개씩 이만큼까지만 (한 달에 1,000개). 넘으면 나머지는 수로 남는다 */
    private const val MAX_HISTORY_PAGES = 10

    private const val HISTORY = """
        defaultBranchRef { target { ... on Commit {
          history(first: 100, after: ${'$'}commits, since: ${'$'}since, until: ${'$'}until, author: {id: ${'$'}me}) {
            pageInfo { hasNextPage endCursor }
            nodes { authoredDate }
          }
        } } }
    """

    /** 최근에 푸시한 저장소부터 50곳씩. PR·이슈·새 저장소는 첫 요청에만 (first) */
    private const val QUERY = """
        query(${'$'}me: ID!, ${'$'}since: GitTimestamp!, ${'$'}until: GitTimestamp!, ${'$'}prs: String!, ${'$'}issues: String!,
              ${'$'}repos: String, ${'$'}commits: String, ${'$'}first: Boolean!) {
          viewer {
            repositories(first: 50, after: ${'$'}repos, privacy: PRIVATE, isFork: false,
                ownerAffiliations: [OWNER, COLLABORATOR, ORGANIZATION_MEMBER], orderBy: {field: PUSHED_AT, direction: DESC}) {
              pageInfo { hasNextPage endCursor }
              nodes { id $REPO pushedAt $HISTORY }
            }
            created: repositories(first: 50, privacy: PRIVATE, isFork: false, ownerAffiliations: [OWNER],
                orderBy: {field: CREATED_AT, direction: DESC}) @include(if: ${'$'}first) {
              nodes { $REPO createdAt }
            }
          }
          prs: search(type: ISSUE, query: ${'$'}prs, first: 100) @include(if: ${'$'}first) {
            nodes { ... on PullRequest { number title state isDraft url createdAt repository { $REPO } } }
          }
          issues: search(type: ISSUE, query: ${'$'}issues, first: 100) @include(if: ${'$'}first) {
            nodes { ... on Issue { number title state stateReason url createdAt repository { $REPO } } }
          }
        }
    """

    /** 한 저장소의 커밋이 100개를 넘을 때 그다음 */
    private const val MORE_COMMITS = """
        query(${'$'}repo: ID!, ${'$'}me: ID!, ${'$'}since: GitTimestamp!, ${'$'}until: GitTimestamp!, ${'$'}commits: String) {
          node(id: ${'$'}repo) { ... on Repository { $HISTORY } }
        }
    """

    /** send: GraphQL 요청 본문을 보내고 응답 본문을 받는다. me·login: 로그인한 계정 */
    fun fetch(send: (String) -> String, me: String, login: String, month: YearMonth, zone: ZoneId): PrivateActivity {
        val start = month.atDay(1).atStartOfDay(zone)
        val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).minusSeconds(1)
        val range = "${start.format(ActivityApi.TIME)}..${end.format(ActivityApi.TIME)}"
        val window = JSONObject()
            .put("me", me)
            .put("since", start.minusDays(MARGIN_DAYS).format(ActivityApi.TIME))
            .put("until", end.plusDays(MARGIN_DAYS).format(ActivityApi.TIME))
        fun request(query: String, vararg more: Pair<String, Any?>): JSONObject {
            val variables = JSONObject(window.toString()).apply { more.forEach { (k, v) -> put(k, v) } }
            return JSONObject(send(JSONObject().put("query", query).put("variables", variables).toString()))
        }

        val commits = ArrayList<CommitDay>()
        var pullRequests = emptyList<ActivityItem>()
        var issues = emptyList<ActivityItem>()
        var created = emptyList<ActivityItem>()
        var anyVisible = false
        var cursor: String? = null
        var first = true
        do {
            val res = request(
                QUERY,
                "prs" to "author:$login is:private is:pr created:$range",
                "issues" to "author:$login is:private is:issue created:$range",
                "repos" to cursor, "first" to first,
            )
            val viewer = GitHubClient.viewer(res, has = "repositories")
            val page = viewer.getJSONObject("repositories")
            val repos = page.nodes()
            anyVisible = anyVisible || repos.isNotEmpty()
            for (o in repos) {
                val repo = ActivityApi.repo(o) ?: continue
                val perDay = sortedMapOf<LocalDate, Int>()
                var history = history(o)
                for (n in 1..MAX_HISTORY_PAGES) {
                    history?.nodes()?.forEach {
                        val day = ActivityApi.instant(it.getString("authoredDate")).atZone(zone).toLocalDate()
                        if (YearMonth.from(day) == month) perDay.merge(day, 1, Int::plus)
                    }
                    val next = history?.nextCursor() ?: break
                    if (n == MAX_HISTORY_PAGES) break
                    history = history(request(MORE_COMMITS, "repo" to o.getString("id"), "commits" to next).optJSONObject("data")?.optJSONObject("node"))
                }
                perDay.forEach { (day, count) -> commits += CommitDay(day, repo, count) }
            }
            if (first) {
                val data = res.getJSONObject("data")
                fun found(key: String) = data.optJSONObject(key)?.nodes().orEmpty()
                    .filter { it.has("createdAt") }
                    .mapNotNull { ActivityApi.item(it, ActivityApi.instant(it.getString("createdAt")), zone) }
                pullRequests = found("prs")
                issues = found("issues")
                created = viewer.optJSONObject("created")?.nodes().orEmpty().mapNotNull { o ->
                    ActivityApi.repo(o)?.let { ActivityApi.created(it, ActivityApi.instant(o.getString("createdAt")), zone) }
                }.filter { YearMonth.from(it.date) == month }
                first = false
            }
            // 그 달보다 먼저 푸시가 끝난 저장소부터는 그 달의 커밋이 없다
            val lastPush = repos.lastOrNull()?.optString("pushedAt")?.let { runCatching { ActivityApi.instant(it) }.getOrNull() }
            cursor = page.nextCursor()?.takeIf { lastPush != null && !lastPush.isBefore(start.toInstant()) }
        } while (cursor != null)
        return PrivateActivity(commits, pullRequests, issues, created, anyVisible)
    }

    /** 저장소의 기본 브랜치에서 내가 쓴 커밋 (빈 저장소나 볼 수 없는 저장소면 null) */
    private fun history(repo: JSONObject?): JSONObject? =
        repo?.optJSONObject("defaultBranchRef")?.optJSONObject("target")?.optJSONObject("history")

    private fun JSONObject.nodes(): List<JSONObject> {
        val arr = optJSONArray("nodes") ?: JSONArray()
        return (0 until arr.length()).mapNotNull(arr::optJSONObject)
    }

    private fun JSONObject.nextCursor(): String? =
        optJSONObject("pageInfo")?.takeIf { it.optBoolean("hasNextPage") }?.optString("endCursor")?.takeIf { it.isNotEmpty() }
}
