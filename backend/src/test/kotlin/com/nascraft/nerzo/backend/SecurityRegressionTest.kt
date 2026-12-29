package com.nascraft.nerzo.backend

import com.nascraft.nerzo.backend.auth.AuthConfig
import com.nascraft.nerzo.backend.auth.LogoutRequest
import com.nascraft.nerzo.backend.auth.OtpSmsGateway
import com.nascraft.nerzo.backend.auth.SendOtpRequest
import com.nascraft.nerzo.backend.auth.StepUpRequest
import com.nascraft.nerzo.backend.auth.StepUpResponse
import com.nascraft.nerzo.backend.auth.TokenPairResponse
import com.nascraft.nerzo.backend.auth.VerifyOtpRequest
import com.nascraft.nerzo.backend.db.ShopsTable
import com.nascraft.nerzo.backend.model.*
import com.nascraft.nerzo.backend.payments.CreateSubscriptionOrderRequest
import com.nascraft.nerzo.backend.payments.CreateSubscriptionOrderResponse
import com.nascraft.nerzo.backend.payments.GatewayOrderResult
import com.nascraft.nerzo.backend.payments.GatewayPaymentSnapshot
import com.nascraft.nerzo.backend.payments.PaymentConfig
import com.nascraft.nerzo.backend.payments.RazorpayGateway
import com.nascraft.nerzo.backend.payments.RazorpaySignatureVerifier
import com.nascraft.nerzo.backend.payments.VerifySubscriptionPaymentRequest
import com.nascraft.nerzo.backend.security.ApiSecurityConfig
import com.nascraft.nerzo.backend.security.HmacRequestVerifier
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecurityRegressionTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun authPrivilegeEscalationOtpLockoutCrossShopAndRevocationWork() = testApplication {
        val hmacSecret = "regression-hmac-secret-at-least-32-chars!"
        application {
            nerzoModule(
                jdbcUrl = "jdbc:h2:mem:secreg1_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = AuthConfig(jwtSecret = "test-secret-key-at-least-32-chars-long!"),
                smsGateway = object : OtpSmsGateway {
                    override suspend fun sendOtp(e164Phone: String, otp: String) = true
                },
                otpGenerator = { "314159" },
                apiSecurityConfig = ApiSecurityConfig(hmacSigningSecret = hmacSecret)
            )
        }

        // Unknown non-bootstrap shop cannot be seeded anonymously
        val unknownSnap = client.get("/api/v1/shops/RANDOM99/snapshot")
        assertEquals(HttpStatusCode.NotFound, unknownSnap.status)

        // Malformed shop code with whitespace fails validation
        val badCode = client.get("/api/v1/shops/NEAR%20FLOW/snapshot")
        assertEquals(HttpStatusCode.BadRequest, badCode.status)

        // Owner claims NERZO first
        assertEquals(HttpStatusCode.OK, client.get("/api/v1/shops/NERZO/snapshot").status)
        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840010001", "NERZO")))
        }
        val ownerVerify = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840010001", "314159", "NERZO", "OWNER")))
        }
        assertEquals(HttpStatusCode.OK, ownerVerify.status)
        val ownerTokens = json.decodeFromString<TokenPairResponse>(ownerVerify.bodyAsText())

        // Attacker tries to claim OWNER on the same already-owned shop -> 403 Forbidden
        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840010002", "NERZO")))
        }
        val stealOwner = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840010002", "314159", "NERZO", "OWNER")))
        }
        assertEquals(HttpStatusCode.Forbidden, stealOwner.status)

        // OTP sent for NERZO cannot verify against SHOPB -> 401
        val wrongShopVerify = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840010002", "314159", "SHOPB", "CUSTOMER")))
        }
        assertEquals(HttpStatusCode.Unauthorized, wrongShopVerify.status)

        // 5 wrong OTP attempts burn the challenge so the valid OTP no longer works
        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840010003", "NERZO")))
        }
        repeat(5) {
            val bad = client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest("9840010003", "000000", "NERZO", "CUSTOMER")))
            }
            assertEquals(HttpStatusCode.Unauthorized, bad.status)
        }
        val lockedOut = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840010003", "314159", "NERZO", "CUSTOMER")))
        }
        assertEquals(HttpStatusCode.Unauthorized, lockedOut.status)

        // step-up rejects biometricVerified = false
        val badStepUp = client.post("/api/v1/auth/step-up") {
            header(HttpHeaders.Authorization, "Bearer ${ownerTokens.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StepUpRequest(biometricVerified = false)))
        }
        assertEquals(HttpStatusCode.Forbidden, badStepUp.status)

        // Owner invites a DELIVERY partner via /staff -> invited phone can log in as DELIVERY, uninvited phone is rejected
        val inviteDelivery = client.post("/api/v1/shops/NERZO/staff") {
            header(HttpHeaders.Authorization, "Bearer ${ownerTokens.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(AddStaffRequest(name = "Karthik", phone = "9840010099", role = "DELIVERY")))
        }
        assertEquals(HttpStatusCode.OK, inviteDelivery.status)

        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840010099", "NERZO")))
        }
        val deliveryLogin = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840010099", "314159", "NERZO", "DELIVERY")))
        }
        assertEquals(HttpStatusCode.OK, deliveryLogin.status)
        val deliveryTokens = json.decodeFromString<TokenPairResponse>(deliveryLogin.bodyAsText())
        assertEquals("DELIVERY", deliveryTokens.role)

        // Uninvited phone cannot claim DELIVERY
        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840010088", "NERZO")))
        }
        val uninvitedDelivery = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest("9840010088", "314159", "NERZO", "DELIVERY")))
        }
        assertEquals(HttpStatusCode.Forbidden, uninvitedDelivery.status)

        // Victim customer logs in
        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest("9840010004", "NERZO")))
        }
        val custTokens = json.decodeFromString<TokenPairResponse>(
            client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest("9840010004", "314159", "NERZO", "CUSTOMER")))
            }.bodyAsText()
        )

        // Owner trying to logout with Customer's refreshToken cannot revoke Owner or Customer across users
        client.post("/api/v1/auth/logout") {
            header(HttpHeaders.Authorization, "Bearer ${ownerTokens.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LogoutRequest(refreshToken = custTokens.refreshToken)))
        }
        // Customer's JWT is STILL valid!
        val custSnapStillOk = client.get("/api/v1/shops/NERZO/snapshot") {
            header(HttpHeaders.Authorization, "Bearer ${custTokens.accessToken}")
        }
        assertEquals(HttpStatusCode.OK, custSnapStillOk.status)

        // Customer logging out revokes customer's own JWT immediately via RevokedSessionsTable
        val custLogout = client.post("/api/v1/auth/logout") {
            header(HttpHeaders.Authorization, "Bearer ${custTokens.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LogoutRequest()))
        }
        assertEquals(HttpStatusCode.OK, custLogout.status)

        val revokedJwtUse = client.put("/api/v1/shops/NERZO/customers/cust_me") {
            header(HttpHeaders.Authorization, "Bearer ${custTokens.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateCustomerRequest("Test", "9840010004", "Road")))
        }
        assertEquals(HttpStatusCode.Unauthorized, revokedJwtUse.status)
    }

    @Test
    fun idorPriceTamperingReadOnlyLockoutWebhookRefundAndBodyCapWork() = testApplication {
        val hmacSecret = "regression2-hmac-secret-at-least-32chars"
        val paymentSecret = "rzp-regression-secret-123456"
        val webhookSecret = "whsec-regression-123456"
        application {
            nerzoModule(
                jdbcUrl = "jdbc:h2:mem:secreg2_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = AuthConfig(jwtSecret = "test-secret-key-at-least-32-chars-long!"),
                smsGateway = object : OtpSmsGateway {
                    override suspend fun sendOtp(e164Phone: String, otp: String) = true
                },
                otpGenerator = { "987654" },
                paymentConfig = PaymentConfig(
                    merchantId = "nerzo_merchant_live",
                    razorpayKeyId = "rzp_test_reg",
                    razorpayKeySecret = paymentSecret,
                    webhookSecret = webhookSecret
                ),
                razorpayGateway = object : RazorpayGateway {
                    override suspend fun createOrder(amountPaise: Long, currency: String, receipt: String, notes: Map<String, String>) =
                        GatewayOrderResult("order_reg_001")

                    override suspend fun fetchPayment(paymentId: String, expectedOrderId: String, expectedAmountPaise: Long) =
                        GatewayPaymentSnapshot(paymentId, expectedOrderId, expectedAmountPaise, "INR", "captured", "tok_reg_1")
                },
                apiSecurityConfig = ApiSecurityConfig(hmacSigningSecret = hmacSecret)
            )
        }

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/shops/NERZO/snapshot").status)

        suspend fun issueJwt(phone: String, shopCode: String, role: String): String {
            client.post("/api/v1/auth/otp/send") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SendOtpRequest(phone, shopCode)))
            }
            val verify = client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest(phone, "987654", shopCode, role)))
            }
            return json.decodeFromString<TokenPairResponse>(verify.bodyAsText()).accessToken
        }

        val custAJwt = issueJwt("9840020001", "NERZO", "CUSTOMER")
        val custBJwt = issueJwt("9840020002", "NERZO", "CUSTOMER")
        val ownerNearJwt = issueJwt("9840020003", "NERZO", "OWNER")
        val ownerOtherJwt = issueJwt("9840020004", "OTHER99", "OWNER")

        // Customer A CANNOT spoof another customerId (403 Forbidden)
        val spoofedCust = client.post("/api/v1/shops/NERZO/orders") {
            header(HttpHeaders.Authorization, "Bearer $custAJwt")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PlaceOrderRequest(
                        customerId = "cust_someone_else",
                        items = listOf(OrderItemDto("prod_20l_can", BilingualTextDto("Can", "Can"), unitPriceInr = 40, quantity = 1)),
                        paymentMode = "CASH_ON_DELIVERY",
                        slotEn = "Morning",
                        slotTa = "காலை"
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.Forbidden, spoofedCust.status)

        // Customer A places own order with forged unitPriceInr = 1; server MUST compute catalog price (40 * 2 = 80)
        val placeA = client.post("/api/v1/shops/NERZO/orders") {
            header(HttpHeaders.Authorization, "Bearer $custAJwt")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PlaceOrderRequest(
                        customerId = "cust_me",
                        items = listOf(OrderItemDto("prod_20l_can", BilingualTextDto("Can", "Can"), unitPriceInr = 1, quantity = 2)),
                        paymentMode = "CASH_ON_DELIVERY",
                        slotEn = "Morning",
                        slotTa = "காலை"
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.Created, placeA.status)
        val snapA = json.decodeFromString<ShopSnapshotDto>(placeA.bodyAsText())
        val orderA = snapA.orders.first()
        assertEquals(80, orderA.totalInr)

        // Customer B CANNOT cancel Customer A's order (403 Forbidden)
        val cancelByB = client.post("/api/v1/orders/${orderA.id}/cancel") {
            header(HttpHeaders.Authorization, "Bearer $custBJwt")
        }
        assertEquals(HttpStatusCode.Forbidden, cancelByB.status)

        // Customer A CANNOT mark own order as delivered (403 insufficient scope)
        val deliverByCust = client.post("/api/v1/orders/${orderA.id}/deliver") {
            header(HttpHeaders.Authorization, "Bearer $custAJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(DeliverOrderRequest(0, 80)))
        }
        assertEquals(HttpStatusCode.Forbidden, deliverByCust.status)

        // Cross-tenant OTHER99 owner CANNOT cancel NERZO order (404)
        val crossTenantCancel = client.post("/api/v1/orders/${orderA.id}/cancel") {
            header(HttpHeaders.Authorization, "Bearer $ownerOtherJwt")
        }
        assertEquals(HttpStatusCode.NotFound, crossTenantCancel.status)

        // Step-up token for NERZO owner
        val stepUpJwt = json.decodeFromString<StepUpResponse>(
            client.post("/api/v1/auth/step-up") {
                header(HttpHeaders.Authorization, "Bearer $ownerNearJwt")
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(StepUpRequest(biometricVerified = true)))
            }.bodyAsText()
        ).stepUpToken

        // Owner pays & activates growth monthly via Razorpay
        val orderPath = "/api/v1/payments/razorpay/order"
        val orderBody = json.encodeToString(CreateSubscriptionOrderRequest("growth", isAnnual = false))
        val oTs = System.currentTimeMillis()
        val oNonce = "reg-o-${System.nanoTime()}"
        val orderDto = json.decodeFromString<CreateSubscriptionOrderResponse>(
            client.post(orderPath) {
                header(HttpHeaders.Authorization, "Bearer $stepUpJwt")
                header("Idempotency-Key", "reg-idem-1")
                header(HmacRequestVerifier.HEADER_TIMESTAMP, oTs.toString())
                header(HmacRequestVerifier.HEADER_NONCE, oNonce)
                header(HmacRequestVerifier.HEADER_SIGNATURE, HmacRequestVerifier.sign("POST", orderPath, oTs, oNonce, orderBody, hmacSecret))
                contentType(ContentType.Application.Json)
                setBody(orderBody)
            }.bodyAsText()
        )

        val verifyPath = "/api/v1/payments/razorpay/verify"
        val payId = "pay_reg_001"
        val verifyBody = json.encodeToString(
            VerifySubscriptionPaymentRequest(
                razorpayOrderId = orderDto.razorpayOrderId,
                razorpayPaymentId = payId,
                razorpaySignature = RazorpaySignatureVerifier.hmacSha256Hex("${orderDto.razorpayOrderId}|$payId", paymentSecret),
                merchantId = orderDto.merchantId,
                amountPaise = orderDto.amountPaise
            )
        )
        val vTs = System.currentTimeMillis()
        val vNonce = "reg-v-${System.nanoTime()}"
        assertEquals(
            HttpStatusCode.OK,
            client.post(verifyPath) {
                header(HttpHeaders.Authorization, "Bearer $stepUpJwt")
                header("Idempotency-Key", "reg-idem-2")
                header(HmacRequestVerifier.HEADER_TIMESTAMP, vTs.toString())
                header(HmacRequestVerifier.HEADER_NONCE, vNonce)
                header(HmacRequestVerifier.HEADER_SIGNATURE, HmacRequestVerifier.sign("POST", verifyPath, vTs, vNonce, verifyBody, hmacSecret))
                contentType(ContentType.Application.Json)
                setBody(verifyBody)
            }.status
        )

        // Webhook payment.refunded revokes subscription back to read-only
        val refundWebhook = """{"event":"payment.refunded","payload":{"payment":{"entity":{"id":"$payId","order_id":"${orderDto.razorpayOrderId}"}}}}"""
        val whSig = RazorpaySignatureVerifier.hmacSha256Hex(refundWebhook, webhookSecret)
        val wh1 = client.post("/api/v1/payments/razorpay/webhook") {
            header("X-Razorpay-Signature", whSig)
            header("X-Razorpay-Event-Id", "evt_refund_001")
            setBody(refundWebhook)
        }
        assertEquals(HttpStatusCode.OK, wh1.status)
        assertTrue(wh1.bodyAsText().contains("accepted"))

        // Duplicate event id ignored idempotently
        val wh2 = client.post("/api/v1/payments/razorpay/webhook") {
            header("X-Razorpay-Signature", whSig)
            header("X-Razorpay-Event-Id", "evt_refund_001")
            setBody(refundWebhook)
        }
        assertEquals(HttpStatusCode.OK, wh2.status)
        assertTrue(wh2.bodyAsText().contains("duplicate_ignored"))

        // Verify shop is now read-only -> order placement rejected with 403 Forbidden
        val blockedOrder = client.post("/api/v1/shops/NERZO/orders") {
            header(HttpHeaders.Authorization, "Bearer $custAJwt")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PlaceOrderRequest(
                        customerId = snapA.activeCustomerId,
                        items = listOf(OrderItemDto("prod_20l_can", BilingualTextDto("Can", "Can"), 40, 1)),
                        paymentMode = "CASH_ON_DELIVERY",
                        slotEn = "Morning",
                        slotTa = "காலை"
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.Forbidden, blockedOrder.status)
        assertTrue(blockedOrder.bodyAsText().contains("read-only", ignoreCase = true))

        // HmacRequestVerifier bad signature must not burn the nonce
        val testVerifier = HmacRequestVerifier(hmacSecret)
        val tsNow = System.currentTimeMillis()
        val goodSig = HmacRequestVerifier.sign("POST", "/api/v1/shops/NERZO/read-only", tsNow, "shared-nonce-01", "{}", hmacSecret)
        assertFalse(testVerifier.verify("POST", "/api/v1/shops/NERZO/read-only", tsNow.toString(), "shared-nonce-01", "0".repeat(64), "{}").first)
        assertTrue(testVerifier.verify("POST", "/api/v1/shops/NERZO/read-only", tsNow.toString(), "shared-nonce-01", goodSig, "{}").first)

        // Oversized payload > 128 KB rejected with 413 Payload Too Large
        val hugePayload = "x".repeat(140_000)
        val hugeRes = client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(hugePayload)
        }
        assertEquals(HttpStatusCode.PayloadTooLarge, hugeRes.status)
    }
}
