package com.ghwidget.app

import com.ghwidget.app.data.DiagLog
import com.ghwidget.app.data.DiagLog.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 진단 기록: 앱 언어로 남고, 종류·오류 여부는 언어와 상관없이 유지되는지 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiagLogTest {

    private val context get() = RuntimeEnvironment.getApplication()

    @Before
    fun clear() = DiagLog.clear(context)

    @Test
    fun writesInAppLanguage() {
        DiagLog.log(context, Kind.SYNC, R.string.log_sync_started, "periodic refresh", 1, "Wi-Fi")
        val e = DiagLog.read(context).single()
        assertEquals("Sync started: periodic refresh (attempt 1, network: Wi-Fi)", e.message)
        assertEquals(Kind.SYNC, e.kind)
        assertFalse(e.isError)
    }

    @Test
    @Config(qualifiers = "ko")
    fun writesInKoreanWhenAppIsKorean() {
        DiagLog.log(context, Kind.SYNC, R.string.log_sync_ok_unchanged)
        DiagLog.error(context, Kind.REMINDER, R.string.log_reminder_no_permission)
        val (newest, older) = DiagLog.read(context)
        assertEquals("잔디 알림을 보내지 못함: 알림 권한이 꺼져 있음", newest.message)
        assertEquals("동기화 성공 (변화 없음)", older.message)
    }

    @Test
    fun keepsKindAndErrorWhateverTheLanguage() {
        // 영어 문구에는 예전 분류 규칙(한국어 낱말)이 하나도 맞지 않지만 종류·오류 여부는 그대로
        DiagLog.error(context, Kind.AUTH, R.string.log_auto_signed_out, "Your sign-in has expired.")
        DiagLog.log(context, Kind.REMINDER, R.string.log_reminder_on)
        DiagLog.log(context, Kind.SYNC, R.string.log_refresh_requested, "widget graph tapped")
        val entries = DiagLog.read(context)
        assertEquals(listOf(Kind.SYNC, Kind.REMINDER, Kind.AUTH), entries.map { it.kind })
        assertEquals(listOf(false, false, true), entries.map { it.isError })
    }

    @Test
    fun multiLineMessagesStayOneEntry() {
        DiagLog.error(context, Kind.SYNC, R.string.log_sync_failed, "GitHub request failed", "IOException", "line 1\nline 2", "not retrying")
        val e = DiagLog.read(context).single()
        assertEquals("Sync failed: GitHub request failed [IOException: line 1 line 2] → not retrying", e.message)
        assertTrue(e.isError)
    }

    @Test
    fun parsesStoredLines() {
        val e = DiagLog.parse("10-24 10:48:38\tAUTH\tRefreshing token (expired: 10-24 09:01)")
        assertEquals("10-24 10:48:38", e.time)
        assertEquals("Refreshing token (expired: 10-24 09:01)", e.message)
        assertEquals(Kind.AUTH, e.kind)
        assertFalse(e.isError)
        // 복사하면 "시각  내용"
        assertEquals("10-24 10:48:38  Refreshing token (expired: 10-24 09:01)", e.line)
        assertTrue(DiagLog.parse("10-24 10:48:38\tSYNC!\tSync failed: x").isError)
        // 형식이 다른 줄도 버리지 않는다
        assertEquals("이상한 줄", DiagLog.parse("이상한 줄").message)
    }

    // ------------------------------------------------------------ 1.9.0 까지 남은 한국어 기록

    private fun assertLegacyKind(kind: Kind, vararg messages: String) =
        messages.forEach { assertEquals(it, kind, DiagLog.parse("10-24 10:48:38  $it").kind) }

    @Test
    fun classifiesLegacyLines() {
        assertLegacyKind(
            Kind.SYNC,
            "동기화 시작: 주기 갱신 (시도 1, 네트워크: Wi-Fi)",
            "동기화 성공 (변화 없음)",
            "동기화 실패: GitHub가 로그인 토큰을 거부했습니다 [FetchException: 401] → 재시도 안 함",
            "새로고침 요청: 앱 열기 (데이터 오래됨/지난 실패)",
            "네트워크 오류 UnknownHostException → 3초 뒤 한 번 더 (네트워크: Wi-Fi)",
            "동기화 건너뜀: 주기 갱신 (방금 끝난 동기화 결과 사용)",
        )
        assertLegacyKind(
            Kind.AUTH,
            "토큰 갱신 시도 (만료됨: 10-24 09:01)",
            "토큰 갱신 성공 → 다음 만료 10-24 18:48",
            "토큰 갱신 실패: 로그인 갱신 기한이 지났습니다",
            "GitHub 가 401 응답 → 토큰 갱신 후 다시 시도",
            "로그인 완료 (토큰 만료: 10-23 16:37, 갱신 토큰: 있음)",
            "자동 로그아웃: 로그인 갱신 기한이 지났습니다",
            "사용자가 직접 로그아웃",
        )
        assertLegacyKind(
            Kind.REMINDER,
            "잔디 알림 켬",
            "잔디 알림 예약: 내일 20:00 (오늘은 건너뜀)",
            "잔디 알림 예약 취소",
            "잔디 알림 확인: 오늘 기여 0건 → 알림 (1/4)",
            "잔디 알림: '오늘은 그만' 누름",
            "잔디 알림을 보내지 못함: 알림 권한이 꺼져 있음",
        )
        assertLegacyKind(Kind.APP, "앱 화면 열림", "앱 화면 다시 만들어짐 (테마 등 설정 변경)", "앱 테마 변경: LIGHT → SYSTEM")

        val e = DiagLog.parse("10-24 10:48:38  토큰 갱신 시도 (만료됨: 10-24 09:01)")
        assertEquals("10-24 10:48:38", e.time)
        assertEquals("토큰 갱신 시도 (만료됨: 10-24 09:01)", e.message)
        assertEquals("10-24 10:48:38  토큰 갱신 시도 (만료됨: 10-24 09:01)", e.line)
    }

    @Test
    fun marksOnlyRealProblemsAsErrorsInLegacyLines() {
        listOf(
            "동기화 실패: GitHub 서버 오류 (HTTP 502) [FetchException: 502] → 잠시 뒤 재시도",
            "토큰 갱신 실패: 로그인 갱신 기한이 지났습니다",
            "자동 로그아웃: 갱신한 토큰도 거부되었습니다 (HTTP 401)",
            "네트워크 오류 UnknownHostException → 3초 뒤 한 번 더 (네트워크: Wi-Fi)",
            "잔디 알림을 보내지 못함: 알림 권한이 꺼져 있음",
        ).forEach { assertTrue(it, DiagLog.parse("10-24 10:48:38  $it").isError) }
        listOf(
            "동기화 성공 (변화 없음)",
            "새로고침 요청: 앱 열기 (데이터 오래됨/지난 실패)", // 지난 실패 때문에 다시 받는 것뿐
            "사용자가 직접 로그아웃",
            "토큰 갱신 시도 (만료됨: 10-24 09:01)",
        ).forEach { assertFalse(it, DiagLog.parse("10-24 10:48:38  $it").isError) }
    }
}
