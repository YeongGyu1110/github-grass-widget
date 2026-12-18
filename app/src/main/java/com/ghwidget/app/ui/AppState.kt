package com.ghwidget.app.ui

import androidx.compose.ui.graphics.ImageBitmap
import com.ghwidget.app.data.ContributionData
import com.ghwidget.app.data.GitHubAuth
import com.ghwidget.app.data.MonthActivity
import com.ghwidget.app.data.Settings
import com.ghwidget.app.data.WidgetStyle
import java.time.YearMonth

sealed interface Account {
    data object SignedOut : Account
    data class Pending(val code: GitHubAuth.DeviceCode) : Account
    /** login 은 첫 데이터를 받기 전까지 null */
    data class SignedIn(val login: String?) : Account
}

data class HomeState(
    val settings: Settings,
    val account: Account,
    val data: ContributionData?,
    val error: String?,
    val refreshing: Boolean,
    /** 새로고침을 요청했지만 인터넷이 없어 연결을 기다리는 중 */
    val waitingForNetwork: Boolean = false,
    val requestingCode: Boolean = false,
    val loginError: String? = null,
    val canPinWidget: Boolean = true,
    /** 홈 화면에 놓인 이 앱의 위젯들 (잔디 화면에서 각 위젯의 설정을 연다) */
    val widgets: List<PlacedWidget> = emptyList(),
    val versionName: String = "",
    /** GitHub 프로필 이미지 (받기 전이면 null → 이니셜 표시) */
    val avatar: ImageBitmap? = null,
    /** 자동으로 로그아웃된 이유 (로그인 화면에 보여줌) */
    val signOutNotice: String? = null,
    /** 다음 잔디 알림 확인 시각 (epoch ms), 0 이면 없음 */
    val reminderNextAt: Long = 0L,
    /** 알림 권한이 있는지 */
    val notificationsAllowed: Boolean = true,
    /** 화면으로 돌아온 시각. 바뀌면 "N분 전" 같은 표시를 새로 계산한다 */
    val resumedAt: Long = 0L,
    /** 한 달 화면의 '한 일': 달마다 받아 온 것 (한 달 화면에서 본 달만) */
    val activity: Map<YearMonth, ActivityState> = emptyMap(),
)

class HomeActions(
    val onSettingsChange: (Settings) -> Unit = {},
    val onLogin: () -> Unit = {},
    val onOpenGitHub: () -> Unit = {},
    val onCancelLogin: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onPinWidget: () -> Unit = {},
    /** 홈 화면에 놓인 위젯 하나의 위젯 설정 열기 */
    val onOpenWidgetSettings: (Int) -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
    /** 잔디 알림 켜기/끄기 (켤 때 알림 권한 요청) */
    val onReminderToggle: (Boolean) -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
    /**
     * 한 달 화면에서 그 달을 볼 때: 그 달의 '한 일'을 받아 온다 (받아 둔 것이 아직 맞으면 그대로).
     * retry 면 받아 둔 것과 상관없이 다시 (실패 뒤 '다시 시도')
     */
    val onLoadActivity: (month: YearMonth, retry: Boolean) -> Unit = { _, _ -> },
)

/** 한 달의 '한 일': 받아 둔 내용(없으면 null), 받는 중인지, 마지막으로 받다가 실패한 이유 */
data class ActivityState(val activity: MonthActivity? = null, val loading: Boolean = false, val error: String? = null)

/** 홈 화면에 놓인 위젯 하나: 런처가 알려준 크기(dp)와 그 위젯의 모양 */
data class PlacedWidget(val id: Int, val style: WidgetStyle, val widthDp: Float, val heightDp: Float)

/** 이 앱에 준 권한을 보고 거두는 곳 (승인한 GitHub App 목록) */
const val GITHUB_APPS_URL = "https://github.com/settings/apps/authorizations"

/** 이 앱이 볼 수 있는 비공개 저장소를 고르는 곳 (설치한 GitHub App 목록) */
const val GITHUB_INSTALLATIONS_URL = "https://github.com/settings/installations"
