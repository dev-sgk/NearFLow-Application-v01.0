package com.nascraft.nearflow.backend.security

import com.nascraft.nearflow.backend.auth.CryptoHash
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createRouteScopedPlugin
import io.ktor.server.auth.AuthenticationChecked
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.util.AttributeKey
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

data class ApiSecurityConfig(
    val hmacSigningSecret: String = System.getenv("API_HMAC_SIGNING_SECRET")
        ?: "nearflow-api-hmac-signing-secret-256",
    val maxClockSkewMs: Long = 300_000L,
    val globalIpMaxRequestsPerMinute: Int = 180,
    val trustedProxies: Set<String> = System.getenv("TRUSTED_PROXY_IPS")
        ?.split(",")
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        ?.toSet()
        ?: emptySet()
) {
    fun validateForEnvironment(isProduction: Boolean) {
        require(hmacSigningSecret.isNotBlank()) { "API_HMAC_SIGNING_SECRET must not be blank" }
        if (isProduction) {
            require(
                hmacSigningSecret != "nearflow-api-hmac-signing-secret-256" &&
                    hmacSigningSecret.length >= 32
            ) {
                "Production mode requires a high-entropy non-default API_HMAC_SIGNING_SECRET (min 32 chars)"
            }
        }
    }
}

@Serializable
data class ApiErrorResponse(
    val error: String,
    val code: String,
    val fieldErrors: Map<String, String> = emptyMap()
)

val SHOP_CODE_REGEX = Regex("^[A-Za-z0-9_-]{2,32}$")

/**
 * Canonical HMAC-SHA256 request signer & replay-protected verifier for critical endpoints.
 * Canonical string: "<METHOD>\n<PATH>\n<TIMESTAMP_MS>\n<NONCE>\n<SHA256_HEX(BODY)>"
 */
class HmacRequestVerifier(
    private val secret: String,
    private val maxClockSkewMs: Long = 300_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    // Maps "$nonce:$ts" -> expirationDeadlineMs (ts + maxClockSkewMs)
    private val seenNonces = ConcurrentHashMap<String, Long>()

    companion object {
        const val HEADER_TIMESTAMP = "X-NearFlow-Timestamp"
        const val HEADER_NONCE = "X-NearFlow-Nonce"
        const val HEADER_SIGNATURE = "X-NearFlow-Signature"
        private const val MAX_NONCES = 16_384

        fun canonicalPayload(
            method: String,
            path: String,
            timestampMs: Long,
            nonce: String,
            rawBody: String
        ): String {
            val bodyHash = CryptoHash.sha256Hex(rawBody)
            return "${method.uppercase()}\n$path\n$timestampMs\n$nonce\n$bodyHash"
        }

        fun sign(
            method: String,
            path: String,
            timestampMs: Long,
            nonce: String,
            rawBody: String,
            secret: String
        ): String {
            val payload = canonicalPayload(method, path, timestampMs, nonce, rawBody)
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
            return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        }
    }

    fun verify(
        method: String,
        path: String,
        timestampHeader: String?,
        nonceHeader: String?,
        signatureHeader: String?,
        rawBody: String
    ): Pair<Boolean, String> {
        val ts = timestampHeader?.toLongOrNull()
            ?: return false to "Missing or invalid $HEADER_TIMESTAMP"
        val nonce = nonceHeader?.trim()?.takeIf { it.length in 8..128 }
            ?: return false to "Missing or invalid $HEADER_NONCE"
        val sig = signatureHeader?.trim()?.lowercase()?.takeIf { it.length == 64 }
            ?: return false to "Missing or invalid $HEADER_SIGNATURE"

        val now = clockMs()
        if (abs(now - ts) > maxClockSkewMs) {
            return false to "Signed request timestamp outside allowed skew window"
        }

        // Verify signature BEFORE inserting into seenNonces to prevent unauthenticated cache pollution
        val expectedSig = sign(method, path, ts, nonce, rawBody, secret)
        val ok = MessageDigest.isEqual(
            expectedSig.toByteArray(Charsets.UTF_8),
            sig.toByteArray(Charsets.UTF_8)
        )
        if (!ok) {
            return false to "HMAC-SHA256 signature mismatch"
        }

        // Purge entries whose signed-timestamp skew window (ts + maxClockSkewMs) has expired
        if (seenNonces.size > 2048) {
            seenNonces.entries.removeIf { now > it.value }
        }
        val cacheKey = "$nonce:$ts"
        val expiresAt = ts + maxClockSkewMs
        if (seenNonces.size >= MAX_NONCES && !seenNonces.containsKey(cacheKey)) {
            return false to "Nonce replay cache saturated"
        }
        val prev = seenNonces.putIfAbsent(cacheKey, expiresAt)
        if (prev != null) {
            return false to "Replay detected for nonce"
        }
        return true to "ok"
    }
}

/**
 * Edge/IP rate limiter with stale-key eviction and bounded capacity.
 */
class GlobalIpRateLimiter(
    private val maxRequestsPerMinute: Int = 180,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val maxTrackedIps: Int = 10_000
) {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun allow(clientIp: String): Boolean {
        val safeKey = clientIp.trim().take(64).ifBlank { "unknown" }
        val now = clockMs()
        if (buckets.size > maxTrackedIps && !buckets.containsKey(safeKey)) {
            evictExpired(now)
            if (buckets.size > maxTrackedIps) return false
        }
        val q = buckets.computeIfAbsent(safeKey) { ArrayDeque() }
        synchronized(q) {
            while (q.isNotEmpty() && now - q.first() >= 60_000L) {
                q.removeFirst()
            }
            if (q.size >= maxRequestsPerMinute) return false
            q.addLast(now)
            return true
        }
    }

    private fun evictExpired(now: Long) {
        buckets.entries.removeIf { (_, q) ->
            synchronized(q) {
                while (q.isNotEmpty() && now - q.first() >= 60_000L) {
                    q.removeFirst()
                }
                q.isEmpty()
            }
        }
    }
}

fun extractClientIp(call: ApplicationCall, trustedProxies: Set<String> = emptySet()): String {
    val remote = call.request.local.remoteAddress.trim().take(64)
    if (trustedProxies.isNotEmpty() && remote in trustedProxies) {
        val forwarded = call.request.headers["CF-Connecting-IP"]?.trim()?.take(64)?.takeIf { it.isNotBlank() }
            ?: call.request.headers["X-Forwarded-For"]?.substringBefore(",")?.trim()?.take(64)?.takeIf { it.isNotBlank() }
        if (forwarded != null) return forwarded
    }
    return remote.ifBlank { "unknown" }
}

class RouteSecurityConfig {
    var requiredAnyScopes: Set<String> = emptySet()
    var enforceTenantShopMatch: Boolean = true
    var requireSignedRequest: Boolean = false
    var requireStepUp: Boolean = false
    var trustedProxies: Set<String> = emptySet()
    lateinit var hmacVerifier: HmacRequestVerifier
    var ipLimiter: GlobalIpRateLimiter? = null
}

private val SecurityJson = Json { encodeDefaults = true }

val RouteSecurityPlugin = createRouteScopedPlugin(
    name = "NearFlowRouteSecurityPlugin",
    createConfiguration = ::RouteSecurityConfig
) {
    val requiredScopes = pluginConfig.requiredAnyScopes
    val enforceTenant = pluginConfig.enforceTenantShopMatch
    val requireHmac = pluginConfig.requireSignedRequest
    val requireStepUp = pluginConfig.requireStepUp
    val trustedProxies = pluginConfig.trustedProxies
    val verifier = pluginConfig.hmacVerifier
    val ipLimiter = pluginConfig.ipLimiter

    on(AuthenticationChecked) { call ->
        if (ipLimiter != null && !ipLimiter.allow(extractClientIp(call, trustedProxies))) {
            call.response.header(HttpHeaders.RetryAfter, "60")
            call.respondText(
                SecurityJson.encodeToString(ApiErrorResponse("Too many requests", "IP_RATE_LIMITED")),
                ContentType.Application.Json,
                HttpStatusCode.TooManyRequests
            )
            return@on
        }

        val principal = call.principal<JWTPrincipal>()
        if (principal == null) {
            call.respondText(
                SecurityJson.encodeToString(ApiErrorResponse("Authentication required", "UNAUTHORIZED")),
                ContentType.Application.Json,
                HttpStatusCode.Unauthorized
            )
            return@on
        }

        val tokenScopes = principal.payload.getClaim("scopes").asList(String::class.java).orEmpty().toSet()
        if (requiredScopes.isNotEmpty() && requiredScopes.intersect(tokenScopes).isEmpty()) {
            call.respondText(
                SecurityJson.encodeToString(
                    ApiErrorResponse(
                        "Forbidden: missing required scope (${requiredScopes.joinToString(" or ")})",
                        "INSUFFICIENT_SCOPE"
                    )
                ),
                ContentType.Application.Json,
                HttpStatusCode.Forbidden
            )
            return@on
        }

        if (requireStepUp) {
            val tokenAmr = principal.payload.getClaim("amr").asList(String::class.java).orEmpty().toSet()
            if ("stepup:verified" !in tokenScopes || "bio_step_up" !in tokenAmr) {
                call.respondText(
                    SecurityJson.encodeToString(
                        ApiErrorResponse("Step-up verification required", "STEP_UP_REQUIRED")
                    ),
                    ContentType.Application.Json,
                    HttpStatusCode.Forbidden
                )
                return@on
            }
        }

        if (enforceTenant && call.parameters.contains("code")) {
            val rawCode = call.parameters["code"].orEmpty().trim()
            if (!SHOP_CODE_REGEX.matches(rawCode)) {
                call.respondText(
                    SecurityJson.encodeToString(
                        ApiErrorResponse("Invalid shop code", "INVALID_SHOP_CODE")
                    ),
                    ContentType.Application.Json,
                    HttpStatusCode.BadRequest
                )
                return@on
            }
            val claimShopId = principal.payload.getClaim("shop_id").asString().orEmpty().lowercase()
            val expectedShopId = "shop_${rawCode.lowercase()}"
            if (claimShopId != expectedShopId) {
                call.respondText(
                    SecurityJson.encodeToString(
                        ApiErrorResponse("Forbidden: cross-tenant shop access denied", "TENANT_MISMATCH")
                    ),
                    ContentType.Application.Json,
                    HttpStatusCode.Forbidden
                )
                return@on
            }
        }

        if (requireHmac) {
            val method = call.request.httpMethod.value
            val rawBody = if (call.request.httpMethod == HttpMethod.Get || call.request.httpMethod == HttpMethod.Delete) {
                ""
            } else {
                call.receiveText()
            }
            val (ok, reason) = verifier.verify(
                method = method,
                path = call.request.path(),
                timestampHeader = call.request.headers[HmacRequestVerifier.HEADER_TIMESTAMP],
                nonceHeader = call.request.headers[HmacRequestVerifier.HEADER_NONCE],
                signatureHeader = call.request.headers[HmacRequestVerifier.HEADER_SIGNATURE],
                rawBody = rawBody
            )
            if (!ok) {
                call.respondText(
                    SecurityJson.encodeToString(ApiErrorResponse(reason, "INVALID_REQUEST_SIGNATURE")),
                    ContentType.Application.Json,
                    HttpStatusCode.Unauthorized
                )
                return@on
            }
        }
    }
}

val VerifierAttrKey = AttributeKey<HmacRequestVerifier>("nearflow.hmac.verifier")

fun Route.secured(
    vararg anyScope: String,
    verifier: HmacRequestVerifier,
    ipLimiter: GlobalIpRateLimiter? = null,
    requireSignedRequest: Boolean = false,
    requireStepUp: Boolean = false,
    enforceTenantShopMatch: Boolean = true,
    trustedProxies: Set<String> = emptySet(),
    build: Route.() -> Unit
) {
    val subRoute = createChild(object : io.ktor.server.routing.RouteSelector() {
        override suspend fun evaluate(context: io.ktor.server.routing.RoutingResolveContext, segmentIndex: Int) =
            io.ktor.server.routing.RouteSelectorEvaluation.Transparent
    })
    subRoute.install(RouteSecurityPlugin) {
        this.requiredAnyScopes = anyScope.toSet()
        this.enforceTenantShopMatch = enforceTenantShopMatch
        this.requireSignedRequest = requireSignedRequest
        this.requireStepUp = requireStepUp
        this.trustedProxies = trustedProxies
        this.hmacVerifier = verifier
        this.ipLimiter = ipLimiter
    }
    subRoute.build()
}
