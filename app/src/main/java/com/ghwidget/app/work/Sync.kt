package com.ghwidget.app.work

import android.content.Context
import com.ghwidget.app.R
import com.ghwidget.app.data.DiagLog
import com.ghwidget.app.data.GitHubClient
import com.ghwidget.app.data.Http
import com.ghwidget.app.data.Store
import com.ghwidget.app.data.TokenManager
import com.ghwidget.app.data.friendlyError
import com.ghwidget.app.data.isNetworkError
import com.ghwidget.app.reminder.Reminders
import com.ghwidget.app.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.IOException

/**
 * 동기화 한 번: 토큰 확인(필요하면 갱신) → contributions 받기 → 저장 → 바뀌었으면 위젯 다시 그리기.
 * 주기 갱신(RefreshWorker)과 잔디 알림 확인(ReminderWorker)이 함께 쓴다.
 */
object Sync {

    sealed interface Outcome {
        data class Success(val changed: Boolean) : Outcome
        /** retryable: 잠시 뒤 다시 하면 나아질 수 있는 오류 (인터넷·요청 제한·서버 오류) */
        data class Failed(val retryable: Boolean) : Outcome
        /** 토큰을 갱신할 수 없어 로그아웃됨 */
        data object SignedOut : Outcome
        data object NotSignedIn : Outcome
    }

    private val finishedCount = MutableStateFlow(0)

    /**
     * 동기화가 끝날 때마다(성공·실패·로그아웃) 1씩 늘어난다.
     * 주기 동기화·잔디 알림 확인처럼 화면 밖에서 실행된 동기화도 열려 있는 화면이 결과를 다시 읽을 수 있게 하는 신호
     * (작업은 앱과 같은 프로세스에서 실행된다)
     */
    val finished: StateFlow<Int> = finishedCount

    private val lock = Any()
    private var lastOutcome: Outcome? = null

    /**
     * willRetry: 실패하면 호출한 쪽이 다시 시도할지 (기록용).
     * 한 번에 하나만 실행한다 (exclusive).
     */
    fun run(context: Context, reason: String, attempt: Int = 0, willRetry: Boolean = false): Outcome =
        exclusive(onReuse = { DiagLog.log(context, DiagLog.Kind.SYNC, R.string.log_sync_reused, reason) }) {
            runOnce(context, reason, attempt, willRetry)
        }

    /**
     * 동기화를 한 번에 하나만 실행한다. 이미 돌고 있으면 끝날 때까지 기다렸다가, 새로 요청하지 않고 그 결과를 쓴다.
     * 예: 화면이 꺼진 직후 시스템이 작업을 중단시키면 WorkManager 가 곧바로 다시 실행하는데,
     * 처음 실행은 이미 네트워크 요청 중이라 멈추지 않고 끝까지 진행된다. 이때 같은 요청이 두 번 나가지 않게 한다
     */
    internal fun exclusive(onReuse: () -> Unit, block: () -> Outcome): Outcome {
        val seenBefore = finishedCount.value
        synchronized(lock) {
            // 기다리는 동안 다른 동기화가 끝났으면 그 결과가 방금 받은 최신 데이터다
            if (finishedCount.value != seenBefore) {
                lastOutcome?.let {
                    onReuse()
                    return it
                }
            }
            val outcome = block()
            if (outcome != Outcome.NotSignedIn) {
                lastOutcome = outcome
                finishedCount.update { it + 1 }
            }
            return outcome
        }
    }

    private fun runOnce(context: Context, reason: String, attempt: Int, willRetry: Boolean): Outcome {
        val ctx = context.applicationContext
        val store = Store(ctx)
        if (store.accessToken == null) {
            WidgetUpdater.updateAll(ctx)
            return Outcome.NotSignedIn
        }
        DiagLog.log(ctx, DiagLog.Kind.SYNC, R.string.log_sync_started, reason, attempt + 1, DiagLog.network(ctx))

        store.lastAttemptAt = System.currentTimeMillis()
        val cached = store.cachedData()
        return try {
            val viewer = fetchWithAuth(ctx, store) ?: return Outcome.SignedOut
            val data = viewer.data
            store.saveData(data)
            // 프로필 이미지는 주소가 바뀌었을 때만(=사진을 바꿨을 때만) 받는다. 실패해도 동기화는 성공으로 둔다
            val avatarUrl = viewer.avatarUrl
            if (avatarUrl != null && store.needsAvatar(avatarUrl)) {
                runCatching { store.saveAvatar(avatarUrl, Http.getBytes(avatarUrl)) }
            }
            // 그래프 내용이 같으면 다시 그리지 않는다 (런처로 비트맵을 보내는 비용 절약)
            val changed = cached == null || cached.days != data.days || cached.total != data.total
            if (changed) WidgetUpdater.updateAll(ctx)
            // 오늘 기여가 생겼으면 떠 있는 잔디 알림을 지운다
            if (Reminders.todayCount(data) > 0) Reminders.clearNotification(ctx)
            DiagLog.log(ctx, DiagLog.Kind.SYNC, if (changed) R.string.log_sync_ok_changed else R.string.log_sync_ok_unchanged)
            Outcome.Success(changed)
        } catch (e: GitHubClient.FetchException) {
            failure(ctx, store, cached == null, e, e.retryable, willRetry)
        } catch (e: Exception) {
            failure(ctx, store, cached == null, e, isNetworkError(e), willRetry)
        }
    }

    /**
     * 토큰을 확인(필요하면 갱신)해서 요청한다. 401 이면 토큰을 갱신해 한 번 더 시도.
     * 갱신도 안 되면 그때만 로그아웃하고 null.
     */
    private fun fetchWithAuth(ctx: Context, store: Store): GitHubClient.Viewer? {
        val token = when (val t = TokenManager.token(ctx, store)) {
            is TokenManager.Result.Ok -> t.token
            is TokenManager.Result.NeedLogin -> return signOut(ctx, store, t.reason)
        }
        return try {
            fetchRetryingNetwork(ctx, token)
        } catch (e: GitHubClient.FetchException) {
            if (!e.unauthorized) throw e
            DiagLog.error(ctx, DiagLog.Kind.AUTH, R.string.log_got_401)
            when (val t = TokenManager.token(ctx, store, rejected = token)) {
                is TokenManager.Result.NeedLogin -> signOut(ctx, store, t.reason)
                is TokenManager.Result.Ok -> try {
                    fetchRetryingNetwork(ctx, t.token)
                } catch (e2: GitHubClient.FetchException) {
                    if (e2.unauthorized) signOut(ctx, store, ctx.getString(R.string.error_refreshed_token_rejected)) else throw e2
                }
            }
        }
    }

    /** 인터넷 연결 오류(DNS 실패 등)면 3초 기다렸다가 한 번 더 */
    private fun fetchRetryingNetwork(ctx: Context, token: String): GitHubClient.Viewer = try {
        GitHubClient.fetchViewer(token)
    } catch (e: IOException) {
        if (e is GitHubClient.FetchException || !isNetworkError(e)) throw e
        DiagLog.error(ctx, DiagLog.Kind.SYNC, R.string.log_network_error_retry, e.javaClass.simpleName, DiagLog.network(ctx))
        Thread.sleep(3_000)
        GitHubClient.fetchViewer(token)
    }

    private fun signOut(ctx: Context, store: Store, reason: String): Nothing? {
        DiagLog.error(ctx, DiagLog.Kind.AUTH, R.string.log_auto_signed_out, reason)
        store.signOut(notice = reason)
        Reminders.cancel(ctx)
        WidgetUpdater.updateAll(ctx)
        return null
    }

    private fun failure(
        ctx: Context, store: Store, noCache: Boolean, e: Exception, retryable: Boolean, willRetry: Boolean,
    ): Outcome {
        val message = friendlyError(ctx, e)
        DiagLog.error(
            ctx, DiagLog.Kind.SYNC, R.string.log_sync_failed,
            message, e.javaClass.simpleName, e.message,
            ctx.getString(if (retryable && willRetry) R.string.log_sync_retry_later else R.string.log_sync_no_retry),
        )
        store.lastError = message
        // 캐시가 있으면 위젯은 이전 그래프를 그대로 보여주므로 다시 그릴 필요 없음
        if (noCache) WidgetUpdater.updateAll(ctx)
        return Outcome.Failed(retryable)
    }
}
