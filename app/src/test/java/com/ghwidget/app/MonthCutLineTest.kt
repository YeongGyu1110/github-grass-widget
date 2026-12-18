package com.ghwidget.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import androidx.core.view.drawToBitmap
import com.ghwidget.app.data.CommitDay
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.MonthActivity
import com.ghwidget.app.data.Repo
import com.ghwidget.app.data.monthCounts
import com.ghwidget.app.ui.ActivityState
import com.ghwidget.app.ui.MonthScreen
import com.ghwidget.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * 한 달 화면에서 내용이 잘리는 자리의 경계선 (달을 넘기는 버튼 바로 위).
 * 선은 달마다의 화면에 붙어 달력과 함께 넘어가고, 멈춘 뒤에 혼자 나타나거나 사라지지 않는다
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-w384dp-h832dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MonthCutLineTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.now()
    private val month = YearMonth.now()
    private val prev = month.minusMonths(1)
    private val data = ContributionData(
        "octocat", (0L until 371L).map { ContributionDay(today.minusDays(370 - it), 10, 3) }, 3710, System.currentTimeMillis(),
    )

    private var activity by mutableStateOf(emptyMap<YearMonth, ActivityState>())
    private var restedOn: YearMonth? = null

    /** 저장소 repos 곳에서 커밋한 달: 9곳이면 화면 밖까지 이어지고, 1곳이면 한 화면에 다 들어온다 */
    private fun loaded(m: YearMonth, repos: Int) = ActivityState(
        MonthActivity(
            login = "octocat", month = m,
            commits = (1..repos).map { CommitDay(m.atDay(1), Repo("octocat/repo-$it", "https://github.com/octocat/repo-$it"), 1) },
            pullRequests = emptyList(), issues = emptyList(), reviews = emptyList(), repositories = emptyList(),
            restricted = 0, notConnected = false, calendar = data.monthCounts(m), fetchedAt = System.currentTimeMillis(),
        ),
    )

    private fun show(selected: LocalDate? = null, vararg activities: Pair<YearMonth, ActivityState>) {
        activity = mapOf(*activities)
        compose.setContent {
            AppTheme(darkTheme = true) { MonthScreen(data, month, selected, {}, { restedOn = it }, {}, activity) }
        }
        compose.waitForIdle()
    }

    private val prevButton: SemanticsNodeInteraction get() = compose.onNode(hasClickAction() and (hasText("${prev.monthValue}월") or hasAnyDescendant(hasText("${prev.monthValue}월"))))

    private val lineY by lazy {
        // 버튼 위 여백(12dp)의 바로 위 1dp
        (prevButton.fetchSemanticsNode().boundsInRoot.top - compose.density.density * 12.5f).toInt()
    }

    /** 화면의 왼쪽 끝과 오른쪽 끝에 선이 있는지 (넘기는 동안 왼쪽은 들어오는 앞 달, 오른쪽은 떠나는 달) */
    private fun line(): Pair<Boolean, Boolean> {
        val y = lineY
        val bmp = compose.activity.window.decorView.drawToBitmap()
        val background = bmp.getPixel(3, y + 8)
        return (bmp.getPixel(3, y) != background) to (bmp.getPixel(bmp.width - 4, y) != background)
    }

    /** 앞 달로 넘기는 동안과 멈춘 뒤 0.5초까지 프레임마다 (멈췄는지, 선) */
    private fun turnToPrev(): List<Pair<Boolean, Pair<Boolean, Boolean>>> {
        line()
        compose.mainClock.autoAdvance = false
        prevButton.performClick()
        return List(60) {
            compose.mainClock.advanceTimeByFrame()
            (restedOn == prev) to line()
        }.also { frames ->
            assertFalse(frames.first().first)
            assertTrue(frames.last().first)
        }
    }

    @Test fun staysBetweenLongMonths() {
        show(null, month to loaded(month, 9), prev to loaded(prev, 9))
        turnToPrev().forEach { (_, line) -> assertEquals(true to true, line) }
    }

    /** 긴 달에서 짧은 달로: 떠나는 달의 선은 그 달과 함께 나가고, 멈춘 뒤에는 바뀌지 않는다 */
    @Test fun leavesWithTheMonth() {
        show(null, month to loaded(month, 9), prev to loaded(prev, 1))
        assertEquals(true to true, line())
        val frames = turnToPrev()
        assertTrue(frames.any { (rested, line) -> !rested && line == (false to true) })
        frames.filter { it.first }.forEach { (_, line) -> assertEquals(false to false, line) }
    }

    /** 짧은 달에서 긴 달로: 선이 들어오는 달과 함께 들어온다 */
    @Test fun arrivesWithTheMonth() {
        show(null, month to loaded(month, 1), prev to loaded(prev, 9))
        assertEquals(false to false, line())
        val frames = turnToPrev()
        assertTrue(frames.any { (rested, line) -> !rested && line == (true to false) })
        frames.filter { it.first }.forEach { (_, line) -> assertEquals(true to true, line) }
    }

    /** 처음 보는 달은 받아 온 목록이 나타나는 그 프레임에 선도 나타난다 */
    @Test fun appearsWithTheList() {
        show(null, month to loaded(month, 9), prev to ActivityState(loading = true))
        turnToPrev().filter { it.first }.forEach { (_, line) -> assertEquals(false to false, line) }
        compose.runOnUiThread { activity = activity + (prev to loaded(prev, 9)) }
        while (compose.onAllNodes(hasText("repo-1")).fetchSemanticsNodes().size < 2) {
            assertEquals(false to false, line())
            compose.mainClock.advanceTimeByFrame()
        }
        assertEquals(true to true, line())
    }

    /** 끝까지 내리면 선이 없다 */
    @Test fun goesAtTheEnd() {
        show(null, month to loaded(month, 9))
        assertEquals(true to true, line())
        compose.onNodeWithText("repo-9").performScrollTo()
        compose.onNode(hasScrollAction() and hasAnyDescendant(hasText("repo-9")) and hasVerticalScroll())
            .fetchSemanticsNode().let { n -> compose.runOnUiThread { n.config[SemanticsActions.ScrollBy].action!!(0f, 10_000f) } }
        compose.waitForIdle()
        assertEquals(false to false, line())
    }

    private fun hasVerticalScroll() = SemanticsMatcher("scrolls vertically") {
        it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
    }

    /** 고른 날의 목록이 다 보이면, 달력을 접을 수 있게 늘린 빈 자리가 밑에 남아 있어도 선이 없다 */
    @Test fun ignoresTheRoomForFolding() {
        show(month.atDay(1), month to loaded(month, 1))
        val page = compose.onNode(hasVerticalScroll() and hasAnyDescendant(hasText("repo-1"))).fetchSemanticsNode()
        assertTrue(page.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f)
        assertEquals(false to false, line())
    }
}
