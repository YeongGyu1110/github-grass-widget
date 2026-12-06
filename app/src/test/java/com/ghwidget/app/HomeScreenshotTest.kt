package com.ghwidget.app

import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.semantics.getOrNull
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.ContributionDay
import com.ghwidget.app.data.GitHubAuth
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.Settings
import com.ghwidget.app.data.WidgetStyle
import com.ghwidget.app.ui.Account
import com.ghwidget.app.ui.HomeActions
import com.ghwidget.app.ui.MainScreen
import com.ghwidget.app.ui.HomeState
import com.ghwidget.app.ui.WidgetSettingsScreen
import com.ghwidget.app.ui.theme.AppTheme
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

    private fun shoot(name: String, dark: Boolean, state: HomeState, inSettings: Boolean = false) {
        compose.setContent {
            AppTheme(darkTheme = dark) { MainScreen(state, HomeActions(), startInSettings = inSettings) }
        }
        capture(name)
    }

    /** 홈 화면에서 위젯을 길게 눌러 여는 위젯 설정 (위젯 크기 widthDp x heightDp) */
    private fun shootWidgetSettings(name: String, dark: Boolean, style: WidgetStyle = WidgetStyle(), widthDp: Float = 340f, heightDp: Float = 160f) {
        compose.setContent {
            AppTheme(darkTheme = dark) { WidgetSettingsScreen(style, sampleData(), widthDp, heightDp, {}, {}) }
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

    @Test fun signedInLight() = shoot("signed_in_light", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()))

    @Test fun signedInDark() = shoot("signed_in_dark", true,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()))

    @Test fun signedOutLight() = shoot("signed_out_light", false, base)

    @Test fun pendingDark() = shoot("pending_dark", true,
        base.copy(account = Account.Pending(GitHubAuth.DeviceCode("dc", "6AEC-C38C", "https://github.com/login/device", 5, Long.MAX_VALUE))))

    @Test fun errorLight() = shoot("error_light", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData(), error = "GitHub 서버 오류 (HTTP 502)"))

    /** 위젯이 이미 홈 화면에 있으면 위젯 이야기가 하나도 없다 */
    @Test fun signedInWidgetPlaced() = shoot("signed_in_widget_placed", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData(), widgetPlaced = true))

    @Test fun widgetSettingsLight() = shootWidgetSettings("widget_settings_light", false)

    @Test fun widgetSettingsDark() = shootWidgetSettings("widget_settings_dark", true,
        WidgetStyle(palette = PaletteId.BLUE, bgOpacity = 70))

    /** 작은 위젯(2x1)은 실제 크기 그대로, 큰 위젯(4x4)은 미리보기 높이에 맞춰 줄인다 */
    @Test fun widgetSettingsSmall() = shootWidgetSettings("widget_settings_2x1", false, widthDp = 170f, heightDp = 80f)

    @Test fun widgetSettingsTall() = shootWidgetSettings("widget_settings_4x4", false, widthDp = 340f, heightDp = 340f)

    @Test fun settingsTabLight() = shoot("settings_light", false,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()), inSettings = true)

    @Test fun settingsTabDark() = shoot("settings_dark", true,
        base.copy(account = Account.SignedIn("octocat"), data = sampleData()), inSettings = true)

    @Test fun settingsReminderLight() = shoot("settings_reminder_light", false,
        base.copy(
            account = Account.SignedIn("octocat"), data = sampleData(),
            settings = Settings(reminderEnabled = true, reminderStartHour = 21, reminderIntervalMin = 30),
            reminderNextAt = System.currentTimeMillis() + 3_600_000L,
        ),
        inSettings = true,
    )

    private val signedIn get() = base.copy(account = Account.SignedIn("octocat"), data = sampleData())

    /** 잔디 알림을 켰는데 알림 권한이 꺼져 있으면 안내와 설정 열기 버튼 */
    @Test fun settingsNotificationsOff() = shoot("settings_notifications_off", false,
        signedIn.copy(settings = Settings(reminderEnabled = true), notificationsAllowed = false), inSettings = true)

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
    fun settingsReminderEnglish() = shoot("en_settings_reminder_light", false,
        base.copy(
            account = Account.SignedIn("octocat"), data = sampleData(),
            settings = Settings(reminderEnabled = true, reminderStartHour = 21, reminderIntervalMin = 30),
            reminderNextAt = System.currentTimeMillis() + 3_600_000L,
        ),
        inSettings = true,
    )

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

    /** 1년 달력에서 이번 달 1일을 누른 화면: 고른 칸 테두리와 위의 요약 줄 */
    @Test fun yearCalendarSelected() {
        compose.setContent {
            AppTheme(darkTheme = false) { MainScreen(signedIn.copy(widgetPlaced = true), HomeActions()) }
        }
        val month = YearMonth.now()
        val label = month.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMM")))
        val col = (month.atDay(1).dayOfWeek.value - WeekFields.of(Locale.getDefault()).firstDayOfWeek.value + 7) % 7
        compose.onNode(SemanticsMatcher("month $label") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.startsWith("$label,") == true
        }).performTouchInput {
            // 달 블록 아래쪽이 6주 높이의 달력: 1일 칸의 가운데를 누른다
            val gap = 2.dp.toPx()
            val cell = (width - gap * 6) / 7
            click(Offset(col * (cell + gap) + cell / 2, height - (cell * 6 + gap * 5) + cell / 2))
        }
        compose.onNodeWithText("칸을 누르면 그날 기여 수가 보여요").assertDoesNotExist()
        capture("year_calendar_selected")
    }
}
