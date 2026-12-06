package com.ghwidget.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.widget.RemoteViews
import com.ghwidget.app.MainActivity
import com.ghwidget.app.R
import com.ghwidget.app.data.Store
import com.ghwidget.app.data.ThemeMode
import java.text.NumberFormat

object WidgetUpdater {

    fun updateAll(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        ids(context, manager).forEach { update(context, manager, it) }
    }

    /** 홈 화면에 놓인 이 앱의 위젯 */
    fun ids(context: Context, manager: AppWidgetManager = AppWidgetManager.getInstance(context)): IntArray =
        manager.getAppWidgetIds(ComponentName(context, ContributionWidgetProvider::class.java))

    /**
     * 위젯은 그래프가 바뀔 때만 다시 그리므로, 휴대폰 언어나 앱 언어가 바뀌면 직접 다시 그린다.
     * (휴대폰 언어: LOCALE_CHANGED 방송, 앱 언어(Android 13+): 앱을 다시 열 때)
     */
    fun updateIfLocaleChanged(context: Context) {
        val store = Store(context)
        val tag = context.resources.configuration.locales[0].toLanguageTag()
        if (store.widgetLocale == tag) return
        store.widgetLocale = tag
        updateAll(context)
    }

    fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
        val store = Store(context)
        val style = store.widgetStyle(widgetId)
        val data = store.cachedData()
        val message = when {
            store.accessToken == null -> context.getString(
                if (store.signOutNotice != null) R.string.widget_sign_in_again else R.string.widget_sign_in,
            )
            data == null -> store.lastError ?: context.getString(R.string.loading)
            else -> null
        }

        val (wDp, hDp) = sizeDp(context, manager, widgetId)
        val density = context.resources.displayMetrics.density
        fun draw(dark: Boolean) =
            GraphRenderer.render(context.resources, wDp, hDp, density, dark, style, data, message)

        val light: android.graphics.Bitmap
        val dark: android.graphics.Bitmap
        when (style.theme) {
            ThemeMode.SYSTEM -> { light = draw(false); dark = draw(true) }
            ThemeMode.LIGHT -> { light = draw(false); dark = light }
            ThemeMode.DARK -> { dark = draw(true); light = dark }
        }

        // 화면 읽기 프로그램용 설명: 그림에 담긴 내용(계정·기여 수)이나 안내 문구
        val description = if (data != null) {
            context.resources.getQuantityString(
                R.plurals.widget_description_data, data.total, data.username, NumberFormat.getIntegerInstance().format(data.total),
            )
        } else {
            message ?: context.getString(R.string.widget_label)
        }

        val views = RemoteViews(context.packageName, R.layout.widget_contributions).apply {
            setImageViewBitmap(R.id.img_light, light)
            setImageViewBitmap(R.id.img_dark, dark)
            setContentDescription(R.id.img_light, description)
            setContentDescription(R.id.img_dark, description)
            // 어디를 눌러도 앱을 연다. 앱은 위젯에서 열렸으면 새로 받아 온다 (MainActivity.EXTRA_FROM_WIDGET)
            setOnClickPendingIntent(android.R.id.background, openAppIntent(context))
        }
        manager.updateAppWidget(widgetId, views)
    }

    /**
     * 런처가 알려주는 위젯 크기(dp). 세로 화면: minWidth x maxHeight, 가로 화면: maxWidth x minHeight.
     * 위젯 설정 화면의 미리보기도 이 크기로 그린다
     */
    fun sizeDp(context: Context, manager: AppWidgetManager, id: Int): Pair<Float, Float> {
        val o = manager.getAppWidgetOptions(id)
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val w = o.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        val h = o.getInt(if (portrait) AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        return (if (w > 0) w.toFloat() else 250f) to (if (h > 0) h.toFloat() else 110f)
    }

    /** 앱이 이미 떠 있으면 그 화면에 onNewIntent 로 전달된다 (CLEAR_TOP + SINGLE_TOP) */
    private fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_FROM_WIDGET, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
