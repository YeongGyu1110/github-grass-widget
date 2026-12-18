package com.ghwidget.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.ghwidget.app.data.CommitDay
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.MonthActivity
import com.ghwidget.app.data.Repo
import com.ghwidget.app.data.monthCounts
import com.ghwidget.app.ui.ActivityState
import com.ghwidget.app.ui.GITHUB_INSTALLATIONS_URL
import com.ghwidget.app.ui.MonthScreen
import com.ghwidget.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * 동기화로 잔디 달력에 새 기여가 생겼는데 그 달의 '한 일'은 아직 예전에 받아 둔 것일 때.
 * 아직 받지 못한 기여를 비공개 저장소의 기여로 적지 않는다
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-w384dp-h832dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonthActivityTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private val month = YearMonth.now()
    private val hello = Repo("octocat/hello-world", "https://github.com/octocat/hello-world")

    /** 오늘만 count 회 기여한 달력 */
    private fun calendar(count: Int) = ContributionData(
        "octocat",
        (0L until 371L).map { today.minusDays(370 - it) }.map { if (it == today) ContributionDay(it, count, 1) else ContributionDay(it, 0, 0) },
        count, System.currentTimeMillis(),
    )

    /** 달력이 data 일 때 받은 한 일: 오늘 hello-world 에 커밋 commits 회. 그 달에 비공개 저장소의 기여도 있었다 */
    private fun fetched(data: ContributionData, commits: Int) = MonthActivity(
        login = "octocat", month = month,
        commits = if (commits > 0) listOf(CommitDay(today, hello, commits)) else emptyList(),
        pullRequests = emptyList(), issues = emptyList(), reviews = emptyList(), repositories = emptyList(),
        restricted = 1, notConnected = false, calendar = data.monthCounts(month), fetchedAt = System.currentTimeMillis(),
    )

    private var state by mutableStateOf(ActivityState())

    private var opened: String? = null

    private fun show(data: ContributionData, initial: ActivityState, selected: LocalDate? = today) {
        state = initial
        compose.setContent {
            AppTheme(darkTheme = false) {
                MonthScreen(data, month, selected, {}, {}, {}, mapOf(month to state), onOpenUrl = { opened = it })
            }
        }
        compose.waitForIdle()
    }

    private fun assertShown(id: Int, shown: Boolean) =
        compose.onAllNodesWithText(compose.activity.getString(id)).assertCountEquals(if (shown) 1 else 0)

    /** 받아 둔 뒤로 공개 저장소에 커밋 3회를 더 했다: 받는 동안에는 '불러오는 중', 받으면 목록에 */
    @Test fun newContributionsAreNotPrivateWhileLoading() {
        val before = calendar(2)
        val after = calendar(5)
        show(after, ActivityState(fetched(before, commits = 2), loading = true))
        compose.onAllNodesWithText("hello-world").assertCountEquals(1)
        assertShown(R.string.activity_private, false)
        assertShown(R.string.activity_other, false)
        assertShown(R.string.activity_loading, true)

        compose.runOnUiThread { state = ActivityState(fetched(after, commits = 5)) }
        compose.waitForIdle()
        compose.onAllNodesWithText("hello-world").assertCountEquals(1)
        assertShown(R.string.activity_private, false)
        assertShown(R.string.activity_loading, false)
    }

    /** 그날 첫 기여: 받아 둔 것에는 그날 한 일이 없어도 빈 화면이 아니라 '불러오는 중' */
    @Test fun firstContributionOfTheDayShowsLoading() {
        show(calendar(3), ActivityState(fetched(calendar(0), commits = 0), loading = true))
        assertShown(R.string.activity_private, false)
        assertShown(R.string.activity_loading, true)
    }

    /** 고르지 않은 그 달 전체도 같다 */
    @Test fun wholeMonthIsNotPrivateWhileLoading() {
        show(calendar(5), ActivityState(fetched(calendar(2), commits = 2), loading = true), selected = null)
        compose.onAllNodesWithText("hello-world").assertCountEquals(1)
        assertShown(R.string.activity_private, false)
        assertShown(R.string.activity_loading, true)
    }

    /** 새로 받지 못했으면 비공개라고 적지 않고, 받지 못했다고 알리고 다시 시도하게 한다 */
    @Test fun newContributionsAreNotPrivateWhenLoadingFailed() {
        show(calendar(5), ActivityState(fetched(calendar(2), commits = 2), error = "인터넷에 연결되어 있지 않아요"))
        compose.onAllNodesWithText("hello-world").assertCountEquals(1)
        assertShown(R.string.activity_private, false)
        assertShown(R.string.activity_failed, true)
        assertShown(R.string.try_again, true)
    }

    /** 정말 비공개인 기여(받을 때의 달력에는 있고 목록에는 없는 것)는 새로 받는 동안에도 그대로 보인다 */
    @Test fun privateContributionsStayWhileLoading() {
        val data = calendar(3)
        show(data, ActivityState(fetched(data, commits = 2), loading = true))
        assertShown(R.string.activity_private, true)
        assertShown(R.string.activity_loading, false)
    }

    /** 내용을 본 비공개 저장소는 이름과 자물쇠로. 남은 수가 없으면 '비공개 저장소 N회' 줄은 없다 */
    @Test fun visiblePrivateRepositoriesAreListedWithALock() {
        val data = calendar(2)
        val a = fetched(data, commits = 2).let { a -> a.copy(commits = a.commits.map { it.copy(repo = hello.copy(isPrivate = true)) }) }
        show(data, ActivityState(a))
        compose.onAllNodesWithText("hello-world").assertCountEquals(1)
        compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.repo_private)).assertCountEquals(1)
        assertShown(R.string.activity_private, false)
    }

    /** 연결한 비공개 저장소가 없으면 그 줄에서 바로 연결하러 갈 수 있다 */
    @Test fun notConnectedRowOpensTheInstallationPage() {
        val data = calendar(3)
        show(data, ActivityState(fetched(data, commits = 2).copy(notConnected = true)))
        compose.onNodeWithText(compose.activity.getString(R.string.activity_private_connect)).performScrollTo().performClick()
        assertEquals(GITHUB_INSTALLATIONS_URL, opened)
    }
}
