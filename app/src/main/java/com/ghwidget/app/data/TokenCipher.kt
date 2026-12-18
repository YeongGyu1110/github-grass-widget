package com.ghwidget.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.InvalidKeyException
import java.security.KeyStore
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 로그인 토큰을 암호화해 저장한다 (AES-256-GCM). 비공개 저장소를 읽을 수 있는 토큰이라 평문으로 두지 않는다.
 * 키는 Android Keystore 가 갖고 있어 앱의 파일만 빼내서는 토큰을 풀 수 없다.
 * 화면이 꺼진 동안에도 동기화하므로 잠금 해제를 요구하지 않는다
 */
internal object TokenCipher {
    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "login-token"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** 키를 준다. 없을 때 create 면 새로 만들고 아니면 null. 테스트에는 Keystore 가 없어 바꿔 넣는다 */
    internal var key: (create: Boolean) -> SecretKey? = ::keystoreKey

    fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key(true))
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    /**
     * 풀 수 없는 값이면 null (키가 없어졌거나 값이 망가짐: 다시 로그인해야 한다).
     * Keystore 가 잠깐 응답하지 않는 것처럼 나중에는 될 수 있는 오류는 그대로 던진다
     */
    fun decrypt(text: String): String? {
        val key = key(false) ?: return null
        return try {
            val bytes = Base64.decode(text, Base64.NO_WRAP)
            if (bytes.size <= IV_BYTES) return null
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
        } catch (e: IllegalArgumentException) {
            null
        } catch (e: AEADBadTagException) {
            null
        } catch (e: InvalidKeyException) {
            null
        }
    }

    @Synchronized
    private fun keystoreKey(create: Boolean): SecretKey? {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }
}
