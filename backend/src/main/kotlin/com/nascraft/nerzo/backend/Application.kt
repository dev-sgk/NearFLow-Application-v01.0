package com.nascraft.nerzo.backend

import com.nascraft.nerzo.backend.auth.AuthConfig
import com.nascraft.nerzo.backend.auth.AuthService
import com.nascraft.nerzo.backend.auth.JwtTokenService
import com.nascraft.nerzo.backend.auth.Msg91OtpGateway
import com.nascraft.nerzo.backend.auth.OtpRateLimiter
import com.nascraft.nerzo.backend.auth.OtpSmsGateway
import com.nascraft.nerzo.backend.auth.authRoutes
import com.nascraft.nerzo.backend.db.DatabaseFactory
import com.nascraft.nerzo.backend.payments.HttpRazorpayGateway
import com.nascraft.nerzo.backend.payments.PaymentConfig
import com.nascraft.nerzo.backend.payments.PaymentRateLimiter
import com.nascraft.nerzo.backend.payments.PaymentSecurityService
import com.nascraft.nerzo.backend.payments.RazorpayGateway
import com.nascraft.nerzo.backend.payments.paymentRoutes
import com.nascraft.nerzo.backend.routes.nerzoApiRoutes
import com.nascraft.nerzo.backend.security.ApiErrorResponse
import com.nascraft.nerzo.backend.security.ApiSecurityConfig
import com.nascraft.nerzo.backend.security.GlobalIpRateLimiter
import com.nascraft.nerzo.backend.security.HmacRequestVerifier
import com.nascraft.nerzo.backend.security.ValidationException
import com.nascraft.nerzo.backend.service.ForbiddenAccessException
import com.nascraft.nerzo.backend.service.NerzoBackendService
import com.nascraft.nerzo.backend.service.PaymentRequiredException
import com.nascraft.nerzo.backend.service.ResourceNotFoundException
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.ApplicationStopped
import io.ktor.server.application.call
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.doublereceive.DoubleReceive
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.contentLength
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import java.io.Closeable

private const val MAX_REQUEST_BODY_BYTES = 131_072L

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        nerzoModule()
    }.start(wait = true)
}

fun Application.nerzoModule(
    jdbcUrl: String = System.getenv("DATABASE_URL")
        ?: "jdbc:h2:mem:nerzo;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    authConfig: AuthConfig = AuthConfig(),
    smsGateway: OtpSmsGateway = Msg91OtpGateway(authConfig.msg91AuthKey, authConfig.msg91TemplateId),
    otpGenerator: () -> String = { com.nascraft.nerzo.backend.auth.CryptoHash.randomOtp6() },
    paymentConfig: PaymentConfig = PaymentConfig(),
    razorpayGateway: RazorpayGateway = HttpRazorpayGateway(paymentConfig.razorpayKeyId, paymentConfig.razorpayKeySecret),
    paymentRateLimiter: PaymentRateLimiter = PaymentRateLimiter(maxAttempts = paymentConfig.maxAttemptsPerHour),
    apiSecurityConfig: ApiSecurityConfig = ApiSecurityConfig(),
    hmacVerifier: HmacRequestVerifier = HmacRequestVerifier(
        secret = apiSecurityConfig.hmacSigningSecret,
        maxClockSkewMs = apiSecurityConfig.maxClockSkewMs
    ),
    globalIpLimiter: GlobalIpRateLimiter = GlobalIpRateLimiter(maxRequestsPerMinute = apiSecurityConfig.globalIpMaxRequestsPerMinute),
    isProduction: Boolean = System.getenv("NERZO_ENV").equals("production", ignoreCase = true)
) {
    authConfig.validateForEnvironment(isProduction)
    paymentConfig.validateForEnvironment(isProduction)
    apiSecurityConfig.validateForEnvironment(isProduction)

    val dbMode = DatabaseFactory.init(jdbcUrl = jdbcUrl)
    val service = NerzoBackendService()
    val jwtService = JwtTokenService(authConfig)
    val authService = AuthService(
        config = authConfig,
        jwtService = jwtService,
        rateLimiter = OtpRateLimiter(maxAttempts = 3, windowMillis = 60_000L),
        smsGateway = smsGateway,
        otpGenerator = otpGenerator
    )
    val paymentService = PaymentSecurityService(
        config = paymentConfig,
        shopService = service,
        gateway = razorpayGateway,
        rateLimiter = paymentRateLimiter
    )

    monitor.subscribe(ApplicationStopped) {
        (smsGateway as? Closeable)?.close()
        (razorpayGateway as? Closeable)?.close()
        DatabaseFactory.close()
    }

    install(CallLogging)
    // Allow Vercel web frontend & localhost:3000 to call Render API cleanly (CORS + preflight)
    val extraCorsOrigins = System.getenv("CORS_ALLOWED_ORIGINS")
        .orEmpty()
        .split(",")
        .map { it.trim().trimEnd('/') }
        .filter { it.isNotEmpty() }
        .toSet()
    intercept(ApplicationCallPipeline.Plugins) {
        call.response.headers.append("X-Content-Type-Options", "nosniff")
        call.response.headers.append("X-Frame-Options", "DENY")
        call.response.headers.append("Referrer-Policy", "no-referrer")
        val origin = call.request.headers[HttpHeaders.Origin]?.trimEnd('/')
        val isLocalOrigin = origin == "http://localhost:3000" || origin == "http://127.0.0.1:3000"
        val allowed = origin != null && (
            origin in extraCorsOrigins ||
                (!isProduction && isLocalOrigin) ||
                origin == "https://nerzo.app" ||
                origin == "https://www.nerzo.app" ||
                (origin.startsWith("https://") && origin.endsWith(".vercel.app"))
            )
        if (allowed) {
            call.response.headers.append(HttpHeaders.AccessControlAllowOrigin, origin)
            call.response.headers.append(HttpHeaders.Vary, "Origin")
            call.response.headers.append(HttpHeaders.AccessControlAllowCredentials, "true")
            call.response.headers.append(
                HttpHeaders.AccessControlExposeHeaders,
                HttpHeaders.RetryAfter
            )
            call.response.headers.append(
                HttpHeaders.AccessControlAllowHeaders,
                "Authorization, Content-Type, Idempotency-Key, X-Nerzo-Timestamp, X-Nerzo-Nonce, X-Nerzo-Signature"
            )
            call.response.headers.append(
                HttpHeaders.AccessControlAllowMethods,
                "GET, POST, PUT, PATCH, DELETE, OPTIONS"
            )
            if (call.request.local.method == io.ktor.http.HttpMethod.Options) {
                call.respond(HttpStatusCode.NoContent)
                finish()
                return@intercept
            }
        }
    }
    // Reject oversized Content-Length before DoubleReceive buffers bodies in memory
    intercept(ApplicationCallPipeline.Plugins) {
        val len = call.request.contentLength()
        if (len != null && len > MAX_REQUEST_BODY_BYTES) {
            call.respondText(
                """{"error":"Request payload exceeds 128 KB limit","code":"PAYLOAD_TOO_LARGE"}""",
                ContentType.Application.Json,
                HttpStatusCode.PayloadTooLarge
            )
            finish()
            return@intercept
        }
    }
    install(DoubleReceive)
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            prettyPrint = false
        })
    }
    install(Authentication) {
        jwt("auth-jwt") {
            realm = "nerzo"
            verifier(jwtService.verifier())
            validate { credential ->
                val fam = credential.payload.getClaim("fam").asString()
                if (!credential.payload.subject.isNullOrBlank() && !authService.isSessionRevoked(fam)) {
                    JWTPrincipal(credential.payload)
                } else {
                    null
                }
            }
            challenge { _, _ ->
                call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired token"))
            }
        }
    }
    install(StatusPages) {
        exception<ValidationException> { call, cause ->
            call.respond(
                HttpStatusCode.BadRequest,
                ApiErrorResponse(
                    error = cause.message ?: "Validation failed",
                    code = "VALIDATION_ERROR",
                    fieldErrors = cause.fieldErrors
                )
            )
        }
        exception<ResourceNotFoundException> { call, cause ->
            call.respond(
                HttpStatusCode.NotFound,
                ApiErrorResponse(error = cause.message ?: "Resource not found", code = "NOT_FOUND")
            )
        }
        exception<ForbiddenAccessException> { call, cause ->
            call.respond(
                HttpStatusCode.Forbidden,
                ApiErrorResponse(error = cause.message ?: "Forbidden", code = "FORBIDDEN")
            )
        }
        exception<PaymentRequiredException> { call, cause ->
            call.respond(
                HttpStatusCode.PaymentRequired,
                ApiErrorResponse(error = cause.message ?: "Payment required", code = "PAYMENT_REQUIRED")
            )
        }
        exception<IllegalStateException> { call, cause ->
            val safeMessage = when {
                cause.message?.contains("Invalid order status", ignoreCase = true) == true ||
                    cause.message?.contains("Insufficient stock", ignoreCase = true) == true ||
                    cause.message?.contains("Read-Only", ignoreCase = true) == true ||
                    cause.message?.contains("expired", ignoreCase = true) == true -> cause.message!!
                else -> "Invalid request state"
            }
            call.respond(HttpStatusCode.BadRequest, ApiErrorResponse(error = safeMessage, code = "BAD_STATE"))
        }
    }

    val trustedProxies = apiSecurityConfig.trustedProxies
    routing {
        authRoutes(
            authService = authService,
            ipLimiter = globalIpLimiter,
            trustedProxies = trustedProxies
        )
        paymentRoutes(
            paymentService = paymentService,
            shopService = service,
            webhookSecret = paymentConfig.webhookSecret,
            hmacVerifier = hmacVerifier,
            ipLimiter = globalIpLimiter,
            trustedProxies = trustedProxies
        )
        nerzoApiRoutes(
            service = service,
            dbMode = dbMode,
            hmacVerifier = hmacVerifier,
            ipLimiter = globalIpLimiter,
            jwtService = jwtService,
            authService = authService,
            trustedProxies = trustedProxies
        )
    }
}
