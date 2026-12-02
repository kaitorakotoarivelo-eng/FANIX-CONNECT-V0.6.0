package com.fanix.connect.core

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Chiffrement AES-256-GCM. La clé est dérivée du code famille (PBKDF2).
 * Un téléphone qui ne connaît pas le code ne peut ni lire ni écrire un message valide :
 * le chiffrement sert donc aussi d'authentification.
 */
object Crypto {
    private val rnd = SecureRandom()

    fun deriveKey(pin: String): SecretKeySpec {
        val spec = PBEKeySpec(pin.toCharArray(), "fanix-connect-v1".toByteArray(), 20000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }

    fun encrypt(key: SecretKeySpec, plain: ByteArray): ByteArray {
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return iv + c.doFinal(plain)
    }

    fun decrypt(key: SecretKeySpec, data: ByteArray): ByteArray? {
        return try {
            if (data.size < 12 + 16) return null
            val iv = data.copyOfRange(0, 12)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            c.doFinal(data, 12, data.size - 12)
        } catch (e: Exception) {
            null
        }
    }

    fun randomHex(bytes: Int): String {
        val b = ByteArray(bytes)
        rnd.nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }
}
