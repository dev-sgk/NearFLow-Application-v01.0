package com.nascraft.nearflow.backend

import com.nascraft.nearflow.backend.auth.AuthConfig
import com.nascraft.nearflow.backend.auth.OtpSmsGateway
import com.nascraft.nearflow.backend.auth.SendOtpRequest
import com.nascraft.nearflow.backend.auth.StepUpRequest
import com.nascraft.nearflow.backend.auth.StepUpResponse
import com.nascraft.nearflow.backend.auth.TokenPairResponse
import com.nascraft.nearflow.backend.auth.VerifyOtpRequest
import com.nascraft.nearflow.backend.model.*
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
import kotlin.test.assertTrue

class ApiSecurityTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun oauthScopesTenantIsolationInputValidatorsAndHmacReplayProtectionWork() = testApplication {
        val hmacSecret = "nearflow-section4-hmac-secret-256bits"
        application {
            nearFlowModule(
                jdbcUrl = "jdbc:h2:mem:apisec_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = AuthConfig(jwtSecret = "test-secret-key-at-least-32-chars-long!"),
                smsGateway = object : OtpSmsGateway {
                    override suspend fun sendOtp(e164Phone: String, otp: String) = true
                },
                otpGenerator = { "777888" },
                apiSecurityConfig = ApiSecurityConfig(hmacSigningSecret = hmacSecret)
            )
        }

        assertEquals(HttpStatusCode.OK, client.get("/api/v1/shops/NEARFLOW/snapshot").status)

        suspend fun issueJwt(phone: String, shopCode: String, role: String): String {
            client.post("/api/v1/auth/otp/send") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SendOtpRequest(phone, shopCode)))
            }
            val verify = client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest(phone, "777888", shopCode, role)))
            }
            return json.decodeFromString<TokenPairResponse>(verify.bodyAsText()).accessToken
        }

        val customerJwt = issueJwt("9840044441", "NEARFLOW", "CUSTOMER")
        val ownerNearflowJwt = issueJwt("9840044442", "NEARFLOW", "OWNER")
        val ownerOtherShopJwt = issueJwt("9840044443", "OTHER20", "OWNER")

        val stepUpRes = client.post("/api/v1/auth/step-up") {
            header(HttpHeaders.Authorization, "Bearer $ownerNearflowJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StepUpRequest(biometricVerified = true)))
        }
        assertEquals(HttpStatusCode.OK, stepUpRes.status)
        val ownerStepUpJwt = json.decodeFromString<StepUpResponse>(stepUpRes.bodyAsText()).stepUpToken

        // 1. Centralized auth rejects unauthenticated mutation
        val unauthOrder = client.post("/api/v1/shops/NEARFLOW/orders") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(PlaceOrderRequest("cust_me", emptyList(), "CASH_ON_DELIVERY", "7-9", "7-9")))
        }
        assertEquals(HttpStatusCode.Unauthorized, unauthOrder.status)

        // 2. OAuth 2.0 scope check: Customer has write:address, lacks write:products
        val okAddress = client.put("/api/v1/shops/NEARFLOW/customers/cust_me") {
            header(HttpHeaders.Authorization, "Bearer $customerJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateCustomerRequest("Arun", "+91 9840044441", "12 Marina Rd", true)))
        }
        assertEquals(HttpStatusCode.OK, okAddress.status)

        val forbiddenProduct = client.post("/api/v1/shops/NEARFLOW/products") {
            header(HttpHeaders.Authorization, "Bearer $customerJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SaveProductRequest(null, "cat_cans", "Can", "Can", "20L", "20L", 40, 10, 2)))
        }
        assertEquals(HttpStatusCode.Forbidden, forbiddenProduct.status)

        // 3. Cross-tenant shop_id isolation
        val crossTenant = client.post("/api/v1/shops/NEARFLOW/products") {
            header(HttpHeaders.Authorization, "Bearer $ownerOtherShopJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SaveProductRequest(null, "cat_cans", "Can", "Can", "20L", "20L", 40, 10, 2)))
        }
        assertEquals(HttpStatusCode.Forbidden, crossTenant.status)
        assertTrue(crossTenant.bodyAsText().contains("TENANT_MISMATCH"))

        // 4. Server-side input validation (XSS & invalid quantities rejected with 400 VALIDATION_ERROR)
        val badCustomer = client.put("/api/v1/shops/NEARFLOW/customers/cust_me") {
            header(HttpHeaders.Authorization, "Bearer $customerJwt")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(UpdateCustomerRequest("<script>alert(1)</script>", "123", "Ok Rd")))
        }
        assertEquals(HttpStatusCode.BadRequest, badCustomer.status)
        assertTrue(badCustomer.bodyAsText().contains("VALIDATION_ERROR"))

        // 5. Step-Up + HMAC-SHA256 Request Signing + Nonce Replay Protection on critical endpoint
        val readOnlyPath = "/api/v1/shops/NEARFLOW/read-only"
        val readOnlyBody = json.encodeToString(SetReadOnlyRequest(readOnly = true))

        // Without step-up claim -> 403 STEP_UP_REQUIRED
        val ts0 = System.currentTimeMillis()
        val nonce0 = "sec4-nostep-${System.nanoTime()}"
        val sig0 = HmacRequestVerifier.sign("POST", readOnlyPath, ts0, nonce0, readOnlyBody, hmacSecret)
        val noStepUp = client.post(readOnlyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerNearflowJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, ts0.toString())
            header(HmacRequestVerifier.HEADER_NONCE, nonce0)
            header(HmacRequestVerifier.HEADER_SIGNATURE, sig0)
            contentType(ContentType.Application.Json)
            setBody(readOnlyBody)
        }
        assertEquals(HttpStatusCode.Forbidden, noStepUp.status)
        assertTrue(noStepUp.bodyAsText().contains("STEP_UP_REQUIRED"))

        // Unsigned request rejected (401)
        val unsignedCritical = client.post(readOnlyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            contentType(ContentType.Application.Json)
            setBody(readOnlyBody)
        }
        assertEquals(HttpStatusCode.Unauthorized, unsignedCritical.status)

        val ts = System.currentTimeMillis()
        val nonce = "sec4-unique-nonce-001"
        val sig = HmacRequestVerifier.sign("POST", readOnlyPath, ts, nonce, readOnlyBody, hmacSecret)

        val signedOk = client.post(readOnlyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, ts.toString())
            header(HmacRequestVerifier.HEADER_NONCE, nonce)
            header(HmacRequestVerifier.HEADER_SIGNATURE, sig)
            contentType(ContentType.Application.Json)
            setBody(readOnlyBody)
        }
        assertEquals(HttpStatusCode.OK, signedOk.status)

        // Exact replay of same nonce + sig -> blocked (401)
        val replayBlocked = client.post(readOnlyPath) {
            header(HttpHeaders.Authorization, "Bearer $ownerStepUpJwt")
            header(HmacRequestVerifier.HEADER_TIMESTAMP, ts.toString())
            header(HmacRequestVerifier.HEADER_NONCE, nonce)
            header(HmacRequestVerifier.HEADER_SIGNATURE, sig)
            contentType(ContentType.Application.Json)
            setBody(readOnlyBody)
        }
        assertEquals(HttpStatusCode.Unauthorized, replayBlocked.status)
        assertTrue(replayBlocked.bodyAsText().contains("Replay"))
    }
}
