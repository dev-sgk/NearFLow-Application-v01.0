package com.nascraft.nearflow.backend

import com.nascraft.nearflow.backend.auth.AuthConfig
import com.nascraft.nearflow.backend.auth.OtpSmsGateway
import com.nascraft.nearflow.backend.auth.SendOtpRequest
import com.nascraft.nearflow.backend.auth.StepUpRequest
import com.nascraft.nearflow.backend.auth.StepUpResponse
import com.nascraft.nearflow.backend.auth.TokenPairResponse
import com.nascraft.nearflow.backend.auth.VerifyOtpRequest
import com.nascraft.nearflow.backend.payments.CanonicalSubscriptionCatalog
import com.nascraft.nearflow.backend.payments.CreateSubscriptionOrderRequest
import com.nascraft.nearflow.backend.payments.CreateSubscriptionOrderResponse
import com.nascraft.nearflow.backend.payments.GatewayOrderResult
import com.nascraft.nearflow.backend.payments.GatewayPaymentSnapshot
import com.nascraft.nearflow.backend.payments.PaymentConfig
import com.nascraft.nearflow.backend.payments.PaymentRateLimiter
import com.nascraft.nearflow.backend.payments.RazorpayGateway
import com.nascraft.nearflow.backend.payments.RazorpaySignatureVerifier
import com.nascraft.nearflow.backend.payments.VerifySubscriptionPaymentRequest
import com.nascraft.nearflow.backend.payments.VerifySubscriptionPaymentResponse
import com.nascraft.nearflow.backend.security.ApiSecurityConfig
import com.nascraft.nearflow.backend.security.HmacRequestVerifier
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PaymentSecurityTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun paymentValidationIdempotencyHmacAndScopeChecksWork() = testApplication {
        var gatewayOrderCreateCalls = 0
        val paymentSecret = "rzp_test_secret_nearflow_123456"
        val webhookSecret = "whsec_test_nearflow_abcdef"
        val hmacSecret = "test-api-hmac-secret-256-bits-long!!"
        val paymentConfig = PaymentConfig(
            merchantId = "nearflow_merchant_live",
            razorpayKeyId = "rzp_test_key_123",
            razorpayKeySecret = paymentSecret,
            webhookSecret = webhookSecret,
            maxAttemptsPerHour = 10
        )
        val stubGateway = object : RazorpayGateway {
            override suspend fun createOrder(
                amountPaise: Long,
                currency: String,
                receipt: String,
                notes: Map<String, String>
            ): GatewayOrderResult {
                gatewayOrderCreateCalls++
                return GatewayOrderResult("order_rzp_001")
            }

            override suspend fun fetchPayment(
                paymentId: String,
                expectedOrderId: String,
                expectedAmountPaise: Long
            ): GatewayPaymentSnapshot = GatewayPaymentSnapshot(
                paymentId = paymentId,
                orderId = expectedOrderId,
                amountPaise = expectedAmountPaise,
                currency = "INR",
                status = "captured",
                tokenId = "tok_rzp_visa_9911"
            )
        }

        application {
            nearFlowModule(
                jdbcUrl = "jdbc:h2:mem:pay_test_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = AuthConfig(jwtSecret = "test-secret-key-at-least-32-chars-long!"),
                smsGateway = object : OtpSmsGateway {
                    override suspend fun sendOtp(e164Phone: String, otp: String) = true
                },
                otpGenerator = { "112233" },
                paymentConfig = paymentConfig,
                razorpayGateway = stubGateway,
                apiSecurityConfig = ApiSecurityConfig(hmacSigningSecret = hmacSecret)
            )
        }

        fun signHeaders(method: String, path: String, body: String): Triple<String, String, String> {
            val ts = System.currentTimeMillis()
            val nonce = "nonce-${System.nanoTime()}"
            val sig = HmacRequestVerifier.sign(method, path, ts, nonce, body, hmacSecret)
            return Triple(ts.toString(), nonce, sig)
        }

        suspend fun issueToken(phone: String, role: String): String {
            assertEquals(HttpStatusCode.OK, client.get("/api/v1/shops/NEARFLOW/snapshot").status)
        client.post("/api/v1/auth/otp/send") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SendOtpRequest(phone = phone, shopCode = "NEARFLOW")))
            }
            val res = client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest(phone = phone, otp = "112233", shopCode = "NEARFLOW", role = role)))
            }
            return json.decodeFromString<TokenPairResponse>(res.bodyAsText()).accessToken
        }

        suspend fun issueStepUpToken(accessJwt: String): String {
            val stepRes = client.post("/api/v1/auth/step-up") {
                header(HttpHeaders.Authorization, "Bearer $accessJwt")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(StepUpRequest(biometricVerified = true)))
            }
            assertEquals(HttpStatusCode.OK, stepRes.status)
            return json.decodeFromString<StepUpResponse>(stepRes.bodyAsText()).stepUpToken
        }

        // Ensure tenant shop exists in DB
        assertEquals(HttpStatusCode.OK, client.get("/api/v1/shops/NEARFLOW/snapshot").status)

        val customerJwt = issueToken("9840011111", "CUSTOMER")
        val ownerBaseJwt = issueToken("9840022222", "OWNER")
        val ownerJwt = issueStepUpToken(ownerBaseJwt)

        val orderPath = "/api/v1/payments/razorpay/order"
        val verifyPath = "/api/v1/payments/razorpay/verify"

        // 1. Customer JWT (no write:billing scope) -> 403 Forbidden
        val b1 = json.encodeToString(CreateSubscriptionOrderRequest("growth", isAnnual = false))
        val s1 = signHeaders("POST", orderPath, b1)
        val forbidden = client.post(orderPath) {
            header(HttpHeaders.Authorization, "Bearer $customerJwt")
            header("Idempotency-Key", "idem-cust-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s1.first)
            header(HmacRequestVerifier.HEADER_NONCE, s1.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s1.third)
            contentType(ContentType.Application.Json)
            setBody(b1)
        }
        assertEquals(HttpStatusCode.Forbidden, forbidden.status)

        // 2. Missing Idempotency-Key -> 400 Bad Request
        val s2 = signHeaders("POST", orderPath, b1)
        val noIdem = client.post(orderPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s2.first)
            header(HmacRequestVerifier.HEADER_NONCE, s2.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s2.third)
            contentType(ContentType.Application.Json)
            setBody(b1)
        }
        assertEquals(HttpStatusCode.BadRequest, noIdem.status)

        // 3. Client amount tampering -> 400 AMOUNT_TAMPERED
        val b3 = json.encodeToString(CreateSubscriptionOrderRequest("growth", isAnnual = false, clientExpectedPaise = 100L))
        val s3 = signHeaders("POST", orderPath, b3)
        val tamperedAmount = client.post(orderPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-tamper-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s3.first)
            header(HmacRequestVerifier.HEADER_NONCE, s3.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s3.third)
            contentType(ContentType.Application.Json)
            setBody(b3)
        }
        assertEquals(HttpStatusCode.BadRequest, tamperedAmount.status)

        // 4. Valid order creation returns server-canonical GST amount (999 + 180 GST = 117900 paise)
        val expectedGrowthPaise = CanonicalSubscriptionCatalog.resolvePrice("growth", false)!!.expectedAmountPaise
        assertEquals(117900L, expectedGrowthPaise)

        val s4 = signHeaders("POST", orderPath, b1)
        val orderRes1 = client.post(orderPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-order-growth-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s4.first)
            header(HmacRequestVerifier.HEADER_NONCE, s4.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s4.third)
            contentType(ContentType.Application.Json)
            setBody(b1)
        }
        assertEquals(HttpStatusCode.Created, orderRes1.status)
        val orderDto = json.decodeFromString<CreateSubscriptionOrderResponse>(orderRes1.bodyAsText())
        assertEquals(expectedGrowthPaise, orderDto.amountPaise)
        assertTrue(orderDto.tokenize)
        assertEquals(1, gatewayOrderCreateCalls)

        // 5. Idempotency replay with same key & payload returns cached response (gateway not called again)
        val s5 = signHeaders("POST", orderPath, b1)
        val orderReplay = client.post(orderPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-order-growth-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s5.first)
            header(HmacRequestVerifier.HEADER_NONCE, s5.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s5.third)
            contentType(ContentType.Application.Json)
            setBody(b1)
        }
        assertEquals(HttpStatusCode.Created, orderReplay.status)
        assertEquals(1, gatewayOrderCreateCalls)

        // Same key with DIFFERENT payload -> 409 Conflict
        val b5b = json.encodeToString(CreateSubscriptionOrderRequest("pro", isAnnual = true))
        val s5b = signHeaders("POST", orderPath, b5b)
        val orderConflict = client.post(orderPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-order-growth-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s5b.first)
            header(HmacRequestVerifier.HEADER_NONCE, s5b.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s5b.third)
            contentType(ContentType.Application.Json)
            setBody(b5b)
        }
        assertEquals(HttpStatusCode.Conflict, orderConflict.status)

        // 6. Verify rejects merchant mismatch (403) and bad signature (401)
        val validSig = RazorpaySignatureVerifier.hmacSha256Hex("order_rzp_001|pay_rzp_999", paymentSecret)
        val b6 = json.encodeToString(VerifySubscriptionPaymentRequest(
            razorpayOrderId = "order_rzp_001",
            razorpayPaymentId = "pay_rzp_999",
            razorpaySignature = validSig,
            merchantId = "rogue_merchant",
            amountPaise = expectedGrowthPaise
        ))
        val s6 = signHeaders("POST", verifyPath, b6)
        val badMerchant = client.post(verifyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-ver-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s6.first)
            header(HmacRequestVerifier.HEADER_NONCE, s6.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s6.third)
            contentType(ContentType.Application.Json)
            setBody(b6)
        }
        assertEquals(HttpStatusCode.Forbidden, badMerchant.status)

        val b7 = json.encodeToString(VerifySubscriptionPaymentRequest(
            razorpayOrderId = "order_rzp_001",
            razorpayPaymentId = "pay_rzp_999",
            razorpaySignature = "forged_signature",
            merchantId = "nearflow_merchant_live",
            amountPaise = expectedGrowthPaise
        ))
        val s7 = signHeaders("POST", verifyPath, b7)
        val badSig = client.post(verifyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-ver-2")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s7.first)
            header(HmacRequestVerifier.HEADER_NONCE, s7.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s7.third)
            contentType(ContentType.Application.Json)
            setBody(b7)
        }
        assertEquals(HttpStatusCode.Unauthorized, badSig.status)

        // 7. Valid verify activates plan & stores token_id
        val b8 = json.encodeToString(VerifySubscriptionPaymentRequest(
            razorpayOrderId = "order_rzp_001",
            razorpayPaymentId = "pay_rzp_999",
            razorpaySignature = validSig,
            merchantId = "nearflow_merchant_live",
            amountPaise = expectedGrowthPaise
        ))
        val s8 = signHeaders("POST", verifyPath, b8)
        val okVerify = client.post(verifyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-ver-3")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, s8.first)
            header(HmacRequestVerifier.HEADER_NONCE, s8.second)
            header(HmacRequestVerifier.HEADER_SIGNATURE, s8.third)
            contentType(ContentType.Application.Json)
            setBody(b8)
        }
        assertEquals(HttpStatusCode.OK, okVerify.status)
        val verifiedDto = json.decodeFromString<VerifySubscriptionPaymentResponse>(okVerify.bodyAsText())
        assertEquals("CAPTURED", verifiedDto.status)
        assertEquals("Growth Monthly", verifiedDto.planName)
        assertEquals("tok_rzp_visa_9911", verifiedDto.tokenId)

        // 8. Webhook signature check
        val webhookBody = """{"event":"payment.captured"}"""
        val whSig = RazorpaySignatureVerifier.hmacSha256Hex(webhookBody, webhookSecret)
        val whBad = client.post("/api/v1/payments/razorpay/webhook") {
            header("X-Razorpay-Signature", "invalid")
            setBody(webhookBody)
        }
        assertEquals(HttpStatusCode.Unauthorized, whBad.status)

        val whOk = client.post("/api/v1/payments/razorpay/webhook") {
            header("X-Razorpay-Signature", whSig)
            setBody(webhookBody)
        }
        assertEquals(HttpStatusCode.OK, whOk.status)
    }

    @Test
    fun paymentRateLimiterEnforcesMax10AttemptsPerHourPerUser() = testApplication {
        var nowMs = 1_000_000L
        val limiter = PaymentRateLimiter(maxAttempts = 10, windowMillis = 3_600_000L) { nowMs }

        repeat(10) {
            assertTrue(limiter.tryAcquire("shop_nearflow:usr_1").allowed)
        }
        val blocked = limiter.tryAcquire("shop_nearflow:usr_1")
        assertFalse(blocked.allowed)
        assertEquals(0, blocked.remaining)
        assertTrue(blocked.retryAfterSeconds > 0L)

        // Other user has independent bucket
        assertTrue(limiter.tryAcquire("shop_nearflow:usr_2").allowed)

        // Advances past 1-hour window -> resets cleanly
        nowMs += 3_600_001L
        assertTrue(limiter.tryAcquire("shop_nearflow:usr_1").allowed)

        // Verify HTTP 429 + Retry-After via Ktor route as well
        val hmacSecretRl = "test-api-hmac-secret-256-bits-long!!"
        application {
            nearFlowModule(
                jdbcUrl = "jdbc:h2:mem:pay_rl_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = AuthConfig(jwtSecret = "test-secret-key-at-least-32-chars-long!"),
                smsGateway = object : OtpSmsGateway {
                    override suspend fun sendOtp(e164Phone: String, otp: String) = true
                },
                otpGenerator = { "999999" },
                paymentRateLimiter = PaymentRateLimiter(maxAttempts = 10, windowMillis = 3_600_000L),
                apiSecurityConfig = ApiSecurityConfig(hmacSigningSecret = hmacSecretRl)
            )
        }
        assertEquals(HttpStatusCode.OK, client.get("/api/v1/shops/NEARFLOW/snapshot").status)
        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840033333", "NEARFLOW")))
        }
        val verify = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840033333", "999999", "NEARFLOW", "OWNER")))
        }
        val ownerBaseJwt = json.decodeFromString<TokenPairResponse>(verify.bodyAsText()).accessToken
        val stepRes = client.post("/api/v1/auth/step-up") {
            header(HttpHeaders.Authorization, "Bearer $ownerBaseJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StepUpRequest(biometricVerified = true)))
        }
        assertEquals(HttpStatusCode.OK, stepRes.status)
        val ownerJwt = json.decodeFromString<StepUpResponse>(stepRes.bodyAsText()).stepUpToken

        val rlOrderBody = json.encodeToString(CreateSubscriptionOrderRequest("starter", isAnnual = false))
        repeat(10) { idx ->
            val ts = System.currentTimeMillis()
            val nonce = "rl-nonce-$idx-${System.nanoTime()}"
            val sig = HmacRequestVerifier.sign("POST", "/api/v1/payments/razorpay/order", ts, nonce, rlOrderBody, hmacSecretRl)
            val res = client.post("/api/v1/payments/razorpay/order") {
                header(HttpHeaders.Authorization, "Bearer $ownerJwt")
                header("Idempotency-Key", "idem-rl-$idx")
                header(HmacRequestVerifier.HEADER_TIMESTAMP, ts.toString())
                header(HmacRequestVerifier.HEADER_NONCE, nonce)
                header(HmacRequestVerifier.HEADER_SIGNATURE, sig)
                contentType(ContentType.Application.Json)
                setBody(rlOrderBody)
            }
            assertEquals(HttpStatusCode.Created, res.status)
        }
        val ts11 = System.currentTimeMillis()
        val nonce11 = "rl-nonce-11-${System.nanoTime()}"
        val sig11 = HmacRequestVerifier.sign("POST", "/api/v1/payments/razorpay/order", ts11, nonce11, rlOrderBody, hmacSecretRl)
        val eleventh = client.post("/api/v1/payments/razorpay/order") {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            header("Idempotency-Key", "idem-rl-11")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, ts11.toString())
            header(HmacRequestVerifier.HEADER_NONCE, nonce11)
            header(HmacRequestVerifier.HEADER_SIGNATURE, sig11)
            contentType(ContentType.Application.Json)
            setBody(rlOrderBody)
        }
        assertEquals(HttpStatusCode.TooManyRequests, eleventh.status)
        assertNotNull(eleventh.headers[HttpHeaders.RetryAfter])
    }
}
