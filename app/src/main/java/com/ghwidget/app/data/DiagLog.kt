package com.ghwidget.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log

/**
 * 동기화·로그인·토큰 갱신·네트워크 오류 같은 사건을 logcat 에 "GhWidget" 태그로 남긴다 (개발용).
 * 앱 화면에는 보여주지 않는다. 토큰 값 같은 비밀 정보는 절대 남기지 않는다.
 */
object DiagLog {
    private const val TAG = "GhWidget"

    @Suppress("UNUSED_PARAMETER")
    fun log(context: Context, message: String) {
        Log.i(TAG, message)
    }

    /** 지금 이 앱이 쓸 수 있는 네트워크 상태 요약 */
    fun network(context: Context): String = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        // 앱이 백그라운드에서 네트워크가 막혀 있으면 activeNetwork 가 null 이다
        val n = cm.activeNetwork ?: return "네트워크 없음/차단됨"
        val caps = cm.getNetworkCapabilities(n) ?: return "네트워크 정보 없음"
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "모바일 데이터"
            else -> "기타"
        }
        val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        "$type${if (ok) "" else " (인터넷 확인 안 됨)"}"
    }.getOrDefault("확인 실패")
}
