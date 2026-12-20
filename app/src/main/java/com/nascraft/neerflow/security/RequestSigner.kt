package com.nascraft.neerflow.security

import java.security.MessageDigest
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Generates canonical HMAC-SHA256 request signatures with timestamp + single-use nonce
 * for critical payment, subscription, and ledger mutation endpoints.
 */
object ApiRequestSigner {
    const val HEADER_TIMESTAMP = "X-NearFlow-Timestamp"
    const val HEADER_NONCE = "X-NearFlow-Nonce"
    const val HEADER_SIGNATURE = "X-NearFlow-Signature"

    private val criticalCustomerPaymentRegex = Regex("^/api/v1/shops/[^/]+/customers/[^/]+/payments/?$")

    fun isCriticalEndpoint(path: String): Boolean {
        val clean = path.substringBefore("?").let { if (it.startsWith("/")) it else "/$it" }
        return clean.startsWith("/api/v1/payments/") ||
            clean.endsWith("/subscription/upgrade") ||
            clean.endsWith("/read-only") ||
            criticalCustomerPaymentRegex.matches(clean)
    }

    fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    fun hmacSha256Hex(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun signedHeaders(
        method: String,
        path: String,
        body: String,
        secret: String,
        timestampMs: Long = System.currentTimeMillis(),
        nonce: String = UUID.randomUUID().toString()
    ): Map<String, String> {
        val cleanPath = path.substringBefore("?").let { if (it.startsWith("/")) it else "/$it" }
        val canonical = "${method.uppercase()}\n$cleanPath\n$timestampMs\n$nonce\n${sha256Hex(body)}"
        val signature = hmacSha256Hex(canonical, secret)
        return mapOf(
            HEADER_TIMESTAMP to timestampMs.toString(),
            HEADER_NONCE to nonce,
            HEADER_SIGNATURE to signature
        )
    }
}
