package com.ghwidget.app

import android.app.Application
import com.ghwidget.app.data.TokenCipher
import javax.crypto.KeyGenerator

/** Robolectric 에는 Android Keystore 가 없어 테스트마다 메모리에 만든 키로 토큰을 암호화한다 (robolectric.properties) */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        TokenCipher.key = { key }
    }
}
