package com.nascraft.nerzo.backend.auth

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import com.nascraft.nerzo.backend.db.CustomersTable
import com.nascraft.nerzo.backend.db.OtpChallengesTable
import com.nascraft.nerzo.backend.db.RefreshTokensTable
import com.nascraft.nerzo.backend.db.RevokedSessionsTable
import com.nascraft.nerzo.backend.db.ShopMembershipsTable
import com.nascraft.nerzo.backend.db.ShopsTable
import com.nascraft.nerzo.backend.security.ApiErrorResponse
import com.nascraft.nerzo.backend.security.GlobalIpRateLimiter
import com.nascraft.nerzo.backend.security.SHOP_CODE_REGEX
import com.nascraft.nerzo.backend.security.extractClientIp
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.plus
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.io.Closeable
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class AuthConfig(
    val jwtIssuer: String = System.getenv("JWT_ISSUER") ?: "https://api.nerzo.app",
    val jwtAudience: String = System.getenv("JWT_AUDIENCE") ?: "nerzo-mobile",
    val jwtSecret: String = System.getenv("JWT_HMAC_SECRET") ?: "nerzo-dev-change-this-256-bit-secret-key!",
    val accessTtlSeconds: Long = 15 * 60L,
    val refreshTtlSeconds: Long = 30L * 24 * 3600,
    val stepUpTtlSeconds: Long = 5 * 60L,
    val msg91AuthKey: String = System.getenv("MSG91_AUTH_KEY").orEmpty(),
    val msg91TemplateId: String = System.getenv("MSG91_OTP_TEMPLATE_ID").orEmpty()
) {
    fun validateForEnvironment(isProduction: Boolean) {
        require(jwtSecret.isNotBlank() && jwtSecret.length >= 32) {
            "JWT_HMAC_SECRET must be at least 32 characters"
        }
        if (isProduction) {
            require(jwtSecret != "nerzo-dev-change-this-256-bit-secret-key!") {
                "Production mode requires a non-default JWT_HMAC_SECRET"
            }
            require(msg91AuthKey.isNotBlank()) {
                "Production mode requires non-blank MSG91_AUTH_KEY"
            }
        }
    }
}

object CryptoHash {
    private val random = SecureRandom()

    fun randomOtp6(): String = (100_000 + random.nextInt(900_000)).toString()

    fun randomOpaqueToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}

class OtpRateLimiter(
    private val maxAttempts: Int = 3,
    private val windowMillis: Long = 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val maxBuckets: Int = 10_000
) {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun tryAcquire(key: String, maxAllowed: Int = maxAttempts): Boolean {
        val nowMs = clockMs()
        if (buckets.size > maxBuckets && !buckets.containsKey(key)) {
            evictExpired(nowMs)
            if (buckets.size > maxBuckets) return false
        }
        val queue = buckets.computeIfAbsent(key) { ArrayDeque() }
        synchronized(queue) {
            while (queue.isNotEmpty() && nowMs - queue.first() >= windowMillis) {
                queue.removeFirst()
            }
            if (queue.size >= maxAllowed) return false
            queue.addLast(nowMs)
            return true
        }
    }

    private fun evictExpired(nowMs: Long) {
        buckets.entries.removeIf { (_, q) ->
            synchronized(q) {
                while (q.isNotEmpty() && nowMs - q.first() >= windowMillis) {
                    q.removeFirst()
                }
                q.isEmpty()
            }
        }
    }
}

interface OtpSmsGateway {
    val isDevStubMode: Boolean get() = false
    suspend fun sendOtp(e164Phone: String, otp: String): Boolean
}

class Msg91OtpGateway(
    private val authKey: String,
    private val templateId: String,
    private val allowDevStub: Boolean = !System.getenv("NERZO_ENV").equals("production", ignoreCase = true),
    private val httpClient: HttpClient = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(5, TimeUnit.SECONDS)
                readTimeout(10, TimeUnit.SECONDS)
                writeTimeout(10, TimeUnit.SECONDS)
                callTimeout(10, TimeUnit.SECONDS)
            }
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000L
            requestTimeoutMillis = 10_000L
            socketTimeoutMillis = 10_000L
        }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
) : OtpSmsGateway, Closeable {
    override val isDevStubMode: Boolean
        get() = authKey.isBlank() && allowDevStub

    override suspend fun sendOtp(e164Phone: String, otp: String): Boolean = runCatching {
        if (authKey.isBlank()) {
            return allowDevStub
        }
        val res = httpClient.post("https://control.msg91.com/api/v5/otp") {
            header("authkey", authKey)
            contentType(ContentType.Application.Json)
            setBody(
                mapOf(
                    "template_id" to templateId,
                    "mobile" to e164Phone.removePrefix("+"),
                    "otp" to otp
                )
            )
        }
        res.status.isSuccess()
    }.getOrDefault(false)

    override fun close() {
        httpClient.close()
    }
}

class JwtTokenService(private val config: AuthConfig) {
    private val algorithm = Algorithm.HMAC256(config.jwtSecret)

    fun issueAccessToken(
        userId: String,
        shopId: String,
        role: String,
        scopes: List<String>,
        familyId: String = UUID.randomUUID().toString(),
        amr: List<String> = listOf("otp"),
        ttlSeconds: Long = config.accessTtlSeconds
    ): String {
        val now = Instant.now()
        return JWT.create()
            .withIssuer(config.jwtIssuer)
            .withAudience(config.jwtAudience)
            .withJWTId(UUID.randomUUID().toString())
            .withSubject(userId)
            .withClaim("shop_id", shopId)
            .withClaim("role", role)
            .withClaim("fam", familyId)
            .withClaim("scopes", scopes)
            .withClaim("amr", amr)
            .withIssuedAt(Date.from(now))
            .withExpiresAt(Date.from(now.plusSeconds(ttlSeconds)))
            .sign(algorithm)
    }

    fun verifier(): JWTVerifier = JWT.require(algorithm)
        .withIssuer(config.jwtIssuer)
        .withAudience(config.jwtAudience)
        .build()
}

@Serializable
data class SendOtpRequest(val phone: String, val shopCode: String = "NERZO")

@Serializable
data class SendOtpResponse(
    val status: String,
    val ttlSeconds: Long,
    val devOtpPreview: String? = null
)

@Serializable
data class VerifyOtpRequest(
    val phone: String,
    val otp: String,
    val shopCode: String = "NERZO",
    val role: String = "CUSTOMER",
    val deviceId: String = "android-default"
)

@Serializable
data class RefreshTokenRequest(val refreshToken: String)

@Serializable
data class LogoutRequest(val refreshToken: String? = null)

@Serializable
data class TokenPairResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val userId: String,
    val role: String,
    val shopId: String
)

@Serializable
data class StepUpRequest(val biometricVerified: Boolean = true)

@Serializable
data class StepUpResponse(val stepUpToken: String, val expiresInSeconds: Long)

@Serializable
data class AuthErrorResponse(val error: String)

sealed class AuthResult<out T> {
    data class Ok<T>(val value: T) : AuthResult<T>()
    data class Fail(val status: HttpStatusCode, val message: String) : AuthResult<Nothing>()
}

class AuthService(
    private val config: AuthConfig,
    private val jwtService: JwtTokenService,
    private val rateLimiter: OtpRateLimiter,
    private val smsGateway: OtpSmsGateway,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val otpGenerator: () -> String = { CryptoHash.randomOtp6() }
) {
    private val mobileRegex = Regex("^(?:\\+91|91)?([6-9]\\d{9})$")

    fun normalizeIndianPhone(raw: String): String? {
        val cleaned = raw.replace(Regex("[\\s-]"), "")
        val match = mobileRegex.matchEntire(cleaned) ?: return null
        return "+91${match.groupValues[1]}"
    }

    private fun scopesForRole(role: String): List<String> = when (role.uppercase()) {
        "OWNER" -> listOf(
            "read:products", "write:products", "read:orders", "write:orders",
            "read:customers", "write:customers", "write:address", "write:deliveries",
            "write:billing", "write:subscription", "write:shop"
        )
        "STAFF" -> listOf("read:products", "read:orders", "write:orders", "read:customers")
        "DELIVERY" -> listOf("read:orders", "write:deliveries")
        else -> listOf("read:products", "read:orders", "write:orders", "write:address")
    }

    suspend fun sendOtp(rawPhone: String, shopCode: String, clientIp: String): AuthResult<SendOtpResponse> {
        val phone = normalizeIndianPhone(rawPhone)
            ?: return AuthResult.Fail(HttpStatusCode.BadRequest, "Invalid Indian mobile number")

        val cleanShop = shopCode.trim().uppercase().ifBlank { "NERZO" }
        if (!SHOP_CODE_REGEX.matches(cleanShop)) {
            return AuthResult.Fail(HttpStatusCode.BadRequest, "Invalid shop code")
        }

        // Check IP limit (30/min across callers on shared NAT) BEFORE phone bucket (3/min per phone)
        if (!rateLimiter.tryAcquire("ip:$clientIp", maxAllowed = 30) || !rateLimiter.tryAcquire("otp:$phone")) {
            return AuthResult.Fail(HttpStatusCode.TooManyRequests, "Max 3 OTP requests per minute")
        }

        val otp = otpGenerator()
        val otpHash = CryptoHash.sha256Hex(otp)
        val expiresAt = clockMs() + 300_000L

        withContext(Dispatchers.IO) {
            transaction {
                OtpChallengesTable.deleteWhere { OtpChallengesTable.phone eq phone }
                OtpChallengesTable.insert {
                    it[OtpChallengesTable.phone] = phone
                    it[OtpChallengesTable.shopCode] = cleanShop
                    it[OtpChallengesTable.otpHash] = otpHash
                    it[OtpChallengesTable.expiresAtMs] = expiresAt
                    it[OtpChallengesTable.wrongAttempts] = 0
                }
            }
        }

        val delivered = smsGateway.sendOtp(phone, otp)
        if (!delivered) {
            return AuthResult.Fail(
                HttpStatusCode.ServiceUnavailable,
                "SMS gateway unavailable"
            )
        }
        val devPreview = if (smsGateway.isDevStubMode) {
            println("[DEV OTP] $phone ($cleanShop) -> $otp")
            otp
        } else {
            null
        }
        return AuthResult.Ok(SendOtpResponse(status = "otp_sent", ttlSeconds = 300, devOtpPreview = devPreview))
    }

    suspend fun verifyOtp(req: VerifyOtpRequest): AuthResult<TokenPairResponse> {
        val phone = normalizeIndianPhone(req.phone)
            ?: return AuthResult.Fail(HttpStatusCode.BadRequest, "Invalid Indian mobile number")

        val now = clockMs()
        val requestedShop = req.shopCode.trim().uppercase()
        if (requestedShop.isNotBlank() && !SHOP_CODE_REGEX.matches(requestedShop)) {
            return AuthResult.Fail(HttpStatusCode.BadRequest, "Invalid shop code")
        }

        return withContext(Dispatchers.IO) {
            transaction {
                val challenge = OtpChallengesTable.selectAll()
                    .where { OtpChallengesTable.phone eq phone }
                    .singleOrNull()
                    ?: return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "No active OTP request")

                if (now > challenge[OtpChallengesTable.expiresAtMs] || challenge[OtpChallengesTable.wrongAttempts] >= 5) {
                    OtpChallengesTable.deleteWhere { OtpChallengesTable.phone eq phone }
                    return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "OTP expired or max attempts exceeded")
                }

                // Bind OTP verification strictly to the shopCode requested during /otp/send
                val challengeShop = challenge[OtpChallengesTable.shopCode]
                if (requestedShop.isNotBlank() && requestedShop != challengeShop) {
                    return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "Shop code mismatch for OTP challenge")
                }

                val candidateHash = CryptoHash.sha256Hex(req.otp.trim())
                if (!CryptoHash.constantTimeEquals(challenge[OtpChallengesTable.otpHash], candidateHash)) {
                    OtpChallengesTable.update({
                        (OtpChallengesTable.phone eq phone) and (OtpChallengesTable.wrongAttempts less 5)
                    }) {
                        it[wrongAttempts] = wrongAttempts + 1
                    }
                    return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "Invalid OTP")
                }

                val consumed = OtpChallengesTable.deleteWhere {
                    (OtpChallengesTable.phone eq phone) and (OtpChallengesTable.otpHash eq candidateHash)
                }
                if (consumed == 0) {
                    return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "OTP already consumed")
                }

                val userId = "usr_${CryptoHash.sha256Hex(phone).take(12)}"
                val cleanShop = challengeShop.ifBlank { "NERZO" }
                val shopId = "shop_${cleanShop.lowercase()}"
                val requestedRole = req.role.trim().uppercase().ifBlank { "CUSTOMER" }

                val existingMembership = ShopMembershipsTable.selectAll().where {
                    (ShopMembershipsTable.shopId eq shopId) and (ShopMembershipsTable.phone eq phone)
                }.singleOrNull()

                val authoritativeRole: String = if (existingMembership != null) {
                    val memberRole = existingMembership[ShopMembershipsTable.role]
                    if (requestedRole == "OWNER" && memberRole != "OWNER") {
                        return@transaction AuthResult.Fail(
                            HttpStatusCode.Forbidden,
                            "Forbidden: phone is not registered as OWNER for this shop"
                        )
                    }
                    memberRole
                } else {
                    // Check if any OWNER already owns this shop
                    val shopHasOwner = ShopMembershipsTable.selectAll().where {
                        (ShopMembershipsTable.shopId eq shopId) and (ShopMembershipsTable.role eq "OWNER")
                    }.any()

                    val grantedRole = when {
                        requestedRole == "OWNER" && !shopHasOwner -> "OWNER"
                        requestedRole in setOf("OWNER", "STAFF", "DELIVERY") -> {
                            return@transaction AuthResult.Fail(
                                HttpStatusCode.Forbidden,
                                "Forbidden: role $requestedRole cannot be self-assigned for an existing shop"
                            )
                        }
                        else -> "CUSTOMER"
                    }

                    // Ensure shop exists when onboarding a brand-new shop as first OWNER, or for bootstrap shops
                    val shopExists = ShopsTable.selectAll().where { ShopsTable.id eq shopId }.any()
                    if (!shopExists && grantedRole == "CUSTOMER" && cleanShop !in setOf("NERZO", "MAHESH20")) {
                        return@transaction AuthResult.Fail(
                            HttpStatusCode.NotFound,
                            "Shop $cleanShop not found"
                        )
                    }
                    if (!shopExists && (grantedRole == "OWNER" || cleanShop in setOf("NERZO", "MAHESH20"))) {
                        ShopsTable.insert {
                            it[id] = shopId
                            it[code] = cleanShop
                            it[nameEn] = if (cleanShop == "MAHESH20") "Mahesh Water Supply" else "Your Needs. Our Flow."
                            it[nameTa] = if (cleanShop == "MAHESH20") "மகேஷ் வாட்டர் சப்ளை" else "உங்கள் தேவை. எங்கள் சேவை."
                            it[areaEn] = if (cleanShop == "MAHESH20") "Anna Nagar, Chennai" else "Chennai"
                            it[areaTa] = if (cleanShop == "MAHESH20") "அண்ணா நகர், சென்னை" else "சென்னை"
                            it[inviteLink] = "https://nerzo.app/join/$cleanShop"
                            it[subscriptionPlanName] = "14-Day Free Trial"
                            it[trialDaysRemaining] = 14
                            it[isReadOnly] = false
                            it[isDemoDataEnabled] = false
                            it[orderSeq] = 1001
                        }
                    }

                    if (ShopsTable.selectAll().where { ShopsTable.id eq shopId }.any()) {
                        ShopMembershipsTable.insert {
                            it[id] = "${shopId}::${phone}"
                            it[ShopMembershipsTable.shopId] = shopId
                            it[ShopMembershipsTable.userId] = userId
                            it[ShopMembershipsTable.phone] = phone
                            it[role] = grantedRole
                            it[createdAtMs] = now
                        }
                    }
                    grantedRole
                }

                // Bind Customer profile ownership row for authenticated CUSTOMER within the shop
                if (ShopsTable.selectAll().where { ShopsTable.id eq shopId }.any()) {
                    val custByUser = CustomersTable.selectAll().where {
                        (CustomersTable.shopId eq shopId) and (CustomersTable.userId eq userId)
                    }.singleOrNull()
                    if (custByUser == null && authoritativeRole == "CUSTOMER") {
                        val unlinkedPlaceholder = CustomersTable.selectAll().where {
                            (CustomersTable.id eq "${shopId}::cust_me") and (CustomersTable.userId.isNull())
                        }.singleOrNull()
                        if (unlinkedPlaceholder != null) {
                            CustomersTable.update({ CustomersTable.id eq "${shopId}::cust_me" }) {
                                it[CustomersTable.userId] = userId
                                it[CustomersTable.phone] = phone
                                it[isPhoneVerified] = true
                            }
                        } else {
                            val extCustId = "cust_${userId.removePrefix("usr_")}"
                            val custDbId = "${shopId}::$extCustId"
                            if (!CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.any()) {
                                CustomersTable.insert {
                                    it[id] = custDbId
                                    it[externalId] = extCustId
                                    it[CustomersTable.shopId] = shopId
                                    it[CustomersTable.userId] = userId
                                    it[name] = ""
                                    it[CustomersTable.phone] = phone
                                    it[areaEn] = ""
                                    it[areaTa] = ""
                                    it[address] = ""
                                    it[isPhoneVerified] = true
                                    it[depositPerCanInr] = 150
                                }
                            }
                        }
                    }
                }

                val scopes = scopesForRole(authoritativeRole)
                val familyId = UUID.randomUUID().toString()
                val accessJwt = jwtService.issueAccessToken(
                    userId = userId,
                    shopId = shopId,
                    role = authoritativeRole,
                    scopes = scopes,
                    familyId = familyId
                )
                val rawRefresh = CryptoHash.randomOpaqueToken()
                val refreshHash = CryptoHash.sha256Hex(rawRefresh)
                val refreshExp = now + (config.refreshTtlSeconds * 1000L)

                RefreshTokensTable.insert {
                    it[tokenHash] = refreshHash
                    it[RefreshTokensTable.familyId] = familyId
                    it[RefreshTokensTable.userId] = userId
                    it[RefreshTokensTable.shopId] = shopId
                    it[role] = authoritativeRole
                    it[deviceId] = req.deviceId.take(128)
                    it[expiresAtMs] = refreshExp
                    it[isUsed] = false
                    it[isRevoked] = false
                }

                AuthResult.Ok(
                    TokenPairResponse(
                        accessToken = accessJwt,
                        refreshToken = rawRefresh,
                        expiresInSeconds = config.accessTtlSeconds,
                        userId = userId,
                        role = authoritativeRole,
                        shopId = shopId
                    )
                )
            }
        }
    }

    suspend fun rotateRefreshToken(rawToken: String): AuthResult<TokenPairResponse> {
        val hash = CryptoHash.sha256Hex(rawToken)
        val now = clockMs()
        return withContext(Dispatchers.IO) {
            transaction {
                val record = RefreshTokensTable.selectAll()
                    .where { RefreshTokensTable.tokenHash eq hash }
                    .singleOrNull()
                    ?: return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "Invalid refresh token")

                val family = record[RefreshTokensTable.familyId]
                val userId = record[RefreshTokensTable.userId]
                val updated = if (!record[RefreshTokensTable.isUsed] &&
                    !record[RefreshTokensTable.isRevoked] &&
                    now <= record[RefreshTokensTable.expiresAtMs]
                ) {
                    RefreshTokensTable.update({
                        (RefreshTokensTable.tokenHash eq hash) and
                            (RefreshTokensTable.isUsed eq false) and
                            (RefreshTokensTable.isRevoked eq false)
                    }) {
                        it[isUsed] = true
                    }
                } else {
                    0
                }

                if (updated == 0) {
                    // Replay / reuse or concurrent race -> revoke entire token family + invalidate access JWTs immediately
                    RefreshTokensTable.update({ RefreshTokensTable.familyId eq family }) {
                        it[isRevoked] = true
                    }
                    revokeSessionFamily(family, userId, now)
                    return@transaction AuthResult.Fail(HttpStatusCode.Unauthorized, "Refresh token reuse detected; please sign in again")
                }

                val nextRawRefresh = CryptoHash.randomOpaqueToken()
                val nextHash = CryptoHash.sha256Hex(nextRawRefresh)
                val shopId = record[RefreshTokensTable.shopId]
                val role = record[RefreshTokensTable.role]
                val deviceId = record[RefreshTokensTable.deviceId]

                RefreshTokensTable.insert {
                    it[tokenHash] = nextHash
                    it[familyId] = family
                    it[RefreshTokensTable.userId] = userId
                    it[RefreshTokensTable.shopId] = shopId
                    it[RefreshTokensTable.role] = role
                    it[RefreshTokensTable.deviceId] = deviceId
                    it[expiresAtMs] = now + (config.refreshTtlSeconds * 1000L)
                    it[isUsed] = false
                    it[isRevoked] = false
                }

                val nextAccess = jwtService.issueAccessToken(
                    userId = userId,
                    shopId = shopId,
                    role = role,
                    scopes = scopesForRole(role),
                    familyId = family
                )
                AuthResult.Ok(
                    TokenPairResponse(
                        accessToken = nextAccess,
                        refreshToken = nextRawRefresh,
                        expiresInSeconds = config.accessTtlSeconds,
                        userId = userId,
                        role = role,
                        shopId = shopId
                    )
                )
            }
        }
    }

    fun issueStepUpToken(principal: JWTPrincipal, req: StepUpRequest): AuthResult<StepUpResponse> {
        if (!req.biometricVerified) {
            return AuthResult.Fail(HttpStatusCode.Forbidden, "Biometric verification required for step-up")
        }
        val userId = principal.payload.subject
        val shopId = principal.payload.getClaim("shop_id").asString()
        val role = principal.payload.getClaim("role").asString()
        val fam = principal.payload.getClaim("fam").asString().orEmpty().ifBlank { UUID.randomUUID().toString() }
        val existingScopes = principal.payload.getClaim("scopes").asList(String::class.java).orEmpty()
        val token = jwtService.issueAccessToken(
            userId = userId,
            shopId = shopId,
            role = role,
            scopes = (existingScopes + "stepup:verified").distinct(),
            familyId = fam,
            amr = listOf("otp", "bio_step_up"),
            ttlSeconds = config.stepUpTtlSeconds
        )
        return AuthResult.Ok(StepUpResponse(stepUpToken = token, expiresInSeconds = config.stepUpTtlSeconds))
    }

    suspend fun revokeForUserOrToken(userId: String, rawRefreshToken: String?, principalFamilyId: String? = null) {
        val now = clockMs()
        withContext(Dispatchers.IO) {
            transaction {
                if (!rawRefreshToken.isNullOrBlank()) {
                    val hash = CryptoHash.sha256Hex(rawRefreshToken)
                    // Enforce ownership predicate: caller can only revoke tokens belonging to userId
                    val row = RefreshTokensTable.selectAll().where {
                        (RefreshTokensTable.tokenHash eq hash) and (RefreshTokensTable.userId eq userId)
                    }.singleOrNull()
                    if (row != null) {
                        val fam = row[RefreshTokensTable.familyId]
                        RefreshTokensTable.update({
                            (RefreshTokensTable.familyId eq fam) and (RefreshTokensTable.userId eq userId)
                        }) {
                            it[isRevoked] = true
                        }
                        revokeSessionFamily(fam, userId, now)
                        return@transaction
                    }
                }
                val userFamilies = RefreshTokensTable.selectAll()
                    .where { RefreshTokensTable.userId eq userId }
                    .map { it[RefreshTokensTable.familyId] }
                    .toSet()
                RefreshTokensTable.update({ RefreshTokensTable.userId eq userId }) {
                    it[isRevoked] = true
                }
                userFamilies.forEach { fam -> revokeSessionFamily(fam, userId, now) }
                if (!principalFamilyId.isNullOrBlank()) {
                    revokeSessionFamily(principalFamilyId, userId, now)
                }
            }
        }
    }

    fun isSessionRevoked(familyId: String?): Boolean {
        if (familyId.isNullOrBlank()) return true
        return transaction {
            RevokedSessionsTable.selectAll().where { RevokedSessionsTable.familyId eq familyId }.any()
        }
    }

    private fun revokeSessionFamily(familyId: String, userId: String, now: Long) {
        if (!RevokedSessionsTable.selectAll().where { RevokedSessionsTable.familyId eq familyId }.any()) {
            RevokedSessionsTable.insert {
                it[RevokedSessionsTable.familyId] = familyId
                it[RevokedSessionsTable.userId] = userId
                it[revokedAtMs] = now
            }
        }
    }
}

fun Route.authRoutes(
    authService: AuthService,
    ipLimiter: GlobalIpRateLimiter = GlobalIpRateLimiter(),
    trustedProxies: Set<String> = emptySet()
) {
    route("/api/v1/auth") {
        post("/otp/send") {
            val req = call.receive<SendOtpRequest>()
            val ip = extractClientIp(call, trustedProxies)
            when (val res = authService.sendOtp(req.phone, req.shopCode, ip)) {
                is AuthResult.Ok -> call.respond(HttpStatusCode.OK, res.value)
                is AuthResult.Fail -> call.respond(res.status, AuthErrorResponse(res.message))
            }
        }

        post("/otp/verify") {
            if (!ipLimiter.allow(extractClientIp(call, trustedProxies))) {
                call.response.header(HttpHeaders.RetryAfter, "60")
                call.respond(HttpStatusCode.TooManyRequests, ApiErrorResponse("Too many requests", "IP_RATE_LIMITED"))
                return@post
            }
            val req = call.receive<VerifyOtpRequest>()
            when (val res = authService.verifyOtp(req)) {
                is AuthResult.Ok -> call.respond(HttpStatusCode.OK, res.value)
                is AuthResult.Fail -> call.respond(res.status, AuthErrorResponse(res.message))
            }
        }

        post("/refresh") {
            if (!ipLimiter.allow(extractClientIp(call, trustedProxies))) {
                call.response.header(HttpHeaders.RetryAfter, "60")
                call.respond(HttpStatusCode.TooManyRequests, ApiErrorResponse("Too many requests", "IP_RATE_LIMITED"))
                return@post
            }
            val req = call.receive<RefreshTokenRequest>()
            when (val res = authService.rotateRefreshToken(req.refreshToken)) {
                is AuthResult.Ok -> call.respond(HttpStatusCode.OK, res.value)
                is AuthResult.Fail -> call.respond(res.status, AuthErrorResponse(res.message))
            }
        }

        authenticate("auth-jwt") {
            post("/step-up") {
                val principal = call.principal<JWTPrincipal>()!!
                val req = call.receive<StepUpRequest>()
                when (val res = authService.issueStepUpToken(principal, req)) {
                    is AuthResult.Ok -> call.respond(HttpStatusCode.OK, res.value)
                    is AuthResult.Fail -> call.respond(res.status, AuthErrorResponse(res.message))
                }
            }

            post("/logout") {
                val principal = call.principal<JWTPrincipal>()!!
                val fam = principal.payload.getClaim("fam").asString()
                val body = runCatching { call.receive<LogoutRequest>() }.getOrDefault(LogoutRequest())
                authService.revokeForUserOrToken(principal.payload.subject, body.refreshToken, fam)
                call.respond(HttpStatusCode.OK, mapOf("status" to "logged_out"))
            }
        }
    }
}
