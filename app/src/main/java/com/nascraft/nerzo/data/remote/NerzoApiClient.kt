package com.nascraft.nerzo.data.remote

import com.nascraft.nerzo.BuildConfig
import com.nascraft.nerzo.security.ApiRequestSigner
import com.nascraft.nerzo.security.TokenStorage
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import okhttp3.CertificatePinner
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import okhttp3.TlsVersion
import java.net.URI
import java.util.concurrent.TimeUnit

@Serializable
data class SendOtpPayload(val phone: String, val shopCode: String = "NERZO")

@Serializable
data class SendOtpDto(
    val status: String,
    val ttlSeconds: Long,
    val devOtpPreview: String? = null
)

@Serializable
data class ApiErrorDto(val error: String = "")

@Serializable
data class VerifyOtpPayload(
    val phone: String,
    val otp: String,
    val shopCode: String = "NERZO",
    val role: String = "CUSTOMER",
    val deviceId: String = "android-default"
)

@Serializable
data class RefreshTokenPayload(val refreshToken: String)

@Serializable
data class TokenPairDto(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val userId: String,
    val role: String,
    val shopId: String
)

@Serializable
data class StepUpPayload(val biometricVerified: Boolean = true)

@Serializable
data class StepUpDto(val stepUpToken: String, val expiresInSeconds: Long)

@Serializable
data class CreatePaymentOrderPayload(
    val planId: String,
    val isAnnual: Boolean,
    val clientExpectedPaise: Long? = null
)

@Serializable
data class PaymentOrderDto(
    val txId: String,
    val merchantId: String,
    val razorpayKeyId: String,
    val razorpayOrderId: String,
    val amountPaise: Long,
    val subtotalInr: Int,
    val gstInr: Int,
    val currency: String = "INR",
    val planId: String,
    val isAnnual: Boolean,
    val tokenize: Boolean = true
)

@Serializable
data class VerifyPaymentPayload(
    val razorpayOrderId: String,
    val razorpayPaymentId: String,
    val razorpaySignature: String,
    val merchantId: String,
    val amountPaise: Long,
    val currency: String = "INR",
    val tokenId: String? = null
)

@Serializable
data class VerifyPaymentDto(
    val status: String,
    val txId: String,
    val planName: String,
    val trialDaysRemaining: Int,
    val tokenId: String,
    val verifiedAtMs: Long
)

/**
 * Builds hardened OkHttp transport enforcing TLS 1.3 (+ TLS 1.2 on API 26–28)
 * and SHA-256 certificate pinning for HTTPS hosts.
 */
object TlsNetworkHardening {
    private val loopbackHosts = setOf("10.0.2.2", "127.0.0.1", "localhost", "::1")

    private fun isPrivateLanIpv4(host: String): Boolean {
        val parts = host.split(".")
        if (parts.size != 4) return false
        val a = parts[0].toIntOrNull() ?: return false
        val b = parts[1].toIntOrNull() ?: return false
        val c = parts[2].toIntOrNull() ?: return false
        val d = parts[3].toIntOrNull() ?: return false
        if (listOf(a, b, c, d).any { it !in 0..255 }) return false
        return a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
    }

    fun isAllowedCleartextHost(host: String, isDebug: Boolean = BuildConfig.DEBUG): Boolean =
        host in loopbackHosts || (isDebug && isPrivateLanIpv4(host))

    fun resolveHost(baseUrl: String, fallbackHost: String = BuildConfig.NERZO_API_HOST): String =
        runCatching { URI(baseUrl).host?.takeIf { it.isNotBlank() } }.getOrNull() ?: fallbackHost

    fun buildConnectionSpecs(): List<ConnectionSpec> = listOf(
        ConnectionSpec.Builder(ConnectionSpec.MODERN_TLS)
            .tlsVersions(TlsVersion.TLS_1_3, TlsVersion.TLS_1_2)
            .build(),
        ConnectionSpec.CLEARTEXT // Permitted only for loopback (or private LAN in debug builds)
    )

    fun buildCertificatePinner(
        host: String = BuildConfig.NERZO_API_HOST,
        primaryPin: String = BuildConfig.NERZO_CERT_PIN_PRIMARY,
        backupPin: String = BuildConfig.NERZO_CERT_PIN_BACKUP
    ): CertificatePinner {
        val builder = CertificatePinner.Builder()
        if (host.isNotBlank() && primaryPin.startsWith("sha256/")) {
            builder.add(host, primaryPin)
        }
        if (host.isNotBlank() && backupPin.startsWith("sha256/")) {
            builder.add(host, backupPin)
        }
        return builder.build()
    }

    fun buildOkHttpClient(
        baseUrl: String = BuildConfig.NERZO_API_URL,
        host: String = resolveHost(baseUrl),
        primaryPin: String = BuildConfig.NERZO_CERT_PIN_PRIMARY,
        backupPin: String = BuildConfig.NERZO_CERT_PIN_BACKUP
    ): OkHttpClient {
        val isHttps = baseUrl.startsWith("https://", ignoreCase = true)
        val resolvedHost = resolveHost(baseUrl, host)
        if (!isHttps && !isAllowedCleartextHost(resolvedHost)) {
            throw IllegalStateException("Cleartext HTTP prohibited for non-loopback host: $resolvedHost")
        }
        val isRenderDebugPlaceholder = BuildConfig.DEBUG &&
            resolvedHost.endsWith(".onrender.com", ignoreCase = true) &&
            (primaryPin.contains("AAAAAAAAAA") || backupPin.contains("BBBBBBBBBB"))
        return OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .connectionSpecs(
                if (isHttps) listOf(buildConnectionSpecs().first()) else buildConnectionSpecs()
            )
            .apply {
                if (isHttps && !isRenderDebugPlaceholder) {
                    certificatePinner(buildCertificatePinner(resolvedHost, primaryPin, backupPin))
                }
            }
            .build()
    }
}

/**
 * Ktor OkHttp REST client with Bearer JWT injection, TLS 1.3 / Certificate Pinning,
 * and single-flight refresh rotation.
 */
class NerzoApiClient(
    private val baseUrl: String = BuildConfig.NERZO_API_URL,
    private val tokenStore: TokenStorage? = null,
    private val hmacSigningSecret: String = BuildConfig.API_HMAC_SIGNING_SECRET
) {
    private val refreshMutex = Mutex()

    private val client = HttpClient(OkHttp) {
        engine {
            preconfigured = TlsNetworkHardening.buildOkHttpClient(baseUrl = baseUrl)
        }
        install(ContentNegotiation) {
            json(SnapshotCodec.json)
        }
    }

    private fun fullUrl(path: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$cleanBase$cleanPath"
    }

    enum class SyncMutationStatus {
        SUCCEEDED,
        RETRY_LATER,
        DROP_PERMANENT
    }

    data class MutationHttpOutcome(
        val status: SyncMutationStatus,
        val snapshotDto: ShopSnapshotCacheDto? = null
    )

    suspend fun fetchSnapshot(shopCode: String, demo: Boolean = false): Result<ShopSnapshotCacheDto> = runCatching {
        val cleanCode = shopCode.trim().uppercase().ifBlank { "NERZO" }
        val res = sendWithAuthRetry("GET", "/api/v1/shops/$cleanCode/snapshot?demo=$demo", "")
        check(res.status.isSuccess()) { "Snapshot fetch failed (${res.status.value})" }
        SnapshotCodec.json.decodeFromString<ShopSnapshotCacheDto>(res.bodyAsText())
    }

    suspend fun executeMutation(method: String, path: String, bodyJson: String): Boolean =
        executeMutationWithStatus(method, path, bodyJson) == SyncMutationStatus.SUCCEEDED

    suspend fun executeMutationWithStatus(method: String, path: String, bodyJson: String): SyncMutationStatus =
        executeMutationWithResponse(method, path, bodyJson).status

    suspend fun executeMutationWithResponse(method: String, path: String, bodyJson: String): MutationHttpOutcome {
        val res = runCatching { sendWithAuthRetry(method, path, bodyJson) }.getOrNull()
            ?: return MutationHttpOutcome(SyncMutationStatus.RETRY_LATER)
        return when {
            res.status.isSuccess() -> {
                val parsed = runCatching {
                    SnapshotCodec.json.decodeFromString<ShopSnapshotCacheDto>(res.bodyAsText())
                }.getOrNull()
                MutationHttpOutcome(SyncMutationStatus.SUCCEEDED, parsed)
            }
            res.status.value in setOf(400, 401, 402, 403, 404, 409, 422) ->
                MutationHttpOutcome(SyncMutationStatus.DROP_PERMANENT)
            else -> MutationHttpOutcome(SyncMutationStatus.RETRY_LATER)
        }
    }

    private suspend fun sendWithAuthRetry(
        method: String,
        path: String,
        bodyJson: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpResponse {
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        fun resolveBearerToken(): String? = if (ApiRequestSigner.isCriticalEndpoint(cleanPath)) {
            tokenStore?.getStepUpToken() ?: tokenStore?.getAccessToken()
        } else {
            tokenStore?.getAccessToken()
        }
        val firstRes = sendRaw(method, path, bodyJson, resolveBearerToken(), extraHeaders)
        if (firstRes.status == HttpStatusCode.Unauthorized && tokenStore != null && refreshAccessToken()) {
            return sendRaw(method, path, bodyJson, resolveBearerToken(), extraHeaders)
        }
        return firstRes
    }

    private suspend fun sendRaw(
        method: String,
        path: String,
        bodyJson: String,
        bearerToken: String?,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpResponse {
        val httpMethod = when (method.uppercase()) {
            "POST" -> HttpMethod.Post
            "PUT" -> HttpMethod.Put
            "PATCH" -> HttpMethod.Patch
            "DELETE" -> HttpMethod.Delete
            else -> HttpMethod.Get
        }
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        val effectiveBody = if (bodyJson.isNotBlank() && httpMethod != HttpMethod.Get && httpMethod != HttpMethod.Delete) {
            bodyJson
        } else {
            ""
        }
        val signatureHeaders = if (ApiRequestSigner.isCriticalEndpoint(cleanPath)) {
            ApiRequestSigner.signedHeaders(
                method = method,
                path = cleanPath,
                body = effectiveBody,
                secret = hmacSigningSecret
            )
        } else {
            emptyMap()
        }
        return client.request(fullUrl(cleanPath)) {
            this.method = httpMethod
            if (!bearerToken.isNullOrBlank()) {
                header(HttpHeaders.Authorization, "Bearer $bearerToken")
            }
            signatureHeaders.forEach { (k, v) -> header(k, v) }
            extraHeaders.forEach { (k, v) -> header(k, v) }
            if (effectiveBody.isNotBlank()) {
                setBody(TextContent(effectiveBody, ContentType.Application.Json))
            }
        }
    }

    private suspend fun parseErrorMessage(res: HttpResponse, fallback: String): String {
        val raw = runCatching { res.bodyAsText() }.getOrDefault("")
        val parsed = runCatching { SnapshotCodec.json.decodeFromString<ApiErrorDto>(raw).error }.getOrDefault("")
        return parsed.ifBlank { raw.take(180).ifBlank { fallback } }
    }

    suspend fun sendOtpDetailed(phone: String, shopCode: String): Result<SendOtpDto> = runCatching {
        val payload = SnapshotCodec.json.encodeToString(SendOtpPayload(phone, shopCode))
        val res = sendRaw("POST", "/api/v1/auth/otp/send", payload, null)
        if (res.status.isSuccess()) {
            SnapshotCodec.json.decodeFromString<SendOtpDto>(res.bodyAsText())
        } else {
            error(parseErrorMessage(res, "Unable to send OTP (${res.status.value})"))
        }
    }

    suspend fun verifyOtpDetailed(
        phone: String,
        otp: String,
        shopCode: String,
        role: String = "CUSTOMER"
    ): Result<TokenPairDto> = runCatching {
        val payload = SnapshotCodec.json.encodeToString(
            VerifyOtpPayload(phone = phone, otp = otp, shopCode = shopCode, role = role)
        )
        val res = sendRaw("POST", "/api/v1/auth/otp/verify", payload, null)
        if (res.status.isSuccess()) {
            val pair = SnapshotCodec.json.decodeFromString<TokenPairDto>(res.bodyAsText())
            tokenStore?.saveSession(pair.accessToken, pair.refreshToken, phone, pair.role)
            pair
        } else {
            error(parseErrorMessage(res, "Verification failed (${res.status.value})"))
        }
    }

    suspend fun sendOtp(phone: String, shopCode: String): Boolean =
        sendOtpDetailed(phone, shopCode).isSuccess

    suspend fun verifyOtpAndSaveSession(
        phone: String,
        otp: String,
        shopCode: String,
        role: String = "CUSTOMER"
    ): Boolean = verifyOtpDetailed(phone, otp, shopCode, role).isSuccess

    suspend fun refreshAccessToken(): Boolean = refreshMutex.withLock {
        val store = tokenStore ?: return false
        val currentRefresh = store.getRefreshToken() ?: return false
        return runCatching {
            val body = SnapshotCodec.json.encodeToString(RefreshTokenPayload(currentRefresh))
            val res = client.post(fullUrl("/api/v1/auth/refresh")) {
                setBody(TextContent(body, ContentType.Application.Json))
            }
            if (res.status.isSuccess()) {
                val pair = SnapshotCodec.json.decodeFromString<TokenPairDto>(res.bodyAsText())
                store.saveSession(
                    pair.accessToken,
                    pair.refreshToken,
                    store.getAuthenticatedPhone().orEmpty(),
                    pair.role
                )
                true
            } else {
                // Only wipe stored session on definitive auth rejection (401/403), not transient 5xx/429 cold starts
                if (res.status.value == 401 || res.status.value == 403) {
                    store.clearAll()
                }
                false
            }
        }.getOrDefault(false)
    }

    suspend fun requestStepUp(): Boolean = runCatching {
        val store = tokenStore ?: return false
        val body = SnapshotCodec.json.encodeToString(StepUpPayload(biometricVerified = true))
        val res = sendWithAuthRetry("POST", "/api/v1/auth/step-up", body)
        if (res.status.isSuccess()) {
            val dto = SnapshotCodec.json.decodeFromString<StepUpDto>(res.bodyAsText())
            store.saveStepUpToken(dto.stepUpToken, dto.expiresInSeconds)
            true
        } else {
            false
        }
    }.getOrDefault(false)

    suspend fun createSubscriptionOrder(
        planId: String,
        isAnnual: Boolean,
        clientExpectedPaise: Long?,
        idempotencyKey: String
    ): Result<PaymentOrderDto> = runCatching {
        val payload = SnapshotCodec.json.encodeToString(
            CreatePaymentOrderPayload(planId = planId, isAnnual = isAnnual, clientExpectedPaise = clientExpectedPaise)
        )
        val res = sendWithAuthRetry(
            method = "POST",
            path = "/api/v1/payments/razorpay/order",
            bodyJson = payload,
            extraHeaders = mapOf("Idempotency-Key" to idempotencyKey)
        )
        check(res.status.isSuccess()) { "Payment order failed (${res.status.value}): ${res.bodyAsText()}" }
        SnapshotCodec.json.decodeFromString<PaymentOrderDto>(res.bodyAsText())
    }

    suspend fun verifySubscriptionPayment(
        payload: VerifyPaymentPayload,
        idempotencyKey: String
    ): Result<VerifyPaymentDto> = runCatching {
        val body = SnapshotCodec.json.encodeToString(payload)
        val res = sendWithAuthRetry(
            method = "POST",
            path = "/api/v1/payments/razorpay/verify",
            bodyJson = body,
            extraHeaders = mapOf("Idempotency-Key" to idempotencyKey)
        )
        check(res.status.isSuccess()) { "Payment verify failed (${res.status.value}): ${res.bodyAsText()}" }
        SnapshotCodec.json.decodeFromString<VerifyPaymentDto>(res.bodyAsText())
    }

    suspend fun logout(): Boolean = runCatching {
        val store = tokenStore ?: return false
        val access = store.getAccessToken()
        val refresh = store.getRefreshToken()
        if (!access.isNullOrBlank()) {
            val body = if (refresh != null) {
                SnapshotCodec.json.encodeToString(RefreshTokenPayload(refresh))
            } else {
                "{}"
            }
            sendRaw("POST", "/api/v1/auth/logout", body, access)
        }
        store.clearAll()
        true
    }.getOrElse {
        tokenStore?.clearAll()
        false
    }
}
