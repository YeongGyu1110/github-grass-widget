package com.ghwidget.app

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.ghwidget.app.data.ActivityApi
import com.ghwidget.app.data.DiagLog
import com.ghwidget.app.data.GitHubAuth
import com.ghwidget.app.data.Settings
import com.ghwidget.app.data.Store
import com.ghwidget.app.data.TokenManager
import com.ghwidget.app.data.friendlyError
import com.ghwidget.app.data.monthCounts
import com.ghwidget.app.reminder.Reminders
import com.ghwidget.app.ui.Account
import com.ghwidget.app.ui.ActivityState
import com.ghwidget.app.ui.HomeActions
import com.ghwidget.app.ui.MainScreen
import com.ghwidget.app.ui.HomeState
import com.ghwidget.app.ui.PlacedWidget
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.matchSystemBars
import com.ghwidget.app.widget.ContributionWidgetProvider
import com.ghwidget.app.widget.WidgetConfigActivity
import com.ghwidget.app.widget.WidgetUpdater
import com.ghwidget.app.work.Refresh
import com.ghwidget.app.work.Sync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setOnExitAnimationListener { splash ->
            // 로고 없이 배경색만 보이는 실행 화면도 있다 (앱이 아직 메모리에 있을 때 다시 열면 등).
            // 그때 iconView 를 읽으면 NullPointerException 이 나므로 먼저 확인한다
            val icon = runCatching { splash.iconView }.getOrNull()
            // 로고 애니메이션이 아직 진행 중이면 끝까지(최대 0.3초) 보여준 뒤 부드럽게 사라진다.
            // iconAnimationStartMillis 는 epoch 기준 시각이라 currentTimeMillis 와 비교한다
            val remaining = if (icon == null) 0L else runCatching {
                splash.iconAnimationStartMillis + splash.iconAnimationDurationMillis - System.currentTimeMillis()
            }.getOrDefault(0L).coerceIn(0L, 300L)
            // Android 12+ 에서는 로고가 배경과 다른 레이어에 그려져서 따로 함께 사라지게 해야 한다
            icon?.animate()
                ?.alpha(0f)
                ?.scaleX(0.85f)
                ?.scaleY(0.85f)
                ?.setStartDelay(remaining)
                ?.setDuration(200L)
                ?.start()
            splash.view.animate()
                .alpha(0f)
                .setStartDelay(remaining)
                .setDuration(220L)
                .withEndAction { splash.remove() }
                .start()
        }
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        DiagLog.log(this, if (savedInstanceState == null) "앱 화면 열림" else "앱 화면 다시 만들어짐 (언어·다크 모드 변경 등)")
        // 휴대폰 설정에서 이 앱의 언어를 바꾸고 돌아온 경우 위젯 문구도 맞춘다
        WidgetUpdater.updateIfLocaleChanged(this)
        if (savedInstanceState == null) refreshIfFromWidget(intent)
        setContent { MainRoute(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        refreshIfFromWidget(intent)
    }

    /**
     * 위젯을 눌러 열었으면 새로 받아 온다 (앱 아이콘으로 열 때는 받지 않는다).
     * 방금 받은 데이터가 있으면 같은 요청을 또 보내지 않는다
     */
    private fun refreshIfFromWidget(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_FROM_WIDGET, false) != true) return
        intent.removeExtra(EXTRA_FROM_WIDGET)
        val store = Store(this)
        if (!store.signedIn) return
        val fetchedAt = store.cachedData()?.fetchedAt ?: 0L
        if (System.currentTimeMillis() - fetchedAt < WIDGET_REFRESH_MIN_GAP_MS) return
        Refresh.now(this, "위젯에서 앱 열기")
    }

    companion object {
        /** 위젯을 눌러 앱을 열었음 (WidgetUpdater) */
        const val EXTRA_FROM_WIDGET = "from_widget"
        private const val WIDGET_REFRESH_MIN_GAP_MS = 60_000L
    }
}

/** 저장소·WorkManager·로그인 상태를 들고 MainScreen 에 넘겨준다 */
@Composable
private fun MainRoute(activity: ComponentActivity) {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val scope = rememberCoroutineScope()
    val widgetManager = remember { AppWidgetManager.getInstance(ctx) }
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    }

    var settings by remember { mutableStateOf(store.settings()) }
    var data by remember { mutableStateOf(store.cachedData()) }
    var error by remember { mutableStateOf(store.lastError) }
    var signedIn by remember { mutableStateOf(store.signedIn) }
    var login by remember { mutableStateOf(store.login) }
    var pending by remember { mutableStateOf(store.pendingLogin) }
    var requestingCode by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }
    var avatar by remember { mutableStateOf(loadAvatar(store)) }
    var signOutNotice by remember { mutableStateOf(store.signOutNotice) }
    var reminderNextAt by remember { mutableStateOf(store.reminderNextAt) }
    var notificationsAllowed by remember { mutableStateOf(Reminders.canNotify(ctx)) }
    var resumedAt by remember { mutableStateOf(System.currentTimeMillis()) }

    // 저장된 상태를 다시 읽는다 (새 데이터, 오류, 토큰 만료로 로그아웃됐을 수도 있음)
    fun reloadFromStore() {
        data = store.cachedData()
        error = store.lastError
        login = store.login
        signedIn = store.signedIn
        avatar = loadAvatar(store)
        signOutNotice = store.signOutNotice
    }

    val workInfos by remember { WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(Refresh.NOW) }
        .collectAsState(initial = emptyList())
    // 실제로 돌고 있거나, 막 요청해서 곧 시작할 때만 "동기화 중"으로 본다.
    // 인터넷이 없어 기다리는 작업이나 실패 뒤 재시도를 기다리는 작업까지 세면 표시가 끝나지 않는다
    val running = workInfos.any { it.state == WorkInfo.State.RUNNING }
    val queued = workInfos.any { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 0 }
    val online = isOnline(ctx)
    val refreshing = running || (queued && online)
    val waitingForNetwork = queued && !running && !online
    LaunchedEffect(refreshing) {
        if (!refreshing) reloadFromStore()
    }
    // 주기 동기화·잔디 알림 확인처럼 화면 밖에서 실행된 동기화가 끝나도 바로 반영한다
    // (예: 휴대폰을 켜자마자 밀린 주기 동기화가 돌았는데, 그 직전에 앱을 연 경우)
    val syncFinished by Sync.finished.collectAsState()
    LaunchedEffect(syncFinished) { reloadFromStore() }

    fun cancelLogin() {
        store.pendingLogin = null
        pending = null
    }

    // 한 달 화면의 '한 일': 달마다 받아 온 것. 계정이 바뀌면 비운다
    var monthActivity by remember(login) { mutableStateOf<Map<YearMonth, ActivityState>>(emptyMap()) }

    /**
     * 그 달의 '한 일'을 보여줄 수 있게 한다. 받아 둔 것(화면에 들고 있거나 파일에 저장된 것)이
     * 받은 뒤로 잔디 달력이 그대로이고 그사이 동기화도 없었으면 그대로 쓰고, 아니면 받아 둔 것을 보여주며 새로 받는다.
     * 그래서 '한 일'은 잔디 달력만큼 새롭다 (동기화하거나 당겨서 새로고침하면 다음에 볼 때 다시 받는다)
     */
    fun loadActivity(month: YearMonth, retry: Boolean) {
        val calendar = data ?: return
        val current = monthActivity[month]
        if (current?.loading == true) return
        val known = current?.activity ?: store.cachedActivity(month)
        val upToDate = known != null && known.matches(calendar) && known.fetchedAt >= calendar.fetchedAt
        if (upToDate && !retry) {
            if (current?.activity !== known) monthActivity = monthActivity + (month to ActivityState(known))
            return
        }
        monthActivity = monthActivity + (month to ActivityState(known, loading = true))
        val counts = calendar.monthCounts(month)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ActivityApi.fetch(ctx, store, month, counts).also(store::saveActivity) }
            }
            // 응답 해석 오류의 문구에는 받은 내용(비공개 저장소 이름 등)이 섞일 수 있어 통신 오류의 문구만 남긴다
            result.exceptionOrNull()?.let {
                DiagLog.log(ctx, "$month 한 일 받기 실패: ${it.javaClass.simpleName}${if (it is IOException) ": ${it.message}" else ""}")
            }
            monthActivity = monthActivity + (
                month to result.fold({ ActivityState(it) }, { ActivityState(known, error = friendlyError(ctx, it)) })
                )
            // 받는 동안 동기화가 끝나 달력이 바뀌었으면, 그때의 요청은 위에서 건너뛰었으니 새 달력에 맞춰 다시 받는다
            if (result.isSuccess && data != calendar) loadActivity(month, retry = false)
        }
    }

    /** 설정은 잔디 알림뿐: 바뀌면 다시 예약 */
    fun applySettings(new: Settings) {
        val old = settings
        if (new == old) return
        settings = new
        store.save(new)
        if (new.reminderEnabled != old.reminderEnabled) DiagLog.log(ctx, "잔디 알림 ${if (new.reminderEnabled) "켬" else "끔"}")
        Reminders.schedule(ctx)
        reminderNextAt = store.reminderNextAt
    }

    // 잔디 알림을 켤 때 알림 권한 요청 → 허용하면 켠다
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = Reminders.canNotify(ctx)
        if (granted) {
            applySettings(settings.copy(reminderEnabled = true))
        } else {
            Toast.makeText(ctx, R.string.reminder_needs_permission, Toast.LENGTH_LONG).show()
        }
    }

    val actions = HomeActions(
        onSettingsChange = ::applySettings,
        onLogin = {
            scope.launch {
                requestingCode = true
                loginError = null
                try {
                    val code = withContext(Dispatchers.IO) { GitHubAuth.requestDeviceCode() }
                    store.pendingLogin = code
                    pending = code
                } catch (e: Exception) {
                    loginError = friendlyError(ctx, e)
                } finally {
                    requestingCode = false
                }
            }
        },
        onOpenGitHub = { pending?.let { openGitHubWithCode(ctx, it) } },
        onCancelLogin = ::cancelLogin,
        onSignOut = {
            DiagLog.log(ctx, "사용자가 직접 로그아웃")
            WorkManager.getInstance(ctx).cancelUniqueWork(Refresh.NOW)
            store.signOut()
            Reminders.cancel(ctx)
            reminderNextAt = 0L
            signOutNotice = null
            signedIn = false
            login = null
            data = null
            error = null
            avatar = null
            WidgetUpdater.updateAll(ctx)
        },
        onRefresh = { Refresh.now(ctx, "앱에서 새로고침") },
        onPinWidget = {
            widgetManager.requestPinAppWidget(ComponentName(ctx, ContributionWidgetProvider::class.java), null, null)
        },
        onOpenWidgetSettings = { id ->
            runCatching {
                ctx.startActivity(
                    Intent(ctx, WidgetConfigActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                )
            }
        },
        onOpenUrl = { url -> openInAppBrowser(ctx, url) },
        onReminderToggle = { on ->
            when {
                !on -> applySettings(settings.copy(reminderEnabled = false))
                // Android 13+ 은 알림 권한을 먼저 받아야 한다 (허용하면 그때 켬)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !Reminders.canNotify(ctx) ->
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else -> applySettings(settings.copy(reminderEnabled = true))
            }
        },
        onOpenNotificationSettings = {
            runCatching {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                )
            }
        },
        onLoadActivity = ::loadActivity,
    )

    // 진행 중인 로그인이 있으면 승인될 때까지 interval 초마다 확인한다
    LaunchedEffect(pending) {
        val code = pending ?: return@LaunchedEffect
        var interval = code.interval
        while (true) {
            if (System.currentTimeMillis() > code.expiresAt) {
                loginError = ctx.getString(R.string.error_code_expired)
                cancelLogin()
                break
            }
            delay(interval * 1000L)
            // 일시적인 네트워크 오류는 무시하고 다음 주기에 다시 확인
            val result = runCatching {
                withContext(Dispatchers.IO) { GitHubAuth.poll(code.deviceCode, interval) }
            }.getOrDefault(GitHubAuth.Poll.Pending)
            when (result) {
                GitHubAuth.Poll.Pending -> {}
                is GitHubAuth.Poll.SlowDown -> interval = result.interval
                is GitHubAuth.Poll.Success -> {
                    // 토큰을 암호화해 저장하지 못하면(Keystore 오류) 로그인하지 않은 것으로 두고 알린다
                    val saved = runCatching { withContext(Dispatchers.IO) { store.signIn(result.tokens) } }
                    if (saved.isFailure) {
                        DiagLog.log(ctx, "로그인 정보 저장 실패: ${saved.exceptionOrNull()?.javaClass?.simpleName}")
                        loginError = ctx.getString(R.string.error_token_not_saved)
                        cancelLogin()
                        break
                    }
                    DiagLog.log(
                        ctx,
                        "로그인 완료 (토큰 만료: ${result.tokens.accessExpiresAt?.let(TokenManager::time) ?: "없음"}, " +
                            "갱신 토큰: ${if (result.tokens.refreshToken != null) "있음" else "없음"})",
                    )
                    signOutNotice = null
                    pending = null
                    signedIn = true
                    login = null
                    data = null
                    error = null
                    loginError = null
                    WidgetUpdater.updateAll(ctx)
                    Refresh.ensurePeriodic(ctx)
                    Reminders.schedule(ctx)
                    reminderNextAt = store.reminderNextAt
                    Refresh.now(ctx, "로그인 직후")
                    break
                }
                is GitHubAuth.Poll.Failed -> {
                    loginError = GitHubAuth.errorMessage(ctx, result.error, result.description)
                    cancelLogin()
                    break
                }
            }
        }
    }

    // 앱을 열거나 다시 돌아왔을 때: 데이터가 없거나 10분 넘게 지났거나 지난번 동기화가 실패했으면 다시 받는다.
    // (앱이 화면에 떠 있을 때는 네트워크가 막히지 않으므로, 백그라운드에서 실패한 동기화를 여기서 만회)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event != Lifecycle.Event.ON_RESUME) return@LifecycleEventObserver
            // 알림 권한을 설정에서 바꾸고 돌아왔을 수 있고, 알람이 사라졌을 수도 있으니 다시 확인
            notificationsAllowed = Reminders.canNotify(ctx)
            Reminders.schedule(ctx)
            reminderNextAt = store.reminderNextAt
            // 앱을 열기만 해서는 동기화하지 않는다 (주기 동기화·당겨서 새로고침·위젯 누름으로만).
            // 대신 앱이 뒤에 있는 동안 저장된 결과를 다시 읽고, "마지막 동기화 N분 전" 표시도 지금 시각으로 다시 계산한다
            reloadFromStore()
            resumedAt = System.currentTimeMillis()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 앱 화면은 휴대폰의 라이트/다크 설정을 따른다. 상태 표시줄·내비게이션 바 아이콘 색도 맞춘다
    val dark = isSystemInDarkTheme()
    LaunchedEffect(dark) { activity.matchSystemBars(dark) }

    val currentPending = pending
    AppTheme(darkTheme = dark) {
        MainScreen(
            state = HomeState(
                settings = settings,
                account = when {
                    signedIn -> Account.SignedIn(login)
                    currentPending != null -> Account.Pending(currentPending)
                    else -> Account.SignedOut
                },
                data = data,
                // 동기화 중에는 지난번 오류를 숨긴다 (곧 결과가 나오므로)
                error = if (refreshing) null else error,
                signOutNotice = signOutNotice,
                reminderNextAt = reminderNextAt,
                notificationsAllowed = notificationsAllowed,
                resumedAt = resumedAt,
                refreshing = refreshing,
                waitingForNetwork = waitingForNetwork,
                requestingCode = requestingCode,
                loginError = loginError,
                canPinWidget = widgetManager.isRequestPinAppWidgetSupported,
                // 화면으로 돌아올 때마다 다시 확인 (위젯 추가 창이나 위젯 설정에서 돌아온 경우 등)
                widgets = remember(resumedAt) { placedWidgets(ctx, widgetManager, store) },
                versionName = versionName,
                avatar = avatar,
                activity = monthActivity,
            ),
            actions = actions,
        )
    }
}

/** 인터넷을 쓸 수 있는 네트워크가 있는지 (새로고침 요청이 연결을 기다리는 중인지 가리는 데 쓴다) */
private fun isOnline(ctx: Context): Boolean {
    val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return true
    val caps = cm.activeNetwork?.let(cm::getNetworkCapabilities) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

/** 홈 화면에 놓인 이 앱의 위젯: 크기와 모양 (잔디 화면의 '홈 화면 위젯' 목록) */
private fun placedWidgets(ctx: Context, manager: AppWidgetManager, store: Store): List<PlacedWidget> =
    WidgetUpdater.ids(ctx, manager).map { id ->
        val (w, h) = WidgetUpdater.sizeDp(ctx, manager, id)
        PlacedWidget(id, store.widgetStyle(id), w, h)
    }

private fun loadAvatar(store: Store): ImageBitmap? =
    store.avatarFile.takeIf { it.exists() }
        ?.let { runCatching { BitmapFactory.decodeFile(it.path)?.asImageBitmap() }.getOrNull() }

private fun openGitHubWithCode(ctx: Context, code: GitHubAuth.DeviceCode) {
    ctx.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText(ctx.getString(R.string.login_code_clip_label), code.userCode))
    openInAppBrowser(ctx, code.verificationUri)
}

/**
 * 웹 페이지를 앱 위에 뜨는 브라우저 탭(Custom Tabs)으로 연다. 닫으면 바로 앱으로 돌아온다.
 * 브라우저를 직접 정해서 연다: 그냥 열면 GitHub 앱이 링크를 가로채거나, 기본 브라우저를 정하지 않은 폰에서는
 * 브라우저 선택 창이 뜬다. Custom Tabs 를 지원한다고 확인된 브라우저 > 기본 브라우저 > 설치된 첫 브라우저 순
 * (일부 기기는 Custom Tabs 지원 여부 조회가 안 되지만, Chrome·삼성 인터넷은 그래도 탭으로 연다)
 */
private fun openInAppBrowser(ctx: Context, url: String) {
    val uri = Uri.parse(url)
    val pm = ctx.packageManager
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).addCategory(Intent.CATEGORY_BROWSABLE)
    val browsers = pm.queryIntentActivities(web, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.distinct()
    val default = pm.resolveActivity(web, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it in browsers }
    val pkg = CustomTabsClient.getPackageName(ctx, browsers) ?: default ?: browsers.firstOrNull()
    if (pkg != null) {
        val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
        tab.intent.setPackage(pkg)
        if (runCatching { tab.launchUrl(ctx, uri) }.isSuccess) return
    }
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}
