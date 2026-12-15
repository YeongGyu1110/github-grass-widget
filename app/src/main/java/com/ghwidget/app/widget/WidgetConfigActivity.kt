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
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.Store
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.data.WidgetStyle
import com.ghwidget.app.ui.WidgetSettingsScreen
import com.ghwidget.app.ui.sampleContributions
import com.ghwidget.app.ui.theme.AppTheme
import com.ghwidget.app.ui.theme.matchSystemBars

/**
 * 위젯 설정: 홈 화면에서 위젯을 길게 누르고 '설정' (Android 12+),
 * Android 11 이하에서는 위젯을 놓을 때 한 번 열린다.
 * 고른 위젯 하나의 모양만 바꾼다. 바꾸는 동안에는 미리보기에만 보이고,
 * '완료'를 눌러야 저장해 그 위젯에 반영한다. 뒤로 나가면 바꾼 것은 버린다 (취소. 바꾼 게 있으면 한 번 묻는다).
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
        // Android 11 이하에서 처음 놓을 때는 결과가 '취소'면 위젯이 사라지므로 미리 성공으로 둔다.
        // 그때 뒤로 나가면 위젯은 남고 모양만 기본값이다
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
            // 고르는 중인 모양 (화면을 돌리거나 다크 모드가 바뀌어도 유지)
            var style by rememberSaveable(stateSaver = WidgetStyleSaver) { mutableStateOf(store.widgetStyle(id)) }
            // 저장된 모양. 이것과 다르면 뒤로 나갈 때 버릴지 묻는다
            val saved = remember { store.widgetStyle(id) }
            AppTheme(darkTheme = dark) {
                WidgetSettingsScreen(
                    style = style,
                    data = data,
                    widthDp = widthDp,
                    heightDp = heightDp,
                    onChange = { style = it },
                    onDone = {
                        store.saveWidgetStyle(id, style)
                        WidgetUpdater.update(this, manager, id)
                        finish()
                    },
                    onCancel = ::finish,
                    changed = style != saved,
                )
            }
        }
    }
}

/** 고르는 중인 위젯 모양을 화면이 다시 만들어질 때도 들고 있기 위한 저장 방법 */
private val WidgetStyleSaver = listSaver<WidgetStyle, Any>(
    save = { listOf(it.theme.name, it.palette.name, it.bgOpacity, it.showHeader, it.showMonths) },
    restore = {
        WidgetStyle(
            theme = ThemeMode.valueOf(it[0] as String),
            palette = PaletteId.valueOf(it[1] as String),
            bgOpacity = it[2] as Int,
            showHeader = it[3] as Boolean,
            showMonths = it[4] as Boolean,
        )
    },
)
