package com.nascraft.nerzo.backend.routes

import com.nascraft.nerzo.backend.auth.AuthService
import com.nascraft.nerzo.backend.auth.JwtTokenService
import com.nascraft.nerzo.backend.model.*
import com.nascraft.nerzo.backend.security.ApiErrorResponse
import com.nascraft.nerzo.backend.security.GlobalIpRateLimiter
import com.nascraft.nerzo.backend.security.HmacRequestVerifier
import com.nascraft.nerzo.backend.security.RequestValidators
import com.nascraft.nerzo.backend.security.SHOP_CODE_REGEX
import com.nascraft.nerzo.backend.security.extractClientIp
import com.nascraft.nerzo.backend.security.secured
import com.nascraft.nerzo.backend.service.CallerContext
import com.nascraft.nerzo.backend.service.NerzoBackendService
import io.ktor.http.*
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*

private fun ApplicationCall.callerContext(): CallerContext {
    val p = principal<JWTPrincipal>() ?: error("Missing authenticated principal")
    return CallerContext(
        shopId = p.payload.getClaim("shop_id").asString().orEmpty(),
        userId = p.payload.subject.orEmpty(),
        role = p.payload.getClaim("role").asString().orEmpty()
    )
}

private fun parseOptionalCaller(
    call: ApplicationCall,
    jwtService: JwtTokenService,
    authService: AuthService
): CallerContext? {
    val authHeader = call.request.headers[HttpHeaders.Authorization] ?: return null
    val rawToken = authHeader.removePrefix("Bearer ").trim()
    if (rawToken.isBlank() || rawToken == authHeader) return null
    return runCatching {
        val decoded = jwtService.verifier().verify(rawToken)
        val fam = decoded.getClaim("fam").asString()
        if (authService.isSessionRevoked(fam)) return null
        val userId = decoded.subject ?: return null
        val shopId = decoded.getClaim("shop_id").asString() ?: return null
        val role = decoded.getClaim("role").asString() ?: "CUSTOMER"
        CallerContext(shopId = shopId, userId = userId, role = role)
    }.getOrNull()
}

fun Route.nerzoApiRoutes(
    service: NerzoBackendService,
    dbMode: String,
    hmacVerifier: HmacRequestVerifier,
    ipLimiter: GlobalIpRateLimiter,
    jwtService: JwtTokenService,
    authService: AuthService,
    trustedProxies: Set<String> = emptySet()
) {
    get("/") {
        call.respondText(
            """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1" />
              <title>Nerzo API Server</title>
              <style>
                body { font-family: system-ui, -apple-system, sans-serif; background: #f5f7fc; color: #131836; margin: 40px auto; max-width: 680px; padding: 0 20px; }
                .card { background: #fff; border: 1px solid #e1e6f2; border-radius: 16px; padding: 24px; }
                .badge { display: inline-block; background: #e3ef4f; color: #1f06ac; font-weight: 700; padding: 4px 10px; border-radius: 999px; font-size: 12px; }
                a { color: #0f42c0; text-decoration: none; font-weight: 600; }
                a:hover { text-decoration: underline; }
                li { margin: 8px 0; }
              </style>
            </head>
            <body>
              <div class="card">
                <span class="badge">RUNNING</span>
                <h1>Nerzo Backend API</h1>
                <p>The Nerzo Ktor server is running locally. The user interface is the Android app (running on your emulator/device).</p>
                <h3>Available Public Endpoints</h3>
                <ul>
                  <li><a href="/health">/health</a> &mdash; Server &amp; database health JSON</li>
                  <li><a href="/api/v1/shops/NERZO/snapshot">/api/v1/shops/NERZO/snapshot</a> &mdash; Default storefront catalog JSON</li>
                  <li><a href="/api/v1/shops/MAHESH20/snapshot">/api/v1/shops/MAHESH20/snapshot</a> &mdash; Demo storefront catalog JSON</li>
                </ul>
              </div>
            </body>
            </html>
            """.trimIndent(),
            ContentType.Text.Html
        )
    }

    get("/health") {
        call.respond(HealthResponse(status = "ok", database = dbMode))
    }

    route("/api/v1") {
        // Storefront read: unauthenticated callers receive redacted catalog only; authenticated callers receive role-scoped data
        get("/shops/{code}/snapshot") {
            if (!ipLimiter.allow(extractClientIp(call, trustedProxies))) {
                call.response.header(HttpHeaders.RetryAfter, "60")
                call.respond(HttpStatusCode.TooManyRequests, ApiErrorResponse("Rate limit exceeded", "IP_RATE_LIMITED"))
                return@get
            }
            val code = call.parameters["code"]?.trim().orEmpty()
            if (!SHOP_CODE_REGEX.matches(code.uppercase())) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse("Invalid shop code format", "INVALID_SHOP_CODE"))
                return@get
            }
            val demo = call.request.queryParameters["demo"]?.toBooleanStrictOrNull() ?: false
            val optionalCaller = parseOptionalCaller(call, jwtService, authService)
            call.response.header(HttpHeaders.CacheControl, "private, no-store, no-cache")
            call.response.header(HttpHeaders.Pragma, "no-cache")
            call.respond(service.getOrSeedSnapshot(code, demo, optionalCaller))
        }

        // Centralized API Gateway Auth + OAuth 2.0 Scopes + Tenant Isolation + HMAC Signing
        authenticate("auth-jwt") {
            secured("write:shop", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                put("/shops/{code}") {
                    val code = call.parameters["code"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<UpdateShopRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.updateShop(code, body, call.callerContext()))
                }

                post("/shops/{code}/staff") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<AddStaffRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.addStaff(code, body, call.callerContext()))
                }

                post("/shops/{code}/onboarding/signup") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<OwnerSignupRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.signUpOwner(code, body.email, call.callerContext()))
                }

                post("/shops/{code}/onboarding/wizard") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<SetupWizardRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.setupWizard(code, body, call.callerContext()))
                }
            }

            secured("write:orders", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                post("/shops/{code}/orders") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<PlaceOrderRequest>()
                    RequestValidators.validate(body)
                    call.respond(HttpStatusCode.Created, service.placeOrder(code, body, call.callerContext()))
                }

                patch("/orders/{orderId}/status") {
                    val orderId = call.parameters["orderId"] ?: return@patch call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<UpdateOrderStatusRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.updateOrderStatus(orderId, body, call.callerContext()))
                }

                post("/orders/{orderId}/cancel") {
                    val orderId = call.parameters["orderId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    call.respond(service.cancelOrder(orderId, call.callerContext()))
                }

                post("/orders/{orderId}/rate") {
                    val orderId = call.parameters["orderId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<RateOrderRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.rateOrder(orderId, body.rating, call.callerContext()))
                }

                post("/shops/{code}/recurring") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<SaveRecurringRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.saveRecurringPlan(code, body, call.callerContext()))
                }

                post("/recurring/{planId}/skip") {
                    val planId = call.parameters["planId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    call.respond(service.skipNextRecurring(planId, call.callerContext()))
                }

                post("/recurring/{planId}/pause") {
                    val planId = call.parameters["planId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<PauseRecurringRequest>()
                    RequestValidators.validatePauseDays(body.days)
                    call.respond(service.pauseRecurring(planId, body.days, call.callerContext()))
                }

                delete("/recurring/{planId}") {
                    val planId = call.parameters["planId"] ?: return@delete call.respond(HttpStatusCode.BadRequest)
                    call.respond(service.deleteRecurring(planId, call.callerContext()))
                }
            }

            secured("write:deliveries", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                post("/orders/{orderId}/deliver") {
                    val orderId = call.parameters["orderId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<DeliverOrderRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.markDelivered(orderId, body, call.callerContext()))
                }
            }

            secured("write:customers", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                post("/shops/{code}/customers") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<AddCustomerRequest>()
                    RequestValidators.validate(body)
                    call.respond(HttpStatusCode.Created, service.addCustomer(code, body, call.callerContext()))
                }
            }

            secured("write:address", "write:customers", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                put("/shops/{code}/customers/{customerId}") {
                    val code = call.parameters["code"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                    val customerId = call.parameters["customerId"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<UpdateCustomerRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.updateCustomer(code, customerId, body, call.callerContext()))
                }
            }

            secured("write:products", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                post("/shops/{code}/products") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<SaveProductRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.saveProduct(code, body, call.callerContext()))
                }

                post("/shops/{code}/batches") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<AddBatchRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.addBatch(code, body, call.callerContext()))
                }

                post("/shops/{code}/consumables/{consumableId}/adjust") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val conId = call.parameters["consumableId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<AdjustConsumableRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.adjustConsumable(code, conId, body.delta, call.callerContext()))
                }
            }

            secured("write:billing", "write:shop", verifier = hmacVerifier, ipLimiter = ipLimiter, trustedProxies = trustedProxies) {
                post("/shops/{code}/expenses") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<AddExpenseRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.addExpense(code, body, call.callerContext()))
                }
            }

            // Critical billing & subscription endpoints require HMAC-SHA256 Request Signing + Step-Up + write:billing scope
            secured(
                "write:billing",
                verifier = hmacVerifier,
                ipLimiter = ipLimiter,
                requireSignedRequest = true,
                requireStepUp = true,
                trustedProxies = trustedProxies
            ) {
                post("/shops/{code}/customers/{customerId}/payments") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val customerId = call.parameters["customerId"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<RecordPaymentRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.recordPayment(code, customerId, body, call.callerContext()))
                }

                post("/shops/{code}/subscription/upgrade") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<UpgradeSubscriptionRequest>()
                    RequestValidators.validate(body)
                    call.respond(service.upgradeSubscription(code, body, call.callerContext()))
                }

                post("/shops/{code}/read-only") {
                    val code = call.parameters["code"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val body = call.receive<SetReadOnlyRequest>()
                    call.respond(service.setReadOnly(code, body.readOnly, call.callerContext()))
                }
            }
        }
    }
}
