package com.jehutyx.apps.xpidermetal.data.backup

import kotlinx.serialization.Serializable
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** All in Base64. */
@Serializable
data class EncryptedText(val salt: String, val iv: String, val data: String, val rounds: Int)

/** Encrypts with a password, because the key of the phone is not in another one. */
object BackupCipher {
    const val MIN_PASSWORD = 8
    private const val ROUNDS = 310_000
    private const val MAX_ROUNDS = 5_000_000
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128

    fun encrypt(text: String, password: String): EncryptedText {
        val random = SecureRandom()
        val salt = ByteArray(16).also(random::nextBytes)
        val iv = ByteArray(12).also(random::nextBytes)
        val data = cipher(Cipher.ENCRYPT_MODE, password, salt, iv, ROUNDS).doFinal(text.toByteArray())
        val base64 = Base64.getEncoder()
        return EncryptedText(base64.encodeToString(salt), base64.encodeToString(iv), base64.encodeToString(data), ROUNDS)
    }

    /** Null if the password is another one, or the file was changed. */
    fun decrypt(encrypted: EncryptedText, password: String): String? {
        if (password.isEmpty() || encrypted.rounds !in 1..MAX_ROUNDS) return null
        return try {
            val base64 = Base64.getDecoder()
            val cipher = cipher(
                Cipher.DECRYPT_MODE, password, base64.decode(encrypted.salt), base64.decode(encrypted.iv), encrypted.rounds
            )
            String(cipher.doFinal(base64.decode(encrypted.data)))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun cipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray, rounds: Int): Cipher {
        val spec = PBEKeySpec(password.toCharArray(), salt, rounds, KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
        }
    }
}
