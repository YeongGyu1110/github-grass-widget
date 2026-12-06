package com.ghwidget.app

import android.content.Context
import androidx.core.content.edit
import com.ghwidget.app.data.PaletteId
import com.ghwidget.app.data.Store
import com.ghwidget.app.data.ThemeMode
import com.ghwidget.app.data.WidgetStyle
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 위젯 모양은 위젯마다 따로 저장된다 (위젯 설정 화면) */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetStyleTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    @Test
    fun newWidgetStartsWithDefaults() {
        assertEquals(WidgetStyle(), Store(context).widgetStyle(1))
    }

    /** 2.0.0 전에 앱에서 모든 위젯의 모양을 함께 골랐다면, 따로 정하지 않은 위젯은 그 모양을 그대로 쓴다 */
    @Test
    fun widgetWithoutOwnStyleKeepsOldAppWideStyle() {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit {
            putString("theme", "DARK")
            putString("palette", "PURPLE")
            putInt("bgOpacity", 40)
            putBoolean("showMonths", false)
        }
        val expected = WidgetStyle(theme = ThemeMode.DARK, palette = PaletteId.PURPLE, bgOpacity = 40, showMonths = false)
        assertEquals(expected, Store(context).widgetStyle(7))
    }

    @Test
    fun eachWidgetKeepsItsOwnStyle() {
        val store = Store(context)
        val blue = WidgetStyle(palette = PaletteId.BLUE, bgOpacity = 80)
        store.saveWidgetStyle(1, blue)
        assertEquals(blue, store.widgetStyle(1))
        // 다른 위젯은 그대로
        assertEquals(WidgetStyle(), store.widgetStyle(2))
    }

    @Test
    fun deletedWidgetForgetsItsStyle() {
        val store = Store(context)
        store.saveWidgetStyle(3, WidgetStyle(palette = PaletteId.ORANGE))
        store.saveWidgetStyle(30, WidgetStyle(palette = PaletteId.BLUE))
        store.deleteWidgetStyle(3)
        assertEquals(WidgetStyle(), store.widgetStyle(3))
        // id 가 3 으로 시작하는 다른 위젯은 지우지 않는다
        assertEquals(PaletteId.BLUE, store.widgetStyle(30).palette)
    }

    /** 백업에서 복원하면 위젯 id 가 바뀌므로 모양을 새 id 로 옮긴다 */
    @Test
    fun restoredWidgetKeepsItsStyle() {
        val store = Store(context)
        val style = WidgetStyle(theme = ThemeMode.LIGHT, palette = PaletteId.ORANGE, showHeader = false)
        store.saveWidgetStyle(5, style)
        store.moveWidgetStyle(5, 12)
        assertEquals(style, store.widgetStyle(12))
        assertEquals(WidgetStyle(), store.widgetStyle(5))
    }
}
