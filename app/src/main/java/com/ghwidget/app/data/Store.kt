package com.ghwidget.app.data

import android.content.Context
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.ghwidget.app.R
import java.io.File
import java.time.YearMonth

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class PaletteId(@StringRes val label: Int) {
    GREEN(R.string.palette_green), BLUE(R.string.palette_blue), PURPLE(R.string.palette_purple), ORANGE(R.string.palette_orange)
}

/**
 * 앱 설정 (잔디 알림).
 * 앱 화면은 휴대폰의 라이트/다크와 언어를 따르고, 색은 GitHub 초록으로 고정이라 따로 고르지 않는다.
 * 자동 새로고침 간격은 고르지 않고 Refresh.PERIODIC_HOURS 로 고정
 */
data class Settings(
    /** 늦은 시간까지 오늘 기여가 없으면 알림 */
    val reminderEnabled: Boolean = false,
    /** 첫 알림 시각 (시) */
    val reminderStartHour: Int = 21,
    /** 알림 간격 (분): 30 또는 60 */
    val reminderIntervalMin: Int = 60,
)

/**
 * 위젯 하나의 모양. 위젯마다 따로 저장하고, 홈 화면에서 위젯을 길게 눌러 '설정'으로 바꾼다
 * (WidgetConfigActivity).
 */
data class WidgetStyle(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val palette: PaletteId = PaletteId.GREEN,
    /** 배경 불투명도 0~100 */
    val bgOpacity: Int = 100,
    val showHeader: Boolean = true,
    val showMonths: Boolean = true,
)

/**
 * 설정·로그인 정보(SharedPreferences) + 마지막으로 받아온 데이터 캐시(파일).
 * 백업에는 설정(settings)과 위젯 모양(widgets)만 들어간다: 로그인 정보와 받아온 데이터는 넣지 않는다 (xml/backup_rules)
 */
class Store(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    /** 로그인한 계정: 토큰(암호화), 계정 이름, 마지막 오류 등 로그아웃하면 지우는 것 */
    private val account = app.getSharedPreferences("account", Context.MODE_PRIVATE)
    /** 위젯별 모양: "<위젯 id>.<항목>" */
    private val widgetPrefs = app.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    private val cacheFile = File(app.filesDir, "contributions.json")
    /** 한 달 화면의 '한 일' 목록: 달마다 파일 하나 ("2026-12.json") */
    private val activityDir = File(app.filesDir, "activity")

    init {
        // 1.0.2 까지의 사용자 이름 입력 방식에서 남은 값 정리 (평문 토큰 포함)
        if (prefs.contains("username") || prefs.contains("token") || prefs.contains("etag")) {
            prefs.edit { remove("username"); remove("token"); remove("etag"); remove("etagUser") }
        }
        // 1.9.0 까지 있던 설정 (새로고침 간격, 대시보드 색상), 앱 테마
        if (prefs.contains("refreshHours") || prefs.contains("dashboardPalette") || prefs.contains("appTheme")) {
            prefs.edit { remove("refreshHours"); remove("dashboardPalette"); remove("appTheme") }
        }
        // 2.0.0 까지의 로그인: 공개 정보만 읽는 예전 OAuth App 의 토큰이 평문으로 남아 있다. 지우고 다시 로그인하게 한다
        if (OLD_ACCOUNT_KEYS.any(prefs::contains)) {
            val wasSignedIn = prefs.contains("accessToken")
            prefs.edit(commit = true) { OLD_ACCOUNT_KEYS.forEach(::remove) }
            if (wasSignedIn && !signedIn) signOut(notice = app.getString(R.string.sign_in_changed))
        }
        // 진단 기록은 이제 파일에 남기지 않는다 (logcat 만)
        File(app.filesDir, "diagnostics.log").takeIf { it.exists() }?.delete()
    }

    fun settings(): Settings = Settings(
        reminderEnabled = prefs.getBoolean("reminderEnabled", false),
        reminderStartHour = prefs.getInt("reminderStartHour", 21),
        reminderIntervalMin = prefs.getInt("reminderIntervalMin", 60),
    )

    fun save(s: Settings) = prefs.edit {
        putBoolean("reminderEnabled", s.reminderEnabled)
        putInt("reminderStartHour", s.reminderStartHour)
        putInt("reminderIntervalMin", s.reminderIntervalMin)
    }

    // ------------------------------------------------------------ 위젯 모양

    /**
     * 위젯 하나의 모양. 아직 따로 정하지 않은 위젯은 앱에서 모든 위젯의 모양을 함께 고르던 때(2.0.0 전)의 값,
     * 그것도 없으면 기본값. 그때 값은 읽기만 하므로 새로 놓는 위젯도 같은 모양으로 시작한다
     */
    fun widgetStyle(id: Int): WidgetStyle {
        if (!widgetPrefs.contains("$id.palette")) return legacyWidgetStyle()
        return WidgetStyle(
            theme = enumOr(widgetPrefs.getString("$id.theme", null), ThemeMode.SYSTEM),
            palette = enumOr(widgetPrefs.getString("$id.palette", null), PaletteId.GREEN),
            bgOpacity = widgetPrefs.getInt("$id.bgOpacity", 100),
            showHeader = widgetPrefs.getBoolean("$id.showHeader", true),
            showMonths = widgetPrefs.getBoolean("$id.showMonths", true),
        )
    }

    fun saveWidgetStyle(id: Int, s: WidgetStyle) = widgetPrefs.edit {
        putString("$id.theme", s.theme.name)
        putString("$id.palette", s.palette.name)
        putInt("$id.bgOpacity", s.bgOpacity)
        putBoolean("$id.showHeader", s.showHeader)
        putBoolean("$id.showMonths", s.showMonths)
    }

    /** 위젯을 홈 화면에서 지웠을 때 */
    fun deleteWidgetStyle(id: Int) = widgetPrefs.edit {
        widgetPrefs.all.keys.filter { it.startsWith("$id.") }.forEach(::remove)
    }

    /** 백업에서 복원하면 위젯 id 가 바뀐다 */
    fun moveWidgetStyle(from: Int, to: Int) {
        if (!widgetPrefs.contains("$from.palette")) return
        val style = widgetStyle(from)
        deleteWidgetStyle(from)
        saveWidgetStyle(to, style)
    }

    private fun legacyWidgetStyle() = WidgetStyle(
        theme = enumOr(prefs.getString("theme", null), ThemeMode.SYSTEM),
        palette = enumOr(prefs.getString("palette", null), PaletteId.GREEN),
        bgOpacity = prefs.getInt("bgOpacity", 100),
        showHeader = prefs.getBoolean("showHeader", true),
        showMonths = prefs.getBoolean("showMonths", true),
    )

    // ------------------------------------------------------------ 로그인

    /** 로그인한 상태인지. 토큰을 풀지 않고 알 수 있어 화면과 위젯에서는 이것을 쓴다 */
    val signedIn: Boolean get() = account.contains("accessToken")

    /** GitHub 액세스 토큰. 로그아웃 상태이거나 저장한 토큰을 풀 수 없으면 null */
    val accessToken: String? get() = account.getString("accessToken", null)?.let(TokenCipher::decrypt)

    /** access token 갱신용 토큰 */
    val refreshToken: String? get() = account.getString("refreshToken", null)?.let(TokenCipher::decrypt)

    /** access token 만료 시각 (epoch ms). 0 이면 만료 없음/모름 */
    val accessExpiresAt: Long get() = account.getLong("accessExpiresAt", 0L)

    /** refresh token 만료 시각 (epoch ms). 0 이면 모름 */
    val refreshExpiresAt: Long get() = account.getLong("refreshExpiresAt", 0L)

    /** 자동으로 로그아웃된 이유 (로그인 화면에 보여준다). 다시 로그인하면 지워짐 */
    var signOutNotice: String?
        get() = account.getString("signOutNotice", null)
        set(v) = account.edit(commit = true) { putString("signOutNotice", v) }

    /**
     * 갱신한 토큰 묶음 저장. refresh token 은 한 번 쓰면 무효가 되므로
     * 저장이 날아가면 다시 로그인해야 한다 → 디스크에 바로 쓴다(commit).
     */
    fun saveTokens(t: GitHubAuth.TokenSet) = account.edit(commit = true) { putTokens(t) }

    private fun android.content.SharedPreferences.Editor.putTokens(t: GitHubAuth.TokenSet) {
        putString("accessToken", TokenCipher.encrypt(t.accessToken))
        putString("refreshToken", t.refreshToken?.let(TokenCipher::encrypt))
        putLong("accessExpiresAt", t.accessExpiresAt ?: 0L)
        putLong("refreshExpiresAt", t.refreshExpiresAt ?: 0L)
    }

    /** 로그인한 GitHub 계정 이름. 로그인 직후 첫 데이터를 받기 전에는 null */
    var login: String?
        get() = account.getString("login", null)
        set(v) = account.edit { putString("login", v) }

    /** 진행 중인 Device Flow 로그인 (브라우저에 다녀오는 동안 앱이 종료돼도 이어서 확인하려고 저장) */
    var pendingLogin: GitHubAuth.DeviceCode?
        get() = account.getString("pendingLogin", null)?.let { runCatching { GitHubAuth.DeviceCode.fromJson(it) }.getOrNull() }
        set(v) = account.edit { putString("pendingLogin", v?.toJson()) }

    // ------------------------------------------------------------ 프로필 이미지

    /** 받아 둔 프로필 이미지 파일 (없을 수 있음) */
    val avatarFile: File get() = File(app.filesDir, "avatar")

    /** 지금 저장된 프로필 이미지를 받은 주소. 주소가 바뀌었을 때만 다시 받는다 */
    var avatarUrl: String?
        get() = account.getString("avatarUrl", null)
        set(v) = account.edit { putString("avatarUrl", v) }

    fun needsAvatar(url: String): Boolean = url != avatarUrl || !avatarFile.exists()

    fun saveAvatar(url: String, bytes: ByteArray) {
        avatarFile.writeBytes(bytes)
        avatarUrl = url
    }

    private fun clearAvatar() {
        avatarFile.delete()
        account.edit { remove("avatarUrl") }
    }

    fun signIn(tokens: GitHubAuth.TokenSet) {
        cacheFile.delete()
        clearActivity()
        clearAvatar()
        account.edit(commit = true) {
            putTokens(tokens)
            remove("signOutNotice")
            remove("login")
            remove("pendingLogin")
            remove("lastError")
        }
    }

    /** notice: 자동 로그아웃일 때 로그인 화면에 보여줄 이유 (사용자가 직접 로그아웃하면 null) */
    fun signOut(notice: String? = null) {
        cacheFile.delete()
        clearActivity()
        clearAvatar()
        account.edit(commit = true) {
            remove("accessToken")
            remove("refreshToken")
            remove("accessExpiresAt")
            remove("refreshExpiresAt")
            putString("signOutNotice", notice)
            remove("login")
            remove("pendingLogin")
            remove("lastError")
        }
    }

    // ------------------------------------------------------------ 캐시

    /** 로그인한 계정의 캐시만 돌려준다 */
    fun cachedData(): ContributionData? {
        val login = login ?: return null
        val data = runCatching { ContributionData.fromJson(cacheFile.readText()) }.getOrNull() ?: return null
        return data.takeIf { it.username.equals(login, ignoreCase = true) }
    }

    fun saveData(data: ContributionData) {
        cacheFile.writeText(data.toJson())
        account.edit {
            putString("login", data.username)
            remove("lastError")
        }
    }

    /** 로그인한 계정의 그 달 '한 일' (받아 둔 것이 없으면 null) */
    fun cachedActivity(month: YearMonth): MonthActivity? {
        val login = login ?: return null
        val file = File(activityDir, "$month.json").takeIf { it.exists() } ?: return null
        val activity = runCatching { MonthActivity.fromJson(file.readText()) }.getOrNull() ?: return null
        return activity.takeIf { it.login.equals(login, ignoreCase = true) && it.month == month }
    }

    /** 저장하면서 달력에서 벗어난 오래된 달(1년 남짓 전)은 지운다 */
    fun saveActivity(activity: MonthActivity) {
        activityDir.mkdirs()
        File(activityDir, "${activity.month}.json").writeText(activity.toJson())
        val oldest = YearMonth.now().minusMonths(ACTIVITY_MONTHS)
        activityDir.listFiles()?.forEach { f ->
            val m = runCatching { YearMonth.parse(f.nameWithoutExtension) }.getOrNull()
            if (m == null || m.isBefore(oldest)) f.delete()
        }
    }

    private fun clearActivity() {
        activityDir.deleteRecursively()
    }

    var lastError: String?
        get() = account.getString("lastError", null)
        set(v) = account.edit { putString("lastError", v) }

    /** 다음 잔디 알림 확인 시각 (epoch ms), 0 이면 예약 없음 */
    var reminderNextAt: Long
        get() = prefs.getLong("reminderNextAt", 0L)
        set(v) = prefs.edit { putLong("reminderNextAt", v) }

    /** "오늘은 그만"을 누른 날짜 (그날은 더 알리지 않음) */
    var reminderMutedDate: String?
        get() = prefs.getString("reminderMutedDate", null)
        set(v) = prefs.edit { putString("reminderMutedDate", v) }

    /** 위젯을 마지막으로 그린 언어 (언어가 바뀌면 다시 그리기 위해) */
    var widgetLocale: String?
        get() = prefs.getString("widgetLocale", null)
        set(v) = prefs.edit { putString("widgetLocale", v) }

    var lastAttemptAt: Long
        get() = prefs.getLong("lastAttemptAt", 0L)
        set(v) = prefs.edit { putLong("lastAttemptAt", v) }

    private companion object {
        /** 잔디 달력이 보여주는 달 수 (1년 전 그달부터 이번 달까지 13달) */
        const val ACTIVITY_MONTHS = 13L

        /** 2.0.0 까지 로그인 정보를 설정과 함께 두던 때의 이름들 */
        val OLD_ACCOUNT_KEYS = listOf(
            "accessToken", "refreshToken", "accessExpiresAt", "refreshExpiresAt",
            "login", "pendingLogin", "avatarUrl", "lastError", "signOutNotice",
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
