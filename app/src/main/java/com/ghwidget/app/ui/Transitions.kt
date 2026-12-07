package com.ghwidget.app.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import java.time.LocalDate
import java.time.YearMonth

/**
 * 잔디 화면 ↔ 한 달 화면 전환에서 "같은 달력"을 잇는다.
 * 누른 달 블록이 커지며 한 달 화면의 달력이 되고, 돌아갈 때는 그 블록으로 줄어든다.
 * 두 화면이 같은 열쇠를 쓰는 자리는 한 번에 한 쌍뿐이다 (잔디 화면의 그 달 블록, 한 달 화면의 지금 달력).
 * 전환 밖(테스트, 미리보기)에서는 아무 일도 하지 않는다.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * 화면 전환에서 달력을 이어 그릴지. 이어 그리는 자리는 그래픽 레이어로 그려지는데,
 * 소프트웨어 캔버스로 화면을 캡처하는 테스트(Robolectric)는 그 레이어를 그리지 못해 끈다
 */
val LocalSharedElementsEnabled = staticCompositionLocalOf { true }

/** 지금 그리는 화면이 들어오거나 나가는 중인지 (AnimatedContent 의 화면 하나) */
val LocalScreenAnimationScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

private const val MONTH_KEY = "month"

/**
 * 잔디 화면에서 한 달 화면을 여는 길(1년 달력의 달 블록, 최근 7일 칸)과,
 * 돌아왔을 때 어디로 돌아왔는지. 전환은 연 자리에서 시작해 연 자리로 돌아온다
 */
class MonthLink(
    /** 한 달 화면과 이어진 달 (열려 있거나 마지막으로 본 달) */
    val linked: YearMonth? = null,
    /** 최근 7일 칸에서 열었음: 1년 달력의 블록 대신 최근 7일 줄이 출발점·도착점 */
    val fromWeek: Boolean = false,
    /** 한 달 화면에서 막 돌아온 달: 그 블록을 보이는 자리로 가져와 잠깐 밝힌다 */
    val highlight: YearMonth? = null,
    val onHighlightShown: () -> Unit = {},
    /** 1년 달력의 달 블록에서 열기 */
    val onOpen: (YearMonth) -> Unit = {},
    /** 최근 7일 칸에서 열기: 누른 날이 든 달을 열고 그날을 골라 둔다 */
    val onOpenFromWeek: (LocalDate) -> Unit = {},
) {
    /** 1년 달력에서 이 달 블록이 전환의 출발점·도착점인지 */
    fun linksBlock(month: YearMonth) = !fromWeek && month == linked
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedMonth(enabled: Boolean): Modifier {
    val shared = LocalSharedTransitionScope.current
    val screen = LocalScreenAnimationScope.current
    if (!enabled || shared == null || screen == null) return this
    return with(shared) { this@sharedMonth.sharedBounds(rememberSharedContentState(MONTH_KEY), screen) }
}
