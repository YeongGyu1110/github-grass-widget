package com.ghwidget.app

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.getOrNull
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.core.view.drawToBitmap
import com.ghwidget.app.data.ActivityItem
import com.ghwidget.app.data.CommitDay
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.GitHubAuth
import com.ghwidget.app.data.ItemState
import com.ghwidget.app.data.MonthActivity
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.Repo
import com.ghwidget.app.data.Settings
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.data.WidgetStyle
import com.ghwidget.app.data.monthCounts
import com.ghwidget.app.ui.ActivityState
import com.ghwidget.app.ui.Account
import com.ghwidget.app.ui.HomeActions
import com.ghwidget.app.ui.MainScreen
import com.ghwidget.app.ui.PlacedWidget
import com.ghwidget.app.ui.HomeState
import com.ghwidget.app.ui.LocalSharedElementsEnabled
import com.ghwidget.app.ui.ReminderContent
import com.ghwidget.app.ui.SettingsContent
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.WidgetSettingsScreen
import com.ghwidget.app.ui.theme.AppTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/**
 * 앱 화면을 상태별·테마별로 그려 app/build/screenshots 에 PNG 로 저장한다 (눈으로 확인용).
 * 화면 전체가 한 장에 담기도록 세로로 긴 창에서 그린다.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-w400dp-h1700dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeScreenshotTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val outDir = File("build/screenshots").apply { mkdirs() }

    private fun sampleData(): ContributionData {
        val rnd = Random(7)
        val today = LocalDate.now()
        val days = (0L until 371L).map { i ->
            val level = (rnd.nextInt(9) - 4).coerceIn(0, 4)
            val count = if (i >= 362) 2 else if (level == 0) 0 else level * 3 + rnd.nextInt(3)
            ContributionDay(today.minusDays(370 - i), count, if (i >= 362) maxOf(level, 1) else level)
        }
        return ContributionData("octocat", days, days.sumOf { it.count }, System.currentTimeMillis() - 4 * 60_000)
    }

    private fun shoot(name: String, dark: Boolean, state: HomeState) {
        compose.setContent {
            AppScreen(dark) { MainScreen(state, HomeActions()) }
        }
        capture(name)
    }

    /**
     * 아래에서 올라오는 시트의 내용. 시트는 따로 창(window)으로 떠서 앱 화면 캡처에 담기지 않으므로
     * 시트 안에 들어가는 내용만 같은 여백으로 그린다
     */
    private fun shootSheet(name: String, dark: Boolean, content: @Composable ColumnScope.() -> Unit) {
        compose.setContent {
            AppScreen(dark) {
                Column(
                    Modifier.fillMaxSize().background(AppTheme.colors.background).padding(horizontal = PagePadding, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                    content = content,
                )
            }
        }
        capture(name)
    }

    /**
     * 앱 화면 그대로. 다만 화면 전환에서 달력을 잇는 자리는 그래픽 레이어로 그려져
     * 소프트웨어 캔버스(drawToBitmap)가 그리지 못하므로 끈다
     */
    @Composable
    private fun AppScreen(dark: Boolean, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalSharedElementsEnabled provides false) {
            AppTheme(darkTheme = dark, content = content)
        }
    }

    /** 홈 화면에서 위젯을 길게 눌러 여는 위젯 설정 (위젯 크기 widthDp x heightDp) */
    private fun shootWidgetSettings(name: String, dark: Boolean, style: WidgetStyle = WidgetStyle(), widthDp: Float = 340f, heightDp: Float = 160f) {
        compose.setContent {
            AppTheme(darkTheme = dark) { WidgetSettingsScreen(style, sampleData(), widthDp, heightDp, {}, {}, {}) }
        }
        capture(name)
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        // captureToImage 는 Robolectric 에서 다시 그리기를 기다리다 멈추므로 뷰를 직접 비트맵에 그린다
        val bmp = compose.activity.window.decorView.drawToBitmap()
        File(outDir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val base = HomeState(
        settings = Settings(),
        account = Account.SignedOut,
        data = null,
        error = null,
        refreshing = false,
        versionName = "2.0.0",
    )

    /** 홈 화면에 놓인 위젯 둘: 기본 4x2, 파랑·다크 5x1 */
    private val placed = listOf(
        PlacedWidget(1, WidgetStyle(), 286f, 194f),
        PlacedWidget(2, WidgetStyle(theme = ThemeMode.DARK, palette = PaletteId.BLUE), 366f, 105f),
    )

    @Test fun signedInLight() = shoot("signed_in_light", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()))

    @Test fun signedInDark() = shoot("signed_in_dark", true,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()))

    @Test fun signedOutLight() = shoot("signed_out_light", false, base)

    @Test fun pendingDark() = shoot("pending_dark", true,
        base.copy(account = Account.Pending(GitHubAuth.DeviceCode("dc", "6AEC-C38C", "https://github.com/login/device", 5, Long.MAX_VALUE))))

    @Test fun errorLight() = shoot("error_light", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData(), error = "GitHub 서버 오류 (HTTP 502)"))

    /** 위젯이 이미 홈 화면에 있으면 추가 버튼 대신 위젯마다 그 위젯의 설정으로 가는 줄 */
    @Test fun signedInWidgetPlaced() = shoot("signed_in_widget_placed", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData(), widgets = placed))

    @Test fun widgetSettingsLight() = shootWidgetSettings("widget_settings_light", false)

    @Test fun widgetSettingsDark() = shootWidgetSettings("widget_settings_dark", true,
        WidgetStyle(palette = PaletteId.BLUE, bgOpacity = 70))

    /** 미리보기 바탕: 배경을 다 비운 위젯도 칸과 글자가 보이고, 앱과 다른 테마의 위젯도 테두리가 보인다 */
    @Test fun widgetSettingsTransparentDark() = shootWidgetSettings("widget_settings_transparent_dark", true,
        WidgetStyle(bgOpacity = 0))

    @Test fun widgetSettingsDarkWidgetLight() = shootWidgetSettings("widget_settings_dark_widget_light", false,
        WidgetStyle(theme = ThemeMode.DARK))

    /** 작은 위젯(2x1)은 실제 크기 그대로, 큰 위젯(4x4)은 미리보기 높이에 맞춰 줄인다 */
    @Test fun widgetSettingsSmall() = shootWidgetSettings("widget_settings_2x1", false, widthDp = 170f, heightDp = 80f)

    @Test fun widgetSettingsTall() = shootWidgetSettings("widget_settings_4x4", false, widthDp = 340f, heightDp = 340f)

    private fun showWidgetSettings(changed: Boolean, onCancel: () -> Unit) = compose.setContent {
        AppTheme(darkTheme = false) { WidgetSettingsScreen(WidgetStyle(), sampleData(), 340f, 160f, {}, {}, onCancel, changed = changed) }
    }

    /** 바꾼 게 있으면 뒤로 나갈 때(휴대폰의 뒤로 가기든 왼쪽 위 버튼이든) 한 번 묻고, '버리기'를 눌러야 닫는다 */
    @Test fun widgetSettingsAsksBeforeDiscarding() {
        var cancelled = false
        showWidgetSettings(changed = true) { cancelled = true }
        val title = compose.activity.getString(R.string.discard_changes_title)

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(title).assertExists()
        compose.onNodeWithText(compose.activity.getString(R.string.keep_editing)).performClick()
        compose.onNodeWithText(title).assertDoesNotExist()
        assertFalse(cancelled)

        compose.onNodeWithContentDescription(compose.activity.getString(R.string.back)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.discard)).performClick()
        assertTrue(cancelled)
    }

    /** 바꾼 게 없으면 묻지 않고 바로 닫는다 */
    @Test fun widgetSettingsLeavesWithoutAskingWhenUnchanged() {
        var cancelled = false
        showWidgetSettings(changed = false) { cancelled = true }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.back)).performClick()
        compose.onNodeWithText(compose.activity.getString(R.string.discard_changes_title)).assertDoesNotExist()
        assertTrue(cancelled)
    }

    /** 설정 시트 (톱니바퀴): 계정과 버전 */
    @Test fun settingsSheetLight() = shootSheet("settings_light", false) { SettingsContent(signedIn, HomeActions()) }

    @Test fun settingsSheetDark() = shootSheet("settings_dark", true) { SettingsContent(signedIn, HomeActions()) }

    /** 잔디 알림 시트 (잔디 화면의 알림 줄) */
    @Test fun reminderSheetLight() = shootSheet("reminder_on_light", false) { ReminderContent(reminderOn, HomeActions()) }

    @Test fun reminderSheetOffLight() = shootSheet("reminder_off_light", false) { ReminderContent(signedIn, HomeActions()) }

    private val signedIn get() = base.copy(account = Account.SignedIn("octocat"), data = sampleData())

    private val reminderOn get() = signedIn.copy(
        settings = Settings(reminderEnabled = true, reminderStartHour = 21, reminderIntervalMin = 30),
        reminderNextAt = System.currentTimeMillis() + 3_600_000L,
    )

    /** 잔디 알림을 켰는데 알림 권한이 꺼져 있으면 안내와 설정 열기 버튼 (잔디 화면의 알림 줄도 경고) */
    @Test fun reminderNotificationsOff() = shootSheet("reminder_notifications_off", false) {
        ReminderContent(signedIn.copy(settings = Settings(reminderEnabled = true), notificationsAllowed = false), HomeActions())
    }

    @Test fun dashboardNotificationsOff() = shoot("dashboard_notifications_off", false,
        signedIn.copy(settings = Settings(reminderEnabled = true), notificationsAllowed = false, widgets = placed))

    /** 첫 동기화가 실패하면 스피너 대신 이유와 다시 시도 버튼 */
    @Test fun firstSyncFailedLight() = shoot("first_sync_failed_light", false,
        base.copy(account = Account.SignedIn("octocat"), error = "인터넷에 연결할 수 없어 GitHub에 접속하지 못했어요"))

    /** 인터넷이 없어 새로고침이 연결을 기다리는 중 */
    @Test fun waitingForNetworkLight() = shoot("waiting_for_network_light", false,
        signedIn.copy(waitingForNetwork = true))

    // 영어 기기
    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun signedInLightEnglish() = shoot("en_signed_in_light", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()))

    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun signedOutEnglish() = shoot("en_signed_out_light", false, base)

    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun pendingEnglish() = shoot("en_pending_dark", true,
        base.copy(account = Account.Pending(GitHubAuth.DeviceCode("dc", "6AEC-C38C", "https://github.com/login/device", 5, Long.MAX_VALUE))))

    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun widgetSettingsEnglish() = shootWidgetSettings("en_widget_settings_light", false)

    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun reminderSheetEnglish() = shootSheet("en_reminder_on_light", false) { ReminderContent(reminderOn, HomeActions()) }

    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun todayEmptyEnglish() = shoot("en_today_empty_light", false,
        reminderOn.copy(data = sampleData().let { d -> d.copy(days = d.days.dropLast(1) + d.days.last().copy(count = 0, level = 0)) }))

    @Test fun loadingLight() = shoot("loading_light", false, base.copy(account = Account.SignedIn("octocat"), refreshing = true))

    /** 오늘 아직 기여가 없으면: 오늘 칸은 점선, 자정까지 남은 시간과 다음 잔디 알림 확인 시각 */
    @Test fun todayEmptyLight() = shoot("today_empty_light", false,
        signedIn.copy(
            data = sampleData().let { d -> d.copy(days = d.days.dropLast(1) + d.days.last().copy(count = 0, level = 0)) },
            settings = Settings(reminderEnabled = true),
            reminderNextAt = System.currentTimeMillis() + 3_600_000L,
        ))

    @Test fun todayEmptyDark() = shoot("today_empty_dark", true,
        signedIn.copy(data = sampleData().let { d -> d.copy(days = d.days.dropLast(1) + d.days.last().copy(count = 0, level = 0)) }))

    /**
     * 잔디 화면의 1년 달력에서 달을 눌러 그 달을 크게 연다: 칸마다 날짜와 기여 수, 위에 요약.
     * 뒤로 가면 잔디 화면으로 돌아온다
     */
    private fun shootMonth(name: String, dark: Boolean, month: YearMonth) {
        compose.setContent {
            AppScreen(dark) { MainScreen(signedIn.copy(widgets = placed), HomeActions()) }
        }
        val label = month.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMM")))
        val yearLabel = month.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMM")))
        // 달 블록의 이름(쉼표 앞)은 "12월" 또는 (첫 달·1월) "2026년 1월", "Jan 2026".
        // 달력이 1년 전 그달부터라 "12월"과 "2025년 12월"이 함께 있으니 이름 전체로 맞춘다
        compose.onNode(SemanticsMatcher("month $label") {
            val name = it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.substringBefore(",")
            name == label || name == yearLabel
        }).performClick()
        val title = month.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "yMMMM")))
        compose.onNodeWithText(title).assertExists()
        // 화면이 열리면 앞뒤 달도 미리 만들어 두므로 같은 요약이 달마다 있다 (화면 읽기에는 보이는 달만 나온다)
        assertTrue(compose.onAllNodesWithContentDescription(compose.activity.getString(R.string.month_best), substring = true).fetchSemanticsNodes().isNotEmpty())
        capture(name)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithContentDescription(compose.activity.getString(R.string.settings_title)).assertExists()
    }

    /** 이번 달: 오늘 칸 테두리, 아직 오지 않은 날은 테두리만 */
    @Test fun monthThisLight() = shootMonth("month_this_light", false, YearMonth.now())

    @Test fun monthLastDark() = shootMonth("month_last_dark", true, YearMonth.now().minusMonths(1))

    @Test @Config(qualifiers = "en-w400dp-h1700dp-xhdpi")
    fun monthLastEnglish() = shootMonth("en_month_last_light", false, YearMonth.now().minusMonths(1))

    /**
     * 최근 7일 칸을 눌러 그날이 골라진 한 달 화면을 연다 (back: 며칠 전, 0이면 오늘).
     * 눈에 띄는 테두리는 늘 하나: 오늘을 고르면 고리만, 다른 날을 고르면 오늘 테두리는 흐리게
     */
    private fun shootMonthFromWeek(
        name: String, dark: Boolean, back: Long, state: HomeState = signedIn, then: () -> Unit = {},
    ) {
        compose.setContent {
            AppScreen(dark) { MainScreen(state, HomeActions()) }
        }
        val date = LocalDate.now().minusDays(back)
        val label = if (back == 0L) compose.activity.getString(R.string.today)
        else date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault())
        compose.onNode(SemanticsMatcher("week $label") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.startsWith("$label,") == true
        }).performClick()
        then()
        capture(name)
    }

    @Test fun monthTodaySelectedDark() = shootMonthFromWeek("month_today_selected_dark", true, 0)

    @Test fun monthOtherDaySelectedDark() = shootMonthFromWeek("month_other_selected_dark", true, 1)

    /**
     * 한 달 화면에 그 달의 한 일을 받아 둔 상태. 어제(9회): 저장소 셋(하나는 비공개)에 커밋 5, PR 2, 이슈 1, 볼 수 없는 비공개 저장소 1.
     * activity 를 주면 그 상태로 바꿔 넣는다 (받는 중, 받지 못함)
     */
    private fun withActivity(activity: ((MonthActivity) -> ActivityState)? = null): HomeState {
        val day = LocalDate.now().minusDays(1)
        val month = YearMonth.from(day)
        val data = sampleData().let { d -> d.copy(days = d.days.map { if (it.date == day) it.copy(count = 9, level = 3) else it }) }
        fun at(hour: Int) = day.atTime(hour, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun repo(name: String) = Repo(name, "https://github.com/$name")
        val hello = repo("octocat/hello-world")
        val docs = repo("github/docs")
        val a = MonthActivity(
            login = "octocat",
            month = month,
            commits = listOf(CommitDay(day, hello, 3), CommitDay(day, repo("octocat/secret-garden").copy(isPrivate = true), 1), CommitDay(day, docs, 1)),
            pullRequests = listOf(
                ActivityItem(day, at(15), hello, 42, "휴대폰이 깨어날 때 위젯을 새로 고친다", ItemState.MERGED, "${hello.url}/pull/42"),
                ActivityItem(day, at(11), hello, 41, "다크 모드에서 달력 테두리 색을 맞춘다", ItemState.OPEN, "${hello.url}/pull/41"),
            ),
            issues = listOf(ActivityItem(day, at(9), docs, 1234, "기여 안내 문서의 링크가 깨졌어요", ItemState.CLOSED, "${docs.url}/issues/1234")),
            reviews = emptyList(),
            repositories = emptyList(),
            restricted = 2, notConnected = false,
            calendar = data.monthCounts(month),
            fetchedAt = System.currentTimeMillis(),
        )
        return signedIn.copy(data = data, activity = mapOf(month to (activity?.invoke(a) ?: ActivityState(a))))
    }

    /** 어제를 고르면 달력 아래에 그날 한 일 */
    @Test fun monthActivityDayLight() = shootMonthFromWeek("month_activity_day_light", false, 1, withActivity())

    @Test fun monthActivityDayDark() = shootMonthFromWeek("month_activity_day_dark", true, 1, withActivity())

    /** 고른 날을 한 번 더 누르면 그 달 전체의 한 일 (저장소마다 한 줄) */
    @Test fun monthActivityMonthLight() = shootMonthFromWeek("month_activity_month_light", false, 1, withActivity()) {
        compose.onNode(isSelected() and hasClickAction()).performClick()
    }

    @Test fun monthActivityMonthDark() = shootMonthFromWeek("month_activity_month_dark", true, 1, withActivity()) {
        compose.onNode(isSelected() and hasClickAction()).performClick()
    }

    /** 휴대폰 크기 화면에서 목록 끝까지 내리면 달력이 고른 날의 주 한 줄로 접혀 상단바 밑에 붙는다 */
    @Test @Config(qualifiers = "ko-w360dp-h780dp-xhdpi")
    fun monthActivityPinnedDark() = shootMonthFromWeek("month_activity_pinned_dark", true, 1, withActivity()) {
        compose.onNodeWithText(compose.activity.getString(R.string.activity_private)).performScrollTo()
    }

    @Test @Config(qualifiers = "ko-w360dp-h780dp-xhdpi")
    fun monthActivityPinnedLight() = shootMonthFromWeek("month_activity_pinned_light", false, 1, withActivity()) {
        compose.onNodeWithText(compose.activity.getString(R.string.activity_private)).performScrollTo()
    }

    /** 이 앱에 비공개 저장소를 연결하지 않았으면 수만 적고, 누르면 연결하는 곳으로 */
    @Test fun monthActivityNotConnectedLight() = shootMonthFromWeek("month_activity_not_connected_light", false, 1,
        withActivity { a -> ActivityState(a.copy(commits = a.commits.filter { !it.repo.isPrivate }, notConnected = true)) })

    @Test fun monthActivityLoadingLight() = shootMonthFromWeek("month_activity_loading_light", false, 1,
        withActivity { ActivityState(loading = true) })

    /** 받아 둔 뒤로 어제 커밋 2회가 더 생겨 새로 받는 중: 받아 둔 목록 아래에 불러오는 중 (비공개 저장소는 1회 그대로) */
    @Test fun monthActivityStaleLight() = shootMonthFromWeek("month_activity_stale_light", false, 1,
        withActivity { a ->
            val day = LocalDate.now().minusDays(1).dayOfMonth
            ActivityState(a.copy(commits = a.commits.take(1), calendar = a.calendar.mapIndexed { i, n -> if (i + 1 == day) 7 else n }), loading = true)
        })

    @Test fun monthActivityFailedLight() = shootMonthFromWeek("month_activity_failed_light", false, 1,
        withActivity { ActivityState(error = "인터넷에 연결되어 있지 않아요") })
}
