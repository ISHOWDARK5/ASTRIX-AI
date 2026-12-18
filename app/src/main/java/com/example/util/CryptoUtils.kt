package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    private val secureRandom = SecureRandom()

    data class GeneratedApiKey(
        val plaintextKey: String,
        val keyHash: String,
        val keyPrefix: String,
    )

    data class GeneratedWebhookSecret(
        val plaintextSecret: String,
        val secretHash: String,
        val secretPrefix: String,
    )

    fun generateAstrixApiKey(): GeneratedApiKey {
        val sb = StringBuilder("astrix_live_")
        repeat(32) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        val plaintext = sb.toString()
        val hash = sha256Hex(plaintext)
        val prefix = plaintext.take(18) + "..."
        return GeneratedApiKey(
            plaintextKey = plaintext,
            keyHash = hash,
            keyPrefix = prefix,
        )
    }

    fun generateWebhookSecret(): GeneratedWebhookSecret {
        val sb = StringBuilder("whsec_")
        repeat(32) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        val plaintext = sb.toString()
        return GeneratedWebhookSecret(
            plaintextSecret = plaintext,
            secretHash = sha256Hex(plaintext),
            secretPrefix = plaintext.take(12) + "...",
        )
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun hmacSha256Hex(secret: String, data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val bytes = mac.doFinal(data.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun buildWebhookSignatureHeader(
        secret: String,
        payload: String,
        timestampSeconds: Long = System.currentTimeMillis() / 1000L,
    ): String {
        val signedPayload = "$timestampSeconds.$payload"
        val signature = hmacSha256Hex(secret, signedPayload)
        return "t=$timestampSeconds,v1=$signature"
    }

    fun verifyWebhookSignature(
        secret: String,
        payload: String,
        signatureHeader: String,
    ): Boolean {
        if (secret.isBlank() || signatureHeader.isBlank()) return false
        val parts = signatureHeader.split(",").associate { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                part.substring(0, idx).trim() to part.substring(idx + 1).trim()
            } else {
                "" to ""
            }
        }
        val timestamp = parts["t"]?.takeIf { it.isNotBlank() } ?: return false
        val providedSig = parts["v1"]?.takeIf { it.isNotBlank() } ?: return false
        val expectedSig = hmacSha256Hex(secret, "$timestamp.$payload")
        return MessageDigest.isEqual(
            expectedSig.lowercase().toByteArray(Charsets.UTF_8),
            providedSig.lowercase().toByteArray(Charsets.UTF_8),
        )
    }
}
