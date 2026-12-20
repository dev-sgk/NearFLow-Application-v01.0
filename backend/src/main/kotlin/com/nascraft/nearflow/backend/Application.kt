package com.nascraft.nearflow.backend

import com.nascraft.nearflow.backend.auth.AuthConfig
import com.nascraft.nearflow.backend.auth.AuthService
import com.nascraft.nearflow.backend.auth.JwtTokenService
import com.nascraft.nearflow.backend.auth.Msg91OtpGateway
import com.nascraft.nearflow.backend.auth.OtpRateLimiter
import com.nascraft.nearflow.backend.auth.OtpSmsGateway
import com.nascraft.nearflow.backend.auth.authRoutes
import com.nascraft.nearflow.backend.db.DatabaseFactory
import com.nascraft.nearflow.backend.payments.HttpRazorpayGateway
import com.nascraft.nearflow.backend.payments.PaymentConfig
import com.nascraft.nearflow.backend.payments.PaymentRateLimiter
import com.nascraft.nearflow.backend.payments.PaymentSecurityService
import com.nascraft.nearflow.backend.payments.RazorpayGateway
import com.nascraft.nearflow.backend.payments.paymentRoutes
import com.nascraft.nearflow.backend.routes.nearFlowApiRoutes
import com.nascraft.nearflow.backend.security.ApiErrorResponse
import com.nascraft.nearflow.backend.security.ApiSecurityConfig
import com.nascraft.nearflow.backend.security.GlobalIpRateLimiter
import com.nascraft.nearflow.backend.security.HmacRequestVerifier
import com.nascraft.nearflow.backend.security.ValidationException
import com.nascraft.nearflow.backend.service.ForbiddenAccessException
import com.nascraft.nearflow.backend.service.NearFlowBackendService
import com.nascraft.nearflow.backend.service.PaymentRequiredException
import com.nascraft.nearflow.backend.service.ResourceNotFoundException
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
        nearFlowModule()
    }.start(wait = true)
}

fun Application.nearFlowModule(
    jdbcUrl: String = System.getenv("DATABASE_URL")
        ?: "jdbc:h2:mem:nearflow;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    authConfig: AuthConfig = AuthConfig(),
    smsGateway: OtpSmsGateway = Msg91OtpGateway(authConfig.msg91AuthKey, authConfig.msg91TemplateId),
    otpGenerator: () -> String = { com.nascraft.nearflow.backend.auth.CryptoHash.randomOtp6() },
    paymentConfig: PaymentConfig = PaymentConfig(),
    razorpayGateway: RazorpayGateway = HttpRazorpayGateway(paymentConfig.razorpayKeyId, paymentConfig.razorpayKeySecret),
    paymentRateLimiter: PaymentRateLimiter = PaymentRateLimiter(maxAttempts = paymentConfig.maxAttemptsPerHour),
    apiSecurityConfig: ApiSecurityConfig = ApiSecurityConfig(),
    hmacVerifier: HmacRequestVerifier = HmacRequestVerifier(
        secret = apiSecurityConfig.hmacSigningSecret,
        maxClockSkewMs = apiSecurityConfig.maxClockSkewMs
    ),
    globalIpLimiter: GlobalIpRateLimiter = GlobalIpRateLimiter(maxRequestsPerMinute = apiSecurityConfig.globalIpMaxRequestsPerMinute),
    isProduction: Boolean = System.getenv("NEARFLOW_ENV").equals("production", ignoreCase = true)
) {
    authConfig.validateForEnvironment(isProduction)
    paymentConfig.validateForEnvironment(isProduction)
    apiSecurityConfig.validateForEnvironment(isProduction)

    val dbMode = DatabaseFactory.init(jdbcUrl = jdbcUrl)
    val service = NearFlowBackendService()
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
    }

    install(CallLogging)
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
            realm = "nearflow"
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
        nearFlowApiRoutes(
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
