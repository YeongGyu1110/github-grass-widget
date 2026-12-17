package com.ghwidget.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** GitHub 저장소: "owner/name" 과 주소 */
data class Repo(val nameWithOwner: String, val url: String) {
    /** 내 저장소면 이름만, 남의 저장소면 "owner/name" */
    fun displayName(login: String): String =
        if (nameWithOwner.startsWith("$login/", ignoreCase = true)) nameWithOwner.substringAfter('/') else nameWithOwner
}

/** 한 저장소에 하루 동안 한 커밋 수 */
data class CommitDay(val date: LocalDate, val repo: Repo, val count: Int)

/** PR·이슈·리뷰·새 저장소 하나. 저장소를 만든 기록이면 number 가 0 이고 title 은 저장소 이름 */
data class ActivityItem(
    val date: LocalDate,
    /** 한 시각 (epoch ms). 같은 날 안에서 최근 것부터 놓는 데 쓴다 */
    val time: Long,
    val repo: Repo,
    val number: Int,
    val title: String,
    val state: ItemState,
    val url: String,
)

/**
 * PR·이슈의 상태. CLOSED 는 PR 이면 병합하지 않고 닫음, 이슈면 해결해서 닫음.
 * NOT_PLANNED 는 이슈를 '계획 없음'·'중복'으로 닫음 (GitHub 는 해결한 이슈와 다른 모양·색으로 보여준다)
 */
enum class ItemState { OPEN, DRAFT, MERGED, CLOSED, NOT_PLANNED, NONE }

/**
 * 한 달 동안 GitHub 에서 한 일. GitHub 프로필의 'Contribution activity' 와 같은 내용으로,
 * 한 달 화면에서 고른 날(고르지 않았으면 그 달 전체)에 무엇을 했는지 보여준다.
 * 앱의 권한(공개 정보만 읽기)으로는 비공개 저장소의 기여는 어디에 무엇을 했는지 알 수 없고 수만 센다 (restricted)
 */
data class MonthActivity(
    val login: String,
    val month: YearMonth,
    val commits: List<CommitDay>,
    val pullRequests: List<ActivityItem>,
    val issues: List<ActivityItem>,
    val reviews: List<ActivityItem>,
    val repositories: List<ActivityItem>,
    /** 그 달에 볼 수 없는 저장소(비공개)에서 한 기여 수 */
    val restricted: Int,
    /** 받을 때 잔디 달력에 있던 그 달의 날짜별 기여 수 (1일부터). 달력이 바뀌었으면 다시 받는다 */
    val calendar: List<Int>,
    val fetchedAt: Long,
) {
    /** 받을 때 잔디 달력에 있던 from~to 의 기여 수. 지금 달력의 수와 다르면 그사이 바뀐 기여가 이 목록에는 아직 없다 */
    fun calendarCount(from: LocalDate, to: LocalDate): Int =
        calendar.filterIndexed { i, _ -> month.atDay(i + 1).let { !it.isBefore(from) && !it.isAfter(to) } }.sum()

    /**
     * from~to (하루면 같은 날) 동안 한 일.
     * 잔디 달력의 기여 수에서 목록에 없는 만큼은 '그 밖의 기여'(대개 비공개 저장소)로 센다.
     * 지금 달력이 아니라 이 목록과 함께 있던 달력(calendar)으로 센다: 그 뒤에 생겨 아직 받지 못한 기여는 비공개 기여가 아니다
     */
    fun summary(from: LocalDate, to: LocalDate): ActivitySummary {
        fun ActivityItem.inRange() = !date.isBefore(from) && !date.isAfter(to)
        val commits = this.commits.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }
            .groupBy { it.repo }
            .map { (repo, days) -> RepoCommits(repo, days.sumOf { it.count }, commitsUrl(repo, from, to)) }
            .sortedWith(compareByDescending<RepoCommits> { it.count }.thenBy { it.repo.nameWithOwner.lowercase() })
        val newestFirst = compareByDescending<ActivityItem> { it.time }
        val prs = pullRequests.filter { it.inRange() }.sortedWith(newestFirst)
        val issues = issues.filter { it.inRange() }.sortedWith(newestFirst)
        val reviews = reviews.filter { it.inRange() }.sortedWith(newestFirst)
        val repos = repositories.filter { it.inRange() }.sortedWith(newestFirst)
        val listed = commits.sumOf { it.count } + prs.size + issues.size + reviews.size + repos.size
        return ActivitySummary(
            commits, prs, issues, reviews, repos,
            other = (calendarCount(from, to) - listed).coerceAtLeast(0),
            otherIsPrivate = restricted > 0,
        )
    }

    /** GitHub 의 그 저장소 커밋 목록에서 이 기간에 내가 한 커밋만 */
    private fun commitsUrl(repo: Repo, from: LocalDate, to: LocalDate) =
        "${repo.url}/commits?author=$login&since=$from&until=$to"

    /** 잔디 달력이 받을 때와 같은지 (다르면 그사이 기여가 생기거나 바뀌었으니 다시 받는다) */
    fun matches(data: ContributionData): Boolean = calendar == data.monthCounts(month)

    fun toJson(): String = JSONObject().apply {
        put("format", FORMAT)
        put("login", login)
        put("month", month.toString())
        put("restricted", restricted)
        put("fetchedAt", fetchedAt)
        put("calendar", JSONArray(calendar))
        put("commits", JSONArray().apply {
            commits.forEach { put(JSONArray().put(it.date.toString()).put(it.repo.nameWithOwner).put(it.repo.url).put(it.count)) }
        })
        put("pullRequests", itemsJson(pullRequests))
        put("issues", itemsJson(issues))
        put("reviews", itemsJson(reviews))
        put("repositories", itemsJson(repositories))
    }.toString()

    companion object {
        /**
         * 저장 형식. 받아 오는 내용이 바뀌면 올린다: 형식이 다른 저장본은 읽지 않아 새로 받는다
         * (지난달처럼 잔디 달력이 더는 바뀌지 않는 달도). 2: 이슈를 닫은 까닭(NOT_PLANNED)
         */
        private const val FORMAT = 2

        private fun itemsJson(items: List<ActivityItem>) = JSONArray().apply {
            items.forEach {
                put(
                    JSONArray().put(it.date.toString()).put(it.time).put(it.repo.nameWithOwner).put(it.repo.url)
                        .put(it.number).put(it.title).put(it.state.name).put(it.url),
                )
            }
        }

        private fun itemsFrom(arr: JSONArray) = (0 until arr.length()).map {
            val a = arr.getJSONArray(it)
            ActivityItem(
                date = LocalDate.parse(a.getString(0)),
                time = a.getLong(1),
                repo = Repo(a.getString(2), a.getString(3)),
                number = a.getInt(4),
                title = a.getString(5),
                state = runCatching { ItemState.valueOf(a.getString(6)) }.getOrDefault(ItemState.NONE),
                url = a.getString(7),
            )
        }

        fun fromJson(json: String): MonthActivity {
            val o = JSONObject(json)
            require(o.optInt("format") == FORMAT) { "저장 형식이 다름" }
            val commits = o.getJSONArray("commits").let { arr ->
                (0 until arr.length()).map {
                    val a = arr.getJSONArray(it)
                    CommitDay(LocalDate.parse(a.getString(0)), Repo(a.getString(1), a.getString(2)), a.getInt(3))
                }
            }
            val calendar = o.getJSONArray("calendar").let { arr -> (0 until arr.length()).map(arr::getInt) }
            return MonthActivity(
                login = o.getString("login"),
                month = YearMonth.parse(o.getString("month")),
                commits = commits,
                pullRequests = itemsFrom(o.getJSONArray("pullRequests")),
                issues = itemsFrom(o.getJSONArray("issues")),
                reviews = itemsFrom(o.getJSONArray("reviews")),
                repositories = itemsFrom(o.getJSONArray("repositories")),
                restricted = o.getInt("restricted"),
                calendar = calendar,
                fetchedAt = o.getLong("fetchedAt"),
            )
        }
    }
}

/** 한 저장소에 한 커밋 수와, GitHub 에서 그 커밋들을 보는 주소 */
data class RepoCommits(val repo: Repo, val count: Int, val url: String)

/** 하루(또는 한 달 전체) 동안 한 일 */
data class ActivitySummary(
    val commits: List<RepoCommits>,
    val pullRequests: List<ActivityItem>,
    val issues: List<ActivityItem>,
    val reviews: List<ActivityItem>,
    val repositories: List<ActivityItem>,
    /** 목록을 받을 때 잔디 달력에는 있었지만 목록에는 없는 기여 수 */
    val other: Int,
    /** 그 달에 GitHub 가 숨긴 비공개 저장소의 기여가 있었음: other 는 대개 그것 */
    val otherIsPrivate: Boolean,
) {
    val isEmpty: Boolean
        get() = commits.isEmpty() && pullRequests.isEmpty() && issues.isEmpty() && reviews.isEmpty() &&
            repositories.isEmpty() && other == 0

    /**
     * 저장소마다 한 일을 모아 기여가 많은 저장소부터 (같으면 이름순).
     * 한 달 전체를 볼 때 쓴다: 그달에 '어디에' 힘을 썼는지. 무엇을 했는지(PR·이슈 하나하나)는 날짜를 골라서 본다
     */
    fun byRepo(): List<RepoActivity> {
        val repos = LinkedHashSet<Repo>().apply {
            commits.forEach { add(it.repo) }
            (pullRequests + issues + reviews + repositories).forEach { add(it.repo) }
        }
        return repos.map { repo ->
            RepoActivity(
                repo = repo,
                commits = commits.filter { it.repo == repo }.sumOf { it.count },
                pullRequests = pullRequests.count { it.repo == repo },
                issues = issues.count { it.repo == repo },
                reviews = reviews.count { it.repo == repo },
                created = repositories.any { it.repo == repo },
            )
        }.sortedWith(compareByDescending<RepoActivity> { it.total }.thenBy { it.repo.nameWithOwner.lowercase() })
    }
}

/** 한 저장소에서 한 일의 수 (created: 그 기간에 만든 저장소) */
data class RepoActivity(
    val repo: Repo,
    val commits: Int,
    val pullRequests: Int,
    val issues: Int,
    val reviews: Int,
    val created: Boolean,
) {
    /** 잔디 달력에 세는 기여 수: 커밋·PR·이슈·리뷰 하나하나와 저장소를 만든 것 */
    val total: Int get() = commits + pullRequests + issues + reviews + if (created) 1 else 0
}

/** 그 달의 날짜별 기여 수 (1일부터, 기록이 없는 날은 0) */
fun ContributionData.monthCounts(month: YearMonth): List<Int> =
    (1..month.lengthOfMonth()).map { byDate[month.atDay(it)]?.count ?: 0 }

/**
 * 한 달 화면에서 '한 일'을 보여줄 기간: 고른 날, 고르지 않았으면 그 달 중 잔디 달력에 있는 날들.
 * 기록이 시작되는 1년 전 그달은 중간(1년 전 주의 일요일)부터라 그 앞의 날은 달력에 칸이 없으니 넣지 않는다.
 * 그 날들의 한 일까지 넣으면 달력에 없는 날의 항목이 목록에 나오고, 비공개 기여 수는 그만큼 적게 센다
 */
fun ContributionData.activityRange(month: YearMonth, selected: LocalDate?, today: LocalDate): ClosedRange<LocalDate> {
    if (selected != null) return selected..selected
    val from = maxOf(month.atDay(1), firstDate ?: month.atDay(1))
    val to = minOf(month.atEndOfMonth(), today, lastDate ?: today)
    return from..to
}

/** 한 달 동안 한 일을 GitHub GraphQL API 로 받는다 */
object ActivityApi {

    private val QUERY = """
        query(${'$'}from: DateTime!, ${'$'}to: DateTime!) {
          viewer {
            login
            contributionsCollection(from: ${'$'}from, to: ${'$'}to) {
              restrictedContributionsCount
              commitContributionsByRepository(maxRepositories: 100) {
                repository { nameWithOwner url }
                contributions(first: 31) { nodes { occurredAt commitCount } }
              }
              pullRequestContributions(first: 100) {
                nodes { occurredAt pullRequest { number title state isDraft url repository { nameWithOwner url } } }
              }
              issueContributions(first: 100) {
                nodes { occurredAt issue { number title state stateReason url repository { nameWithOwner url } } }
              }
              pullRequestReviewContributions(first: 100) {
                nodes { occurredAt pullRequest { number title state isDraft url repository { nameWithOwner url } } }
              }
              repositoryContributions(first: 100) {
                nodes { occurredAt repository { nameWithOwner url } }
              }
            }
          }
        }
    """

    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")

    /** 이슈를 해결하지 않고 닫은 까닭 */
    private val NOT_PLANNED_REASONS = setOf("NOT_PLANNED", "DUPLICATE")

    /** 그 달의 첫 순간부터 마지막 순간까지 (휴대폰의 시간대로: 잔디 달력의 날짜와 맞춘다) */
    fun requestBody(month: YearMonth, zone: ZoneId): String {
        val from = month.atDay(1).atStartOfDay(zone)
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).minusSeconds(1)
        return JSONObject()
            .put("query", QUERY)
            .put("variables", JSONObject().put("from", from.format(TIME)).put("to", to.format(TIME)))
            .toString()
    }

    /**
     * 토큰을 확인(필요하면 갱신)해서 받는다. 401 이면 토큰을 갱신해 한 번 더.
     * 그래도 안 되면 오류만 낸다: 로그아웃은 동기화가 맡는다 (Sync)
     */
    fun fetch(context: Context, store: Store, month: YearMonth, calendar: List<Int>): MonthActivity {
        val zone = ZoneId.systemDefault()
        val body = requestBody(month, zone)
        fun fetchWith(t: TokenManager.Result): MonthActivity = when (t) {
            is TokenManager.Result.Ok -> parse(GitHubClient.graphql(t.token, body), month, zone, calendar, System.currentTimeMillis())
            is TokenManager.Result.NeedLogin ->
                throw GitHubClient.FetchException(t.reason, GitHubClient.FetchException.Kind.UNAUTHORIZED, unauthorized = true)
        }
        val first = TokenManager.token(context, store)
        return try {
            fetchWith(first)
        } catch (e: GitHubClient.FetchException) {
            if (!e.unauthorized || first !is TokenManager.Result.Ok) throw e
            fetchWith(TokenManager.token(context, store, rejected = first.token))
        }
    }

    /**
     * 커밋은 GitHub 가 날짜로만 묶어 미국 태평양 시각 자정(07:00Z/08:00Z)으로 주므로 UTC 날짜가 그 날이다.
     * PR·이슈·리뷰·새 저장소는 실제 시각이라 휴대폰 시간대로 날짜를 정한다 (잔디 달력과 같은 날로 묶인다).
     * 비공개 저장소처럼 볼 수 없는 기록은 내용이 비어 오므로 건너뛴다 (그만큼은 '그 밖의 기여'로 센다)
     */
    internal fun parse(json: String, month: YearMonth, zone: ZoneId, calendar: List<Int>, now: Long): MonthActivity {
        val res = JSONObject(json)
        res.optJSONArray("errors")?.let { errs ->
            throw GitHubClient.FetchException(
                errs.optJSONObject(0)?.optString("message") ?: "GraphQL 오류", GitHubClient.FetchException.Kind.GRAPHQL,
            )
        }
        val viewer = res.optJSONObject("data")?.optJSONObject("viewer")
            ?: throw GitHubClient.FetchException("GitHub 계정 정보를 받지 못했습니다", GitHubClient.FetchException.Kind.NO_VIEWER)
        val cc = viewer.getJSONObject("contributionsCollection")

        fun instant(s: String): Instant = OffsetDateTime.parse(s).toInstant()
        fun repo(o: JSONObject?): Repo? = o?.let { r ->
            val name = r.optString("nameWithOwner").takeIf { it.isNotEmpty() } ?: return null
            Repo(name, r.optString("url").takeIf { it.startsWith("https://") } ?: "https://github.com/$name")
        }
        fun nodes(key: String): List<JSONObject> {
            val arr = cc.optJSONObject(key)?.optJSONArray("nodes") ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
        }

        val commits = buildList {
            val byRepo = cc.optJSONArray("commitContributionsByRepository") ?: JSONArray()
            for (i in 0 until byRepo.length()) {
                val entry = byRepo.optJSONObject(i) ?: continue
                val r = repo(entry.optJSONObject("repository")) ?: continue
                val days = entry.optJSONObject("contributions")?.optJSONArray("nodes") ?: continue
                for (j in 0 until days.length()) {
                    val d = days.optJSONObject(j) ?: continue
                    val count = d.optInt("commitCount")
                    if (count <= 0) continue
                    add(CommitDay(instant(d.getString("occurredAt")).atOffset(ZoneOffset.UTC).toLocalDate(), r, count))
                }
            }
        }

        /** PR·이슈 한 건 (리뷰는 리뷰한 PR) */
        fun item(node: JSONObject, key: String): ActivityItem? {
            val o = node.optJSONObject(key) ?: return null
            val r = repo(o.optJSONObject("repository")) ?: return null
            val at = instant(node.getString("occurredAt"))
            val state = when (o.optString("state")) {
                "MERGED" -> ItemState.MERGED
                // stateReason 은 이슈에만 있다 (PR 은 빈 값이라 CLOSED)
                "CLOSED" -> if (o.optString("stateReason") in NOT_PLANNED_REASONS) ItemState.NOT_PLANNED else ItemState.CLOSED
                "OPEN" -> if (o.optBoolean("isDraft")) ItemState.DRAFT else ItemState.OPEN
                else -> ItemState.NONE
            }
            return ActivityItem(
                date = at.atZone(zone).toLocalDate(), time = at.toEpochMilli(), repo = r,
                number = o.optInt("number"), title = o.optString("title"), state = state,
                url = o.optString("url").takeIf { it.startsWith("https://") } ?: r.url,
            )
        }

        val repositories = nodes("repositoryContributions").mapNotNull { node ->
            val r = repo(node.optJSONObject("repository")) ?: return@mapNotNull null
            val at = instant(node.getString("occurredAt"))
            ActivityItem(at.atZone(zone).toLocalDate(), at.toEpochMilli(), r, 0, r.nameWithOwner, ItemState.NONE, r.url)
        }

        return MonthActivity(
            login = viewer.getString("login"),
            month = month,
            commits = commits,
            pullRequests = nodes("pullRequestContributions").mapNotNull { item(it, "pullRequest") },
            issues = nodes("issueContributions").mapNotNull { item(it, "issue") },
            reviews = nodes("pullRequestReviewContributions").mapNotNull { item(it, "pullRequest") },
            repositories = repositories,
            restricted = cc.optInt("restrictedContributionsCount"),
            calendar = calendar,
            fetchedAt = now,
        )
    }
}
