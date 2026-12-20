package com.nascraft.neerflow

import com.nascraft.neerflow.security.ApiRequestSigner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestSignerTest {

    @Test
    fun detectsCriticalEndpointsAndProducesValidHmacHeaders() {
        assertTrue(ApiRequestSigner.isCriticalEndpoint("/api/v1/payments/razorpay/order"))
        assertTrue(ApiRequestSigner.isCriticalEndpoint("/api/v1/payments/razorpay/verify"))
        assertTrue(ApiRequestSigner.isCriticalEndpoint("/api/v1/shops/MAHESH20/subscription/upgrade"))
        assertTrue(ApiRequestSigner.isCriticalEndpoint("/api/v1/shops/MAHESH20/customers/c1/payments"))
        assertFalse(ApiRequestSigner.isCriticalEndpoint("/api/v1/shops/MAHESH20/snapshot"))
        assertFalse(ApiRequestSigner.isCriticalEndpoint("/api/v1/shops/MAHESH20/orders"))

        val headers = ApiRequestSigner.signedHeaders(
            method = "POST",
            path = "/api/v1/payments/razorpay/order",
            body = """{"planId":"growth"}""",
            secret = "test-secret",
            timestampMs = 1700000000000L,
            nonce = "nonce-123456"
        )
        assertEquals("1700000000000", headers[ApiRequestSigner.HEADER_TIMESTAMP])
        assertEquals("nonce-123456", headers[ApiRequestSigner.HEADER_NONCE])
        val sig = headers[ApiRequestSigner.HEADER_SIGNATURE]!!
        assertEquals(64, sig.length)
        assertTrue(sig.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
