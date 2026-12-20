package com.nascraft.nearflow.backend

import com.auth0.jwt.JWT
import com.nascraft.nearflow.backend.auth.AuthConfig
import com.nascraft.nearflow.backend.auth.LogoutRequest
import com.nascraft.nearflow.backend.auth.OtpSmsGateway
import com.nascraft.nearflow.backend.auth.RefreshTokenRequest
import com.nascraft.nearflow.backend.auth.SendOtpRequest
import com.nascraft.nearflow.backend.auth.StepUpRequest
import com.nascraft.nearflow.backend.auth.StepUpResponse
import com.nascraft.nearflow.backend.auth.TokenPairResponse
import com.nascraft.nearflow.backend.auth.VerifyOtpRequest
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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AuthFlowTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun otpRateLimitingJwtRotationReuseDetectionStepUpAndLogoutWork() = testApplication {
        val sentOtps = mutableListOf<String>()
        val config = AuthConfig(
            jwtIssuer = "https://api.nearflow.app",
            jwtAudience = "nearflow-mobile",
            jwtSecret = "test-secret-key-at-least-32-chars-long!"
        )
        val stubGateway = object : OtpSmsGateway {
            override suspend fun sendOtp(e164Phone: String, otp: String): Boolean {
                sentOtps += otp
                return true
            }
        }

        application {
            nearFlowModule(
                jdbcUrl = "jdbc:h2:mem:auth_test_${System.nanoTime()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
                authConfig = config,
                smsGateway = stubGateway,
                otpGenerator = { "654321" }
            )
        }

        // 1. Max 3 OTP sends per minute; 4th is blocked with HTTP 429
        repeat(3) {
            val res = client.post("/api/v1/auth/otp/send") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(SendOtpRequest(phone = "9840012345", shopCode = "NEARFLOW")))
            }
            assertEquals(HttpStatusCode.OK, res.status)
        }
        val throttled = client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest(phone = "9840012345", shopCode = "NEARFLOW")))
        }
        assertEquals(HttpStatusCode.TooManyRequests, throttled.status)
        assertEquals(3, sentOtps.size)

        // 2. Wrong OTP fails; valid OTP issues 15m JWT + opaque refresh token
        val wrongVerify = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest(phone = "9840012345", otp = "000000")))
        }
        assertEquals(HttpStatusCode.Unauthorized, wrongVerify.status)

        val verifyRes = client.post("/api/v1/auth/otp/verify") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(VerifyOtpRequest(phone = "9840012345", otp = "654321", role = "OWNER")))
        }
        assertEquals(HttpStatusCode.OK, verifyRes.status)
        val tokens1 = json.decodeFromString<TokenPairResponse>(verifyRes.bodyAsText())
        assertEquals(900L, tokens1.expiresInSeconds)
        assertEquals("OWNER", tokens1.role)
        val decodedJwt = JWT.decode(tokens1.accessToken)
        assertEquals("shop_nearflow", decodedJwt.getClaim("shop_id").asString())
        assertTrue("write:billing" in decodedJwt.getClaim("scopes").asList(String::class.java))

        // 3. Step-up auth requires valid Bearer JWT and grants bio_step_up claim
        val unauthStepUp = client.post("/api/v1/auth/step-up") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StepUpRequest()))
        }
        assertEquals(HttpStatusCode.Unauthorized, unauthStepUp.status)

        val stepUpRes = client.post("/api/v1/auth/step-up") {
            header(HttpHeaders.Authorization, "Bearer ${tokens1.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(StepUpRequest(biometricVerified = true)))
        }
        assertEquals(HttpStatusCode.OK, stepUpRes.status)
        val stepUp = json.decodeFromString<StepUpResponse>(stepUpRes.bodyAsText())
        val stepUpDecoded = JWT.decode(stepUp.stepUpToken)
        assertTrue("bio_step_up" in stepUpDecoded.getClaim("amr").asList(String::class.java))

        // 4. Refresh rotation issues new refresh token; replaying old token revokes entire family
        val refreshRes = client.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RefreshTokenRequest(tokens1.refreshToken)))
        }
        assertEquals(HttpStatusCode.OK, refreshRes.status)
        val tokens2 = json.decodeFromString<TokenPairResponse>(refreshRes.bodyAsText())
        assertNotEquals(tokens1.refreshToken, tokens2.refreshToken)

        // Replay stale tokens1.refreshToken -> triggers family revocation (401)
        val replayRes = client.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RefreshTokenRequest(tokens1.refreshToken)))
        }
        assertEquals(HttpStatusCode.Unauthorized, replayRes.status)

        // Subsequent use of tokens2.refreshToken also fails because the whole family was revoked
        val revokedRes = client.post("/api/v1/auth/refresh") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(RefreshTokenRequest(tokens2.refreshToken)))
        }
        assertEquals(HttpStatusCode.Unauthorized, revokedRes.status)

        // 5. Revoked family access token is immediately rejected (401); fresh session logout works
        val staleLogoutRes = client.post("/api/v1/auth/logout") {
            header(HttpHeaders.Authorization, "Bearer ${tokens2.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LogoutRequest()))
        }
        assertEquals(HttpStatusCode.Unauthorized, staleLogoutRes.status)

        client.post("/api/v1/auth/otp/send") {
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(SendOtpRequest(phone = "9840099999", shopCode = "NEARFLOW")))
        }
        val freshTokens = json.decodeFromString<TokenPairResponse>(
            client.post("/api/v1/auth/otp/verify") {
                contentType(ContentType.Application.Json)
                setBody(json.encodeToString(VerifyOtpRequest(phone = "9840099999", otp = "654321", role = "CUSTOMER")))
            }.bodyAsText()
        )
        val logoutRes = client.post("/api/v1/auth/logout") {
            header(HttpHeaders.Authorization, "Bearer ${freshTokens.accessToken}")
            contentType(ContentType.Application.Json)
            setBody(json.encodeToString(LogoutRequest()))
        }
        assertEquals(HttpStatusCode.OK, logoutRes.status)
    }
}
