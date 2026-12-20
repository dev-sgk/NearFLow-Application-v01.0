package com.nascraft.nearflow.backend

import com.nascraft.nearflow.backend.auth.AuthConfig
import com.nascraft.nearflow.backend.auth.OtpSmsGateway
import com.nascraft.nearflow.backend.auth.SendOtpRequest
import com.nascraft.nearflow.backend.auth.StepUpRequest
import com.nascraft.nearflow.backend.auth.StepUpResponse
import com.nascraft.nearflow.backend.auth.TokenPairResponse
import com.nascraft.nearflow.backend.auth.VerifyOtpRequest
import com.nascraft.nearflow.backend.model.*
import com.nascraft.nearflow.backend.payments.CreateSubscriptionOrderRequest
import com.nascraft.nearflow.backend.payments.CreateSubscriptionOrderResponse
import com.nascraft.nearflow.backend.payments.PaymentConfig
import com.nascraft.nearflow.backend.payments.RazorpaySignatureVerifier
import com.nascraft.nearflow.backend.payments.VerifySubscriptionPaymentRequest
import com.nascraft.nearflow.backend.security.ApiSecurityConfig
import com.nascraft.nearflow.backend.security.HmacRequestVerifier
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.testing.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NearFlowApiTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun healthAndFullCrossRoleOrderDeliveryBillingFlowWork() = testApplication {
        val hmacSecret = "test-api-hmac-secret-256-bits-long!!"
        val paymentSecret = "nearflow-test-rzp-secret-123456"
        application {
            nearFlowModule(
                jdbcUrl = "jdbc:h2:mem:nearflow_test_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = AuthConfig(jwtSecret = "test-secret-key-at-least-32-chars-long!"),
                smsGateway = object : OtpSmsGateway {
                    override suspend fun sendOtp(e164Phone: String, otp: String) = true
                },
                otpGenerator = { "224466" },
                paymentConfig = PaymentConfig(razorpayKeySecret = paymentSecret),
                apiSecurityConfig = ApiSecurityConfig(hmacSigningSecret = hmacSecret)
            )
        }

        val healthRes = client.get("/health")
        assertEquals(HttpStatusCode.OK, healthRes.status)
        val health = json.decodeFromString<HealthResponse>(healthRes.bodyAsText())
        assertEquals("ok", health.status)

        // Fetch fresh shop snapshot (public customer browse returns catalog only, no PII/orders)
        val snapRes = client.get("/api/v1/shops/NEARFLOW/snapshot")
        assertEquals(HttpStatusCode.OK, snapRes.status)
        val initial = json.decodeFromString<ShopSnapshotDto>(snapRes.bodyAsText())
        assertEquals("NEARFLOW", initial.shop.code)
        assertEquals(5, initial.products.size)
        assertTrue(initial.orders.isEmpty())
        assertTrue(initial.customers.isEmpty())

        suspend fun issueJwt(phone: String, role: String): String {
            client.post("/api/v1/auth/otp/send") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SendOtpRequest(phone, "NEARFLOW")))
            }
            val verify = client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest(phone, "224466", "NEARFLOW", role)))
            }
            return json.decodeFromString<TokenPairResponse>(verify.bodyAsText()).accessToken
        }

        val customerJwt = issueJwt("9840011001", "CUSTOMER")
        val ownerJwt = issueJwt("9840022002", "OWNER")

        val stepUpRes = client.post("/api/v1/auth/step-up") {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StepUpRequest(biometricVerified = true)))
        }
        assertEquals(HttpStatusCode.OK, stepUpRes.status)
        val ownerStepUpJwt = json.decodeFromString<StepUpResponse>(stepUpRes.bodyAsText()).stepUpToken

        val canProd = initial.products.first { it.id == "prod_20l_can" }

        // Customer places Month-End Credit order with Bearer JWT (write:orders)
        val placeRes = client.post("/api/v1/shops/NEARFLOW/orders") {
            header(HttpHeaders.Authorization, "Bearer $customerJwt")
            contentType(ContentType.Application.Json)
            setBody(
                json.encodeToString(
                    PlaceOrderRequest(
                        customerId = initial.activeCustomerId,
                        items = listOf(OrderItemDto(canProd.id, canProd.name, canProd.priceInr, 3)),
                        paymentMode = "MONTH_END_CREDIT",
                        slotEn = "Morning 7–9 AM",
                        slotTa = "காலை 7–9 மணி",
                        deliveryAddress = "22 Anna Salai"
                    )
                )
            )
        }
        assertEquals(HttpStatusCode.Created, placeRes.status)
        val afterOrder = json.decodeFromString<ShopSnapshotDto>(placeRes.bodyAsText())
        assertEquals(1, afterOrder.orders.size)
        val placedOrder = afterOrder.orders.first()
        assertEquals(120, afterOrder.customers.first().outstandingBalanceInr)

        // Owner / Delivery marks delivered with 2 empty cans returned (write:deliveries)
        val deliverRes = client.post("/api/v1/orders/${placedOrder.id}/deliver") {
            header(HttpHeaders.Authorization, "Bearer $ownerJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(DeliverOrderRequest(emptyCansReturned = 2, cashCollectedInr = 0)))
        }
        assertEquals(HttpStatusCode.OK, deliverRes.status)
        val afterDeliver = json.decodeFromString<ShopSnapshotDto>(deliverRes.bodyAsText())
        assertEquals("DELIVERED", afterDeliver.orders.first().status)
        assertEquals(1, afterDeliver.customers.first().emptyCansHeld)
        assertEquals(canProd.stockCount - 3, afterDeliver.products.first { it.id == canProd.id }.stockCount)

        // Owner records payment (HMAC-SHA256 + Step-Up token)
        val payPath = "/api/v1/shops/NEARFLOW/customers/${initial.activeCustomerId}/payments"
        val payBody = json.encodeToString(RecordPaymentRequest(amountInr = 120, channel = "UPI"))
        val payTs = System.currentTimeMillis()
        val payNonce = "nonce-pay-${System.nanoTime()}"
        val paySig = HmacRequestVerifier.sign("POST", payPath, payTs, payNonce, payBody, hmacSecret)

        val payRes = client.post(payPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, payTs.toString())
            header(HmacRequestVerifier.HEADER_NONCE, payNonce)
            header(HmacRequestVerifier.HEADER_SIGNATURE, paySig)
            contentType(ContentType.Application.Json)
            setBody(payBody)
        }
        assertEquals(HttpStatusCode.OK, payRes.status)
        val afterPay = json.decodeFromString<ShopSnapshotDto>(payRes.bodyAsText())
        assertEquals(0, afterPay.customers.first().outstandingBalanceInr)

        // Direct unpaid upgrade MUST fail with 402 Payment Required
        val upgPath = "/api/v1/shops/NEARFLOW/subscription/upgrade"
        val upgBody = json.encodeToString(UpgradeSubscriptionRequest(planId = "growth", isAnnual = true))
        val upgTs1 = System.currentTimeMillis()
        val upgNonce1 = "nonce-upg1-${System.nanoTime()}"
        val upgSig1 = HmacRequestVerifier.sign("POST", upgPath, upgTs1, upgNonce1, upgBody, hmacSecret)
        val unpaidUpgradeRes = client.post(upgPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, upgTs1.toString())
            header(HmacRequestVerifier.HEADER_NONCE, upgNonce1)
            header(HmacRequestVerifier.HEADER_SIGNATURE, upgSig1)
            contentType(ContentType.Application.Json)
            setBody(upgBody)
        }
        assertEquals(HttpStatusCode.PaymentRequired, unpaidUpgradeRes.status)

        // Verified Razorpay payment activates subscription & unlocks /subscription/upgrade
        val rzpOrderPath = "/api/v1/payments/razorpay/order"
        val rzpOrderBody = json.encodeToString(CreateSubscriptionOrderRequest("growth", isAnnual = true))
        val oTs = System.currentTimeMillis()
        val oNonce = "nonce-rzp-o-${System.nanoTime()}"
        val oRes = client.post(rzpOrderPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header("Idempotency-Key", "idem-api-order-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, oTs.toString())
            header(HmacRequestVerifier.HEADER_NONCE, oNonce)
            header(HmacRequestVerifier.HEADER_SIGNATURE, HmacRequestVerifier.sign("POST", rzpOrderPath, oTs, oNonce, rzpOrderBody, hmacSecret))
            contentType(ContentType.Application.Json)
            setBody(rzpOrderBody)
        }
        assertEquals(HttpStatusCode.Created, oRes.status)
        val createdOrder = json.decodeFromString<CreateSubscriptionOrderResponse>(oRes.bodyAsText())

        val rzpVerifyPath = "/api/v1/payments/razorpay/verify"
        val rzpPayId = "pay_api_test_001"
        val rzpSig = RazorpaySignatureVerifier.hmacSha256Hex("${createdOrder.razorpayOrderId}|$rzpPayId", paymentSecret)
        val rzpVerifyBody = json.encodeToString(
            VerifySubscriptionPaymentRequest(
                razorpayOrderId = createdOrder.razorpayOrderId,
                razorpayPaymentId = rzpPayId,
                razorpaySignature = rzpSig,
                merchantId = createdOrder.merchantId,
                amountPaise = createdOrder.amountPaise
            )
        )
        val vTs = System.currentTimeMillis()
        val vNonce = "nonce-rzp-v-${System.nanoTime()}"
        val vRes = client.post(rzpVerifyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header("Idempotency-Key", "idem-api-verify-1")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, vTs.toString())
            header(HmacRequestVerifier.HEADER_NONCE, vNonce)
            header(HmacRequestVerifier.HEADER_SIGNATURE, HmacRequestVerifier.sign("POST", rzpVerifyPath, vTs, vNonce, rzpVerifyBody, hmacSecret))
            contentType(ContentType.Application.Json)
            setBody(rzpVerifyBody)
        }
        assertEquals(HttpStatusCode.OK, vRes.status)

        val upgTs = System.currentTimeMillis()
        val upgNonce = "nonce-upg-${System.nanoTime()}"
        val upgSig = HmacRequestVerifier.sign("POST", upgPath, upgTs, upgNonce, upgBody, hmacSecret)

        val upgradeRes = client.post(upgPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, upgTs.toString())
            header(HmacRequestVerifier.HEADER_NONCE, upgNonce)
            header(HmacRequestVerifier.HEADER_SIGNATURE, upgSig)
            contentType(ContentType.Application.Json)
            setBody(upgBody)
        }
        assertEquals(HttpStatusCode.OK, upgradeRes.status)
        val afterUpgrade = json.decodeFromString<ShopSnapshotDto>(upgradeRes.bodyAsText())
        assertFalse(afterUpgrade.shop.isReadOnly)
        assertEquals("Growth Annual", afterUpgrade.shop.subscriptionPlanName)
        assertEquals(365, afterUpgrade.shop.trialDaysRemaining)
    }
}
