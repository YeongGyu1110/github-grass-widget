package com.ghwidget.app.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ghwidget.app.data.Store
import com.ghwidget.app.ui.WidgetSettingsScreen
import com.ghwidget.app.ui.sampleContributions
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.matchSystemBars

/**
 * 위젯 설정: 홈 화면에서 위젯을 길게 누르고 '설정' (Android 12+),
 * Android 11 이하에서는 위젯을 놓을 때 한 번 열린다.
 * 고른 위젯 하나의 모양만 바꾸고, 바꾸는 즉시 저장해 그 위젯에 반영한다.
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // 바꾸는 즉시 저장하므로 따로 '완료'를 누르지 않고 뒤로 나가도 된다.
        // Android 11 이하에서 처음 놓을 때는 결과가 '취소'면 위젯이 사라지므로 미리 성공으로 둔다
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))

        val store = Store(this)
        val manager = AppWidgetManager.getInstance(this)
        // 처음 놓을 때는 설정 화면을 닫을 때까지 위젯이 그려지지 않으므로 지금 모양으로 한 번 그려 둔다
        WidgetUpdater.update(this, manager, id)
        val (widthDp, heightDp) = WidgetUpdater.sizeDp(this, manager, id)
        // 로그인 전이면 보기용 데이터로 미리 보여준다
        val data = store.cachedData() ?: sampleContributions()

        setContent {
            val dark = isSystemInDarkTheme()
            LaunchedEffect(dark) { matchSystemBars(dark) }
            var style by remember { mutableStateOf(store.widgetStyle(id)) }
            AppTheme(darkTheme = dark) {
                WidgetSettingsScreen(
                    style = style,
                    data = data,
                    widthDp = widthDp,
                    heightDp = heightDp,
                    onChange = { new ->
                        style = new
                        store.saveWidgetStyle(id, new)
                        WidgetUpdater.update(this, manager, id)
                    },
                    onClose = ::finish,
                )
            }
        }
    }
}
