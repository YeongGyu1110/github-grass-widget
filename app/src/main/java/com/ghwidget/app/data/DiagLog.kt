package com.ghwidget.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.annotation.StringRes
import com.ghwidget.app.R
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 진단 기록: 동기화·로그인·토큰 갱신·네트워크 오류 같은 사건을 파일에 남긴다.
 * 설정 → 진단 기록에서 볼 수 있고, logcat 에도 "GhWidget" 태그로 같이 찍힌다.
 * 토큰 값 같은 비밀 정보는 절대 남기지 않는다.
 * 내용은 기록하는 순간의 앱 언어로 남긴다 (문구는 strings.xml 의 log_*).
 * 종류·오류 여부는 문구와 상관없이 줄에 함께 저장한다.
 */
object DiagLog {
    private const val FILE = "diagnostics.log"
    private const val KEEP_LINES = 300
    private const val ERROR_MARK = "!"
    private val lock = Any()
    private val fmt = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)

    /** 기록 종류 (진단 기록 화면에서 골라 보기용) */
    enum class Kind(@StringRes val label: Int) {
        SYNC(R.string.diag_kind_sync), AUTH(R.string.diag_kind_auth), REMINDER(R.string.diag_kind_reminder), APP(R.string.diag_kind_app)
    }

    /** 앱 언어로 된 문구 [message] 를 남긴다 */
    fun log(context: Context, kind: Kind, @StringRes message: Int, vararg args: Any?) =
        write(context, kind, false, text(context, message, args))

    /** 실패를 알리는 기록 (진단 기록 화면에서 빨간색, '오류만'에 보임) */
    fun error(context: Context, kind: Kind, @StringRes message: Int, vararg args: Any?) =
        write(context, kind, true, text(context, message, args))

    private fun text(context: Context, @StringRes message: Int, args: Array<out Any?>): String =
        if (args.isEmpty()) context.getString(message) else context.getString(message, *args)

    private fun write(context: Context, kind: Kind, isError: Boolean, message: String) {
        // 예외 메시지에 줄바꿈이 섞여 있으면 한 줄로 (한 줄이 기록 하나)
        val text = message.replace('\n', ' ').replace('\r', ' ')
        Log.i("GhWidget", text)
        val line = format(fmt.format(Date()), kind, isError, text)
        synchronized(lock) {
            runCatching {
                val f = file(context)
                f.appendText(line + "\n")
                // 너무 길어지면 최근 것만 남긴다
                if (f.length() > 64_000) {
                    val lines = f.readLines()
                    if (lines.size > KEEP_LINES) f.writeText(lines.takeLast(KEEP_LINES).joinToString("\n", postfix = "\n"))
                }
            }
        }
    }

    data class Entry(val time: String, val message: String, val kind: Kind, val isError: Boolean) {
        /** 복사용 한 줄: "시각  내용" */
        val line: String get() = if (time.isEmpty()) message else "$time  $message"
    }

    /** 파일에 저장하는 한 줄: "MM-dd HH:mm:ss<탭>종류[!]<탭>내용" */
    private fun format(time: String, kind: Kind, isError: Boolean, message: String): String =
        "$time\t${kind.name}${if (isError) ERROR_MARK else ""}\t$message"

    fun parse(line: String): Entry {
        val parts = line.split('\t', limit = 3)
        if (parts.size == 3) {
            val code = parts[1]
            val kind = Kind.entries.firstOrNull { it.name == code.removeSuffix(ERROR_MARK) }
            if (kind != null) return Entry(parts[0], parts[2], kind, code.endsWith(ERROR_MARK))
        }
        return parseLegacy(line)
    }

    /**
     * 1.9.0 까지의 줄: "MM-dd HH:mm:ss  내용" (내용은 늘 한국어).
     * 종류를 따로 저장하지 않았으므로 문구로 나눈다. 앱을 업데이트해도 이전 기록이 그대로 분류되도록 남겨 둔다.
     */
    private fun parseLegacy(line: String): Entry {
        val sep = line.indexOf("  ")
        val (time, message) = if (sep == 14) line.substring(0, sep) to line.substring(sep + 2) else "" to line
        return Entry(time, message, legacyKind(message), legacyIsError(message))
    }

    private fun legacyKind(message: String): Kind = when {
        message.startsWith("잔디 알림") -> Kind.REMINDER
        message.startsWith("동기화") || message.startsWith("새로고침") || message.startsWith("네트워크") -> Kind.SYNC
        "토큰" in message || "로그인" in message || "로그아웃" in message || "401" in message -> Kind.AUTH
        else -> Kind.APP
    }

    /** "동기화 실패: …"처럼 실패를 알리는 기록 ("(지난 실패)" 때문에 다시 받는 기록은 제외) */
    private fun legacyIsError(message: String): Boolean = "실패:" in message || "못함" in message || "401" in message ||
        message.startsWith("자동 로그아웃") || message.startsWith("네트워크 오류")

    /** 최근 것이 먼저 오도록 */
    fun read(context: Context): List<Entry> = synchronized(lock) {
        runCatching { file(context).readLines().filter { it.isNotBlank() }.reversed().map(::parse) }.getOrDefault(emptyList())
    }

    fun clear(context: Context) = synchronized(lock) { file(context).delete(); Unit }

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    /** 지금 이 앱이 쓸 수 있는 네트워크 상태 요약 (기록용, 앱 언어) */
    fun network(context: Context): String = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        // 앱이 백그라운드에서 네트워크가 막혀 있으면 activeNetwork 가 null 이다
        val n = cm.activeNetwork ?: return context.getString(R.string.log_net_none)
        val caps = cm.getNetworkCapabilities(n) ?: return context.getString(R.string.log_net_no_info)
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> context.getString(R.string.log_net_cellular)
            else -> context.getString(R.string.log_net_other)
        }
        val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        if (ok) type else context.getString(R.string.log_net_unvalidated, type)
    }.getOrDefault(context.getString(R.string.log_net_unknown))
}
