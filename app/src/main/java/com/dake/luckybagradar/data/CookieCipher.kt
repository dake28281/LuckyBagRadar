package com.dake.luckybagradar.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 登录态 Cookie 加密器：使用 Android Keystore 中不可导出的 AES-256-GCM 密钥加解密。
 *
 * - 密钥由系统 Keystore 生成并保管，应用只能通过句柄调用加解密，无法读取或导出密钥；
 * - 每次加密生成随机 IV，密文与 IV 一起做 Base64 后存储；
 * - 退出登录时销毁密钥并删除密文，确保旧密文无法再被解密；
 * - Keystore 不可用时返回 null，调用方不得回退为明文落盘（仅保留内存态）。
 */
class CookieCipher {

    /** Keystore 是否可用（不可用时调用方不得把 Cookie 写入磁盘） */
    val isAvailable: Boolean
        get() = runCatching {
            secretKey()
            true
        }.getOrDefault(false)

    fun encrypt(plain: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val iv = cipher.iv
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(1 + iv.size + body.size)
        payload[0] = iv.size.toByte()
        System.arraycopy(iv, 0, payload, 1, iv.size)
        System.arraycopy(body, 0, payload, 1 + iv.size, body.size)
        Base64.encodeToString(payload, Base64.NO_WRAP)
    }.getOrNull()

    fun decrypt(encoded: String): String? = runCatching {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        val ivSize = payload[0].toInt() and 0xFF
        require(ivSize in 1..(payload.size - 2))
        val iv = payload.copyOfRange(1, 1 + ivSize)
        val body = payload.copyOfRange(1 + ivSize, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, iv))
        String(cipher.doFinal(body), Charsets.UTF_8)
    }.getOrNull()

    /** 销毁 Keystore 中的密钥：旧密文将永久不可解密 */
    fun destroyKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(ALIAS)) keyStore.deleteEntry(ALIAS)
        }
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        synchronized(LOCK) {
            (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            generator.init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_SIZE_BITS)
                    .setUserAuthenticationRequired(false)
                    .build()
            )
            return generator.generateKey()
        }
    }

    companion object {
        private const val KEYSTORE = "AndroidKeyStore"
        private const val ALIAS = "luckybag_douyin_cookie_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val TAG_BITS = 128
        private const val KEY_SIZE_BITS = 256
        private val LOCK = Any()
    }
}
