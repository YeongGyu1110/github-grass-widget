package com.ghwidget.app.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ghwidget.app.ui.components.PagePadding
import com.ghwidget.app.ui.theme.AppTheme

/**
 * 로그인 전에는 소개·로그인 화면. 로그인 후에는 잔디 화면 하나이고, 설정은 오른쪽 위 버튼으로 그 위에 연다.
 * 위젯 모양은 앱이 아니라 홈 화면의 위젯 설정(WidgetConfigActivity)에서 바꾼다.
 */
@Composable
fun MainScreen(state: HomeState, actions: HomeActions, startInSettings: Boolean = false) {
    if (state.account !is Account.SignedIn) {
        OnboardingScreen(state, actions)
        return
    }
    var settingsOpen by rememberSaveable { mutableStateOf(startInSettings) }
    BackHandler(enabled = settingsOpen) { settingsOpen = false }

    Box(Modifier.fillMaxSize().background(AppTheme.colors.background)) {
        if (settingsOpen) {
            SettingsScreen(state, actions, onBack = { settingsOpen = false })
        } else {
            DashboardScreen(state, actions, onOpenSettings = { settingsOpen = true })
        }
    }
}

/** 화면 공통 틀: 세로 스크롤 + 좌우 여백 + 간격. 내용은 내비게이션 바 밑까지 스크롤된다 */
@Composable
fun ScrollPage(
    modifier: Modifier = Modifier,
    /** 맨 위에 고정 막대(TopBar)가 없으면 상태 표시줄만큼 띄운다 */
    belowStatusBar: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .then(if (belowStatusBar) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = PagePadding, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        content = content,
    )
}
