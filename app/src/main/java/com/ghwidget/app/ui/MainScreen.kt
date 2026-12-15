package com.ghwidget.app.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.theme.AppTheme
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** 설정 밖의 두 화면. 한 달 화면은 잔디 화면 위로 열린다 */
private enum class Screen { DASHBOARD, MONTH }

/** 화면이 바뀔 때: 나가는 화면은 빨리 흐려지고 들어오는 화면은 조금 늦게 나타난다 (달력은 따로 이어진다) */
private const val FADE_OUT_MS = 150
private const val FADE_IN_MS = 220

/**
 * 로그인 전에는 소개·로그인 화면. 로그인 후에는 잔디 화면 하나이고, 그 위로
 * 한 달 크게 보기(1년 달력의 달이나 최근 7일 칸을 누름)를 열거나, 아래에서 시트를 올린다:
 * 잔디 알림(잔디 화면의 알림 줄), 설정(오른쪽 위 톱니바퀴: 계정·버전).
 * 위젯 모양은 앱이 아니라 홈 화면의 위젯 설정(WidgetConfigActivity)에서 바꾼다.
 *
 * 한 달 화면은 누른 달 블록이 커지며 열리고, 돌아갈 때는 마지막으로 본 달의 블록으로 줄어든 뒤
 * 그 블록을 잠깐 밝혀 어디로 돌아왔는지 보여준다. 뒤로 가는 제스처를 하는 동안에도 손을 따라 줄어든다.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MainScreen(state: HomeState, actions: HomeActions) {
    if (state.account !is Account.SignedIn) {
        OnboardingScreen(state, actions)
        return
    }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var reminderOpen by rememberSaveable { mutableStateOf(false) }
    var screen by rememberSaveable { mutableStateOf(Screen.DASHBOARD) }
    // 열려 있는 달, 닫은 뒤에는 마지막으로 본 달 (잔디 화면에서 그 블록으로 돌아가 밝힌다)
    var month by rememberSaveable { mutableStateOf<String?>(null) }
    // 최근 7일 칸에서 연 달. 그 달을 보는 동안은 최근 7일 줄에서 열리고 그리로 돌아간다
    // (다른 달로 넘겨 보면 1년 달력의 그 달 블록으로)
    var weekMonth by rememberSaveable { mutableStateOf<String?>(null) }
    // 한 달 화면에서 고른 날 (최근 7일 칸에서 열었으면 그 칸의 날). 다른 달로 넘겨도 기억한다
    var selectedDay by rememberSaveable { mutableStateOf<String?>(null) }
    // 한 달 화면에서 막 돌아왔음: 그 달 블록을 보이는 자리로 가져와 잠깐 밝힌다
    var returned by rememberSaveable { mutableStateOf(false) }
    // 잔디 화면은 다른 화면을 여는 동안 사라지므로 스크롤 위치를 여기서 들고 있는다
    val dashboardScroll = rememberScrollState()
    val data = state.data
    val fromWeek = weekMonth != null && weekMonth == month

    fun openMonth(ym: YearMonth, fromWeekStrip: Boolean, day: LocalDate? = null) {
        month = ym.toString()
        weekMonth = if (fromWeekStrip) ym.toString() else null
        selectedDay = day?.toString()
        returned = false
        screen = Screen.MONTH
    }
    fun closeMonth() {
        // 최근 7일 줄로 돌아가면 시선이 이미 그 자리에 있어 따로 밝히지 않는다
        returned = !(weekMonth != null && weekMonth == month)
        screen = Screen.DASHBOARD
    }
    // 데이터가 사라졌으면 (로그아웃 등) 한 달 화면을 닫는다
    LaunchedEffect(data == null) { if (data == null) screen = Screen.DASHBOARD }

    // 뒤로 가는 제스처: 손을 따라 한 달 화면이 블록 쪽으로 줄어들고, 놓으면 끝까지, 취소하면 제자리로
    val transitionState = remember { SeekableTransitionState(screen) }
    var backProgress by remember { mutableFloatStateOf(0f) }
    var inPredictiveBack by remember { mutableStateOf(false) }
    PredictiveBackHandler(enabled = screen == Screen.MONTH) { events ->
        try {
            backProgress = 0f
            inPredictiveBack = true
            events.collect { backProgress = it.progress }
            inPredictiveBack = false
            closeMonth()
        } catch (e: CancellationException) {
            inPredictiveBack = false
            throw e
        }
    }
    if (inPredictiveBack) {
        LaunchedEffect(backProgress) { transitionState.seekTo(backProgress, Screen.DASHBOARD) }
    } else {
        LaunchedEffect(screen) {
            if (transitionState.currentState != screen) {
                transitionState.animateTo(screen)
            } else if (transitionState.fraction > 0f) {
                // 제스처를 취소했다: 당긴 만큼 되감은 뒤 원래 화면으로 고정
                val from = transitionState.fraction
                animate(from, 0f, animationSpec = tween((from * FADE_IN_MS).toInt())) { value, _ ->
                    launch { if (value > 0f) transitionState.seekTo(value) }
                }
                transitionState.snapTo(screen)
            }
        }
    }
    val transition = rememberTransition(transitionState, label = "screen")
    val linkCalendars = LocalSharedElementsEnabled.current

    Box(Modifier.fillMaxSize().background(AppTheme.colors.background)) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            transition.AnimatedContent(
                transitionSpec = {
                    fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS / 2)) togetherWith fadeOut(tween(FADE_OUT_MS))
                },
                contentAlignment = Alignment.TopStart,
            ) { target ->
                CompositionLocalProvider(
                    LocalSharedTransitionScope provides this@SharedTransitionLayout.takeIf { linkCalendars },
                    LocalScreenAnimationScope provides this,
                ) {
                    val open = month?.let(YearMonth::parse)
                    when {
                        target == Screen.MONTH && data != null && open != null -> MonthScreen(
                            data,
                            open,
                            selected = selectedDay?.let(LocalDate::parse),
                            // 고른 날을 다시 누르면 고르지 않은 상태로 (그 달 전체의 한 일)
                            onSelect = { day -> selectedDay = day?.toString()?.takeIf { it != selectedDay } },
                            onMonthChange = { month = it.toString() },
                            onBack = ::closeMonth,
                            activity = state.activity,
                            onLoadActivity = actions.onLoadActivity,
                            onOpenUrl = actions.onOpenUrl,
                        )
                        target == Screen.MONTH -> Box(Modifier.fillMaxSize())
                        else -> DashboardScreen(
                            state, actions, dashboardScroll,
                            onOpenSettings = { settingsOpen = true },
                            onOpenReminder = { reminderOpen = true },
                            monthLink = MonthLink(
                                linked = open,
                                fromWeek = fromWeek,
                                highlight = open.takeIf { returned && !fromWeek },
                                onHighlightShown = { returned = false },
                                onOpen = { openMonth(it, fromWeekStrip = false) },
                                onOpenFromWeek = { day -> openMonth(YearMonth.from(day), fromWeekStrip = true, day) },
                            ),
                        )
                    }
                }
            }
        }
    }
    if (settingsOpen) SettingsSheet(state, actions, onDismiss = { settingsOpen = false })
    if (reminderOpen) ReminderSheet(state, actions, onDismiss = { reminderOpen = false })
}

/** 화면 공통 틀: 세로 스크롤 + 좌우 여백 + 간격. 내용은 내비게이션 바 밑까지 스크롤된다 */
@Composable
fun ScrollPage(
    modifier: Modifier = Modifier,
    /** 맨 위에 고정 막대(TopBar)가 없으면 상태 표시줄만큼 띄운다 */
    belowStatusBar: Boolean = true,
    scrollState: ScrollState = rememberScrollState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .then(if (belowStatusBar) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
            .verticalScroll(scrollState)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = PagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}
