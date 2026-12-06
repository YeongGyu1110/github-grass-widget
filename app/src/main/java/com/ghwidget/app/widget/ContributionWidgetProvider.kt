package com.ghwidget.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.ghwidget.app.data.Store
import com.ghwidget.app.work.Refresh

class ContributionWidgetProvider : AppWidgetProvider() {

    companion object {
        /**
         * 1.9.0 까지 위젯 그래프를 누르면 보내던 새로고침 요청.
         * 지금은 위젯을 누르면 앱이 열리지만, 업데이트 직후 아직 다시 그려지지 않은 위젯이 보낼 수 있어 받아 둔다
         */
        private const val ACTION_REFRESH_LEGACY = "com.ghwidget.app.action.REFRESH"
        private const val STALE_MS = 30 * 60 * 1000L
        private const val AUTO_RETRY_MS = 5 * 60 * 1000L
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH_LEGACY) {
            Refresh.now(context, "위젯 누름 (이전 버전 위젯)")
            WidgetUpdater.updateAll(context)
            return
        }
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) {
            WidgetUpdater.updateIfLocaleChanged(context)
            return
        }
        super.onReceive(context, intent)
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { WidgetUpdater.update(context, manager, it) }
        Refresh.ensurePeriodic(context)

        // 데이터가 오래됐으면 바로 갱신. (WorkManager 가 컴포넌트를 켜고 끌 때도 onUpdate 가 불리므로
        // 실패가 반복될 때 무한 재시도되지 않도록 마지막 시도 시각으로 제한)
        val store = Store(context)
        if (store.accessToken == null) return
        val data = store.cachedData()
        val now = System.currentTimeMillis()
        val stale = data == null || now - data.fetchedAt > STALE_MS
        if (stale && now - store.lastAttemptAt > AUTO_RETRY_MS) Refresh.now(context, "위젯 갱신 요청(데이터 오래됨)")
    }

    override fun onAppWidgetOptionsChanged(
        context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle,
    ) {
        WidgetUpdater.update(context, manager, id)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val store = Store(context)
        ids.forEach(store::deleteWidgetStyle)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        val store = Store(context)
        oldIds.zip(newIds).forEach { (old, new) -> store.moveWidgetStyle(old, new) }
    }

    override fun onEnabled(context: Context) = Refresh.ensurePeriodic(context)

    override fun onDisabled(context: Context) = Refresh.cancelAll(context)
}
