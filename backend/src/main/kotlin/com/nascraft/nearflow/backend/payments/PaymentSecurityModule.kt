package com.nascraft.nearflow.backend.payments

import com.nascraft.nearflow.backend.auth.CryptoHash
import com.nascraft.nearflow.backend.db.PaymentIdempotencyKeysTable
import com.nascraft.nearflow.backend.db.PaymentTransactionsTable
import com.nascraft.nearflow.backend.db.ProcessedWebhookEventsTable
import com.nascraft.nearflow.backend.db.ShopsTable
import com.nascraft.nearflow.backend.model.UpgradeSubscriptionRequest
import com.nascraft.nearflow.backend.security.ApiErrorResponse
import com.nascraft.nearflow.backend.security.GlobalIpRateLimiter
import com.nascraft.nearflow.backend.security.HmacRequestVerifier
import com.nascraft.nearflow.backend.security.extractClientIp
import com.nascraft.nearflow.backend.security.secured
import com.nascraft.nearflow.backend.service.NearFlowBackendService
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.basicAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.principal
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.io.Closeable
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class PaymentConfig(
    val merchantId: String = System.getenv("RAZORPAY_MERCHANT_ID") ?: "nearflow_merchant_live",
    val razorpayKeyId: String = System.getenv("RAZORPAY_KEY_ID").orEmpty(),
    val razorpayKeySecret: String = System.getenv("RAZORPAY_KEY_SECRET") ?: "nearflow-dev-razorpay-secret",
    val webhookSecret: String = System.getenv("RAZORPAY_WEBHOOK_SECRET") ?: "nearflow-dev-webhook-secret",
    val maxAttemptsPerHour: Int = 10,
    val idempotencyTtlMillis: Long = 24L * 3600L * 1000L
) {
    fun validateForEnvironment(isProduction: Boolean) {
        if (isProduction) {
            require(razorpayKeyId.isNotBlank()) { "RAZORPAY_KEY_ID is required in production" }
            require(razorpayKeySecret.isNotBlank() && razorpayKeySecret != "nearflow-dev-razorpay-secret") {
                "Production mode requires non-default RAZORPAY_KEY_SECRET"
            }
            require(webhookSecret.isNotBlank() && webhookSecret != "nearflow-dev-webhook-secret") {
                "Production mode requires non-default RAZORPAY_WEBHOOK_SECRET"
            }
        }
    }
}

@Serializable
data class CreateSubscriptionOrderRequest(
    val planId: String,
    val isAnnual: Boolean = false,
    val clientExpectedPaise: Long? = null
)

@Serializable
data class CreateSubscriptionOrderResponse(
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
data class VerifySubscriptionPaymentRequest(
    val razorpayOrderId: String,
    val razorpayPaymentId: String,
    val razorpaySignature: String,
    val merchantId: String,
    val amountPaise: Long,
    val currency: String = "INR",
    val tokenId: String? = null
)

@Serializable
data class VerifySubscriptionPaymentResponse(
    val status: String,
    val txId: String,
    val planName: String,
    val trialDaysRemaining: Int,
    val tokenId: String,
    val verifiedAtMs: Long
)

@Serializable
data class PaymentErrorResponse(val error: String, val code: String)

data class CanonicalPlanPrice(
    val planId: String,
    val isAnnual: Boolean,
    val subtotalInr: Int,
    val gstInr: Int,
    val totalInr: Int,
    val expectedAmountPaise: Long
)

/**
 * Authoritative server-side subscription catalog (never trusts client-supplied amounts).
 */
object CanonicalSubscriptionCatalog {
    fun resolvePrice(planId: String, isAnnual: Boolean): CanonicalPlanPrice? {
        val subtotalInr = when (planId.lowercase()) {
            "starter" -> if (isAnnual) 4990 else 499
            "growth" -> if (isAnnual) 9990 else 999
            "pro" -> if (isAnnual) 19990 else 1999
            else -> return null
        }
        val gstInr = (subtotalInr * 18 + 50) / 100
        val totalInr = subtotalInr + gstInr
        return CanonicalPlanPrice(
            planId = planId.lowercase(),
            isAnnual = isAnnual,
            subtotalInr = subtotalInr,
            gstInr = gstInr,
            totalInr = totalInr,
            expectedAmountPaise = totalInr * 100L
        )
    }
}

data class PaymentRateLimitResult(
    val allowed: Boolean,
    val remaining: Int,
    val retryAfterSeconds: Long
)

/**
 * Sliding-window per-user rate limiter enforcing max 10 payment attempts per hour.
 */
class PaymentRateLimiter(
    private val maxAttempts: Int = 10,
    private val windowMillis: Long = 3_600_000L,
    private val maxBuckets: Int = 10_000,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val buckets = ConcurrentHashMap<String, ArrayDeque<Long>>()

    fun tryAcquire(userKey: String): PaymentRateLimitResult {
        val nowMs = clockMs()
        if (buckets.size > maxBuckets && !buckets.containsKey(userKey)) {
            buckets.entries.removeIf { (_, q) ->
                synchronized(q) {
                    while (q.isNotEmpty() && nowMs - q.first() >= windowMillis) q.removeFirst()
                    q.isEmpty()
                }
            }
            if (buckets.size > maxBuckets) {
                return PaymentRateLimitResult(allowed = false, remaining = 0, retryAfterSeconds = 60L)
            }
        }
        val queue = buckets.computeIfAbsent(userKey) { ArrayDeque() }
        synchronized(queue) {
            while (queue.isNotEmpty() && nowMs - queue.first() >= windowMillis) {
                queue.removeFirst()
            }
            if (queue.size >= maxAttempts) {
                val oldestRemainingMs = (windowMillis - (nowMs - queue.first())).coerceAtLeast(1_000L)
                return PaymentRateLimitResult(
                    allowed = false,
                    remaining = 0,
                    retryAfterSeconds = (oldestRemainingMs + 999L) / 1000L
                )
            }
            queue.addLast(nowMs)
            return PaymentRateLimitResult(
                allowed = true,
                remaining = (maxAttempts - queue.size).coerceAtLeast(0),
                retryAfterSeconds = 0L
            )
        }
    }
}

object RazorpaySignatureVerifier {
    fun hmacSha256Hex(payload: String, secret: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    fun verifyPaymentSignature(
        orderId: String,
        paymentId: String,
        providedSignature: String,
        keySecret: String
    ): Boolean {
        val expectedHex = hmacSha256Hex("$orderId|$paymentId", keySecret)
        return MessageDigest.isEqual(
            expectedHex.lowercase().toByteArray(Charsets.UTF_8),
            providedSignature.trim().lowercase().toByteArray(Charsets.UTF_8)
        )
    }

    fun verifyWebhookSignature(
        rawBody: String,
        providedSignature: String,
        webhookSecret: String
    ): Boolean {
        val expectedHex = hmacSha256Hex(rawBody, webhookSecret)
        return MessageDigest.isEqual(
            expectedHex.lowercase().toByteArray(Charsets.UTF_8),
            providedSignature.trim().lowercase().toByteArray(Charsets.UTF_8)
        )
    }
}

data class GatewayOrderResult(val razorpayOrderId: String)

data class GatewayPaymentSnapshot(
    val paymentId: String,
    val orderId: String,
    val amountPaise: Long,
    val currency: String,
    val status: String,
    val tokenId: String
)

interface RazorpayGateway {
    suspend fun createOrder(amountPaise: Long, currency: String, receipt: String, notes: Map<String, String>): GatewayOrderResult
    suspend fun fetchPayment(paymentId: String, expectedOrderId: String, expectedAmountPaise: Long): GatewayPaymentSnapshot
}

/**
 * Production Razorpay Orders & Payments REST adapter with safe dev fallback when RAZORPAY_KEY_ID is unset.
 */
class HttpRazorpayGateway(
    private val keyId: String,
    private val keySecret: String,
    private val allowDevStub: Boolean = !System.getenv("NEARFLOW_ENV").equals("production", ignoreCase = true),
    private val httpClient: HttpClient = HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(5, TimeUnit.SECONDS)
                readTimeout(15, TimeUnit.SECONDS)
                writeTimeout(15, TimeUnit.SECONDS)
                callTimeout(15, TimeUnit.SECONDS)
            }
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000L
            requestTimeoutMillis = 15_000L
            socketTimeoutMillis = 15_000L
        }
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }
) : RazorpayGateway, Closeable {
    private val json = Json { ignoreUnknownKeys = true }
    private val paymentIdRegex = Regex("^[A-Za-z0-9_-]{4,64}$")

    override suspend fun createOrder(
        amountPaise: Long,
        currency: String,
        receipt: String,
        notes: Map<String, String>
    ): GatewayOrderResult {
        if (keyId.isBlank()) {
            check(allowDevStub) { "Razorpay keyId must be configured in production" }
            return GatewayOrderResult(razorpayOrderId = "order_dev_${UUID.randomUUID().toString().replace("-", "").take(14)}")
        }
        val bodyJson = buildJsonObject {
            put("amount", amountPaise)
            put("currency", currency)
            put("receipt", receipt.take(40))
            put("payment_capture", 1)
            if (notes.isNotEmpty()) {
                put("notes", buildJsonObject {
                    notes.forEach { (k, v) -> put(k.take(32), v.take(128)) }
                })
            }
        }.toString()
        val res = httpClient.post("https://api.razorpay.com/v1/orders") {
            basicAuth(keyId, keySecret)
            contentType(ContentType.Application.Json)
            setBody(bodyJson)
        }
        check(res.status.isSuccess()) { "Razorpay order creation failed (${res.status.value})" }
        val root = json.parseToJsonElement(res.bodyAsText()).jsonObject
        val id = root["id"]?.jsonPrimitive?.content ?: error("Missing Razorpay order id")
        return GatewayOrderResult(razorpayOrderId = id)
    }

    override suspend fun fetchPayment(
        paymentId: String,
        expectedOrderId: String,
        expectedAmountPaise: Long
    ): GatewayPaymentSnapshot {
        require(paymentIdRegex.matches(paymentId)) { "Invalid Razorpay payment id format" }
        if (keyId.isBlank()) {
            check(allowDevStub) { "Razorpay keyId must be configured in production" }
            return GatewayPaymentSnapshot(
                paymentId = paymentId,
                orderId = expectedOrderId,
                amountPaise = expectedAmountPaise,
                currency = "INR",
                status = "captured",
                tokenId = "tok_dev_${paymentId.takeLast(8)}"
            )
        }
        val encodedPaymentId = paymentId.encodeURLPathPart()
        val res = httpClient.get("https://api.razorpay.com/v1/payments/$encodedPaymentId") {
            basicAuth(keyId, keySecret)
        }
        check(res.status.isSuccess()) { "Razorpay payment lookup failed (${res.status.value})" }
        val root = json.parseToJsonElement(res.bodyAsText()).jsonObject
        return GatewayPaymentSnapshot(
            paymentId = root["id"]?.jsonPrimitive?.content ?: paymentId,
            orderId = root["order_id"]?.jsonPrimitive?.content ?: "",
            amountPaise = root["amount"]?.jsonPrimitive?.longOrNull ?: -1L,
            currency = root["currency"]?.jsonPrimitive?.content ?: "",
            status = root["status"]?.jsonPrimitive?.content ?: "",
            tokenId = root["token_id"]?.jsonPrimitive?.content ?: "tok_${paymentId.takeLast(8)}"
        )
    }

    override fun close() {
        httpClient.close()
    }
}

sealed class PaymentHttpResult {
    data class JsonResponse(val status: HttpStatusCode, val bodyJson: String, val retryAfterSec: Long? = null) : PaymentHttpResult()
}

class PaymentSecurityService(
    private val config: PaymentConfig,
    private val shopService: NearFlowBackendService,
    private val gateway: RazorpayGateway,
    private val rateLimiter: PaymentRateLimiter,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun createSubscriptionOrder(
        shopId: String,
        userId: String,
        idempotencyKey: String?,
        rawBody: String
    ): PaymentHttpResult {
        if (idempotencyKey.isNullOrBlank()) {
            return errorJson(HttpStatusCode.BadRequest, "Missing Idempotency-Key header", "IDEMPOTENCY_KEY_REQUIRED")
        }
        val rate = rateLimiter.tryAcquire("$shopId:$userId")
        if (!rate.allowed) {
            return PaymentHttpResult.JsonResponse(
                status = HttpStatusCode.TooManyRequests,
                bodyJson = json.encodeToString(PaymentErrorResponse("Payment rate limit exceeded (max 10 attempts/hour)", "RATE_LIMITED")),
                retryAfterSec = rate.retryAfterSeconds
            )
        }

        val req = runCatching { json.decodeFromString<CreateSubscriptionOrderRequest>(rawBody) }.getOrNull()
            ?: return errorJson(HttpStatusCode.BadRequest, "Invalid order payload", "INVALID_PAYLOAD")
        val requestHash = CryptoHash.sha256Hex("${req.planId.lowercase()}|${req.isAnnual}|${req.clientExpectedPaise}")
        val endpoint = "POST /api/v1/payments/razorpay/order"

        withContext(Dispatchers.IO) {
            lookupIdempotentReplay(idempotencyKey, userId, endpoint, requestHash)
        }?.let { return it }

        val price = CanonicalSubscriptionCatalog.resolvePrice(req.planId, req.isAnnual)
            ?: return withContext(Dispatchers.IO) {
                storeAndReturn(
                    idempotencyKey, userId, endpoint, requestHash,
                    errorJson(HttpStatusCode.BadRequest, "Unknown subscription plan", "INVALID_PLAN")
                )
            }

        if (req.clientExpectedPaise != null && req.clientExpectedPaise != price.expectedAmountPaise) {
            return errorJson(
                HttpStatusCode.BadRequest,
                "Client amount tampered: expected ${price.expectedAmountPaise} paise",
                "AMOUNT_TAMPERED"
            )
        }

        val shopExists = withContext(Dispatchers.IO) {
            transaction {
                ShopsTable.selectAll().where { ShopsTable.id eq shopId }.any()
            }
        }
        if (!shopExists) {
            return errorJson(HttpStatusCode.NotFound, "Shop not found", "SHOP_NOT_FOUND")
        }

        val gwOrder = gateway.createOrder(
            amountPaise = price.expectedAmountPaise,
            currency = "INR",
            receipt = "nf_${shopId.take(16)}_${clockMs()}",
            notes = mapOf("shop_id" to shopId, "plan_id" to price.planId)
        )

        val txId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val now = clockMs()
        withContext(Dispatchers.IO) {
            transaction {
                PaymentTransactionsTable.insert {
                    it[PaymentTransactionsTable.txId] = txId
                    it[PaymentTransactionsTable.shopId] = shopId
                    it[PaymentTransactionsTable.userId] = userId
                    it[merchantId] = config.merchantId
                    it[razorpayOrderId] = gwOrder.razorpayOrderId
                    it[razorpayPaymentId] = null
                    it[razorpaySignature] = null
                    it[tokenId] = null
                    it[planId] = price.planId
                    it[isAnnual] = price.isAnnual
                    it[expectedAmountPaise] = price.expectedAmountPaise
                    it[currency] = "INR"
                    it[status] = "CREATED"
                    it[PaymentTransactionsTable.idempotencyKey] = idempotencyKey
                    it[createdAtMs] = now
                }
            }
        }

        val payload = json.encodeToString(
            CreateSubscriptionOrderResponse(
                txId = txId,
                merchantId = config.merchantId,
                razorpayKeyId = config.razorpayKeyId.ifBlank { "rzp_test_nearflow_demo" },
                razorpayOrderId = gwOrder.razorpayOrderId,
                amountPaise = price.expectedAmountPaise,
                subtotalInr = price.subtotalInr,
                gstInr = price.gstInr,
                currency = "INR",
                planId = price.planId,
                isAnnual = price.isAnnual,
                tokenize = true
            )
        )
        return withContext(Dispatchers.IO) {
            storeAndReturn(
                idempotencyKey, userId, endpoint, requestHash,
                PaymentHttpResult.JsonResponse(HttpStatusCode.Created, payload)
            )
        }
    }

    suspend fun verifyAndActivateSubscription(
        shopId: String,
        userId: String,
        idempotencyKey: String?,
        rawBody: String
    ): PaymentHttpResult {
        if (idempotencyKey.isNullOrBlank()) {
            return errorJson(HttpStatusCode.BadRequest, "Missing Idempotency-Key header", "IDEMPOTENCY_KEY_REQUIRED")
        }
        val rate = rateLimiter.tryAcquire("$shopId:$userId")
        if (!rate.allowed) {
            return PaymentHttpResult.JsonResponse(
                status = HttpStatusCode.TooManyRequests,
                bodyJson = json.encodeToString(PaymentErrorResponse("Payment rate limit exceeded (max 10 attempts/hour)", "RATE_LIMITED")),
                retryAfterSec = rate.retryAfterSeconds
            )
        }

        val req = runCatching { json.decodeFromString<VerifySubscriptionPaymentRequest>(rawBody) }.getOrNull()
            ?: return errorJson(HttpStatusCode.BadRequest, "Invalid verification payload", "INVALID_PAYLOAD")
        val requestHash = CryptoHash.sha256Hex(
            "${req.razorpayOrderId}|${req.razorpayPaymentId}|${req.razorpaySignature}|${req.merchantId}|${req.amountPaise}|${req.currency}|${req.tokenId.orEmpty()}"
        )
        val endpoint = "POST /api/v1/payments/razorpay/verify"

        withContext(Dispatchers.IO) {
            lookupIdempotentReplay(idempotencyKey, userId, endpoint, requestHash)
        }?.let { return it }

        if (req.merchantId != config.merchantId) {
            return errorJson(HttpStatusCode.Forbidden, "Merchant ID mismatch", "MERCHANT_MISMATCH")
        }

        val txRow = withContext(Dispatchers.IO) {
            transaction {
                PaymentTransactionsTable.selectAll().where {
                    (PaymentTransactionsTable.razorpayOrderId eq req.razorpayOrderId) and
                        (PaymentTransactionsTable.shopId eq shopId)
                }.singleOrNull()
            }
        } ?: return errorJson(HttpStatusCode.NotFound, "Payment order not found", "ORDER_NOT_FOUND")

        if (txRow[PaymentTransactionsTable.status] != "CREATED") {
            return errorJson(
                HttpStatusCode.Conflict,
                "Payment order already processed or cancelled",
                "ORDER_ALREADY_PROCESSED"
            )
        }

        val expectedPaise = txRow[PaymentTransactionsTable.expectedAmountPaise]
        if (req.amountPaise != expectedPaise || !req.currency.equals("INR", ignoreCase = true)) {
            return errorJson(HttpStatusCode.BadRequest, "Amount or currency validation failed", "AMOUNT_MISMATCH")
        }

        if (!RazorpaySignatureVerifier.verifyPaymentSignature(
                orderId = req.razorpayOrderId,
                paymentId = req.razorpayPaymentId,
                providedSignature = req.razorpaySignature,
                keySecret = config.razorpayKeySecret
            )
        ) {
            return errorJson(HttpStatusCode.Unauthorized, "Invalid payment signature", "INVALID_SIGNATURE")
        }

        val gwPayment = gateway.fetchPayment(req.razorpayPaymentId, req.razorpayOrderId, expectedPaise)
        if (!gwPayment.status.equals("captured", ignoreCase = true)) {
            return errorJson(HttpStatusCode.BadRequest, "Payment not captured at gateway", "PAYMENT_NOT_CAPTURED")
        }
        if (gwPayment.orderId != req.razorpayOrderId ||
            gwPayment.amountPaise != expectedPaise ||
            !gwPayment.currency.equals("INR", ignoreCase = true)
        ) {
            return errorJson(HttpStatusCode.BadRequest, "Gateway transaction mismatch", "GATEWAY_MISMATCH")
        }

        val resolvedToken = gwPayment.tokenId.ifBlank { req.tokenId.orEmpty() }
        val txId = txRow[PaymentTransactionsTable.txId]
        val planId = txRow[PaymentTransactionsTable.planId]
        val isAnnual = txRow[PaymentTransactionsTable.isAnnual]

        val activationResult = withContext(Dispatchers.IO) {
            transaction {
                val updatedRows = PaymentTransactionsTable.update({
                    (PaymentTransactionsTable.txId eq txId) and
                        (PaymentTransactionsTable.status eq "CREATED")
                }) {
                    it[razorpayPaymentId] = req.razorpayPaymentId
                    it[razorpaySignature] = req.razorpaySignature
                    it[tokenId] = resolvedToken
                    it[status] = "CAPTURED"
                }
                if (updatedRows == 0) {
                    return@transaction null
                }
                val shopCode = ShopsTable.selectAll().where { ShopsTable.id eq shopId }
                    .singleOrNull()?.get(ShopsTable.code)
                    ?: return@transaction "SHOP_MISSING"
                shopService.upgradeSubscription(
                    shopCode = shopCode,
                    req = UpgradeSubscriptionRequest(planId = planId, isAnnual = isAnnual),
                    bypassPaymentProofCheck = true
                )
            }
        }

        if (activationResult == null) {
            return errorJson(HttpStatusCode.Conflict, "Payment order already captured", "ORDER_ALREADY_PROCESSED")
        }
        if (activationResult == "SHOP_MISSING") {
            return errorJson(HttpStatusCode.NotFound, "Shop not found", "SHOP_NOT_FOUND")
        }
        val updatedSnapshot = activationResult as com.nascraft.nearflow.backend.model.ShopSnapshotDto

        val responseJson = json.encodeToString(
            VerifySubscriptionPaymentResponse(
                status = "CAPTURED",
                txId = txId,
                planName = updatedSnapshot.shop.subscriptionPlanName,
                trialDaysRemaining = updatedSnapshot.shop.trialDaysRemaining,
                tokenId = resolvedToken,
                verifiedAtMs = clockMs()
            )
        )
        return withContext(Dispatchers.IO) {
            storeAndReturn(
                idempotencyKey, userId, endpoint, requestHash,
                PaymentHttpResult.JsonResponse(HttpStatusCode.OK, responseJson)
            )
        }
    }

    private fun lookupIdempotentReplay(
        key: String,
        userId: String,
        endpoint: String,
        requestHash: String
    ): PaymentHttpResult? = transaction {
        val now = clockMs()
        val row = PaymentIdempotencyKeysTable.selectAll().where {
            (PaymentIdempotencyKeysTable.idempotencyKey eq key) and
                (PaymentIdempotencyKeysTable.userId eq userId) and
                (PaymentIdempotencyKeysTable.endpoint eq endpoint)
        }.singleOrNull() ?: return@transaction null

        if (now > row[PaymentIdempotencyKeysTable.expiresAtMs]) return@transaction null

        if (row[PaymentIdempotencyKeysTable.requestHash] != requestHash) {
            return@transaction errorJson(
                HttpStatusCode.Conflict,
                "Idempotency-Key reused with different request payload",
                "IDEMPOTENCY_CONFLICT"
            )
        }
        PaymentHttpResult.JsonResponse(
            status = HttpStatusCode.fromValue(row[PaymentIdempotencyKeysTable.responseStatus]),
            bodyJson = row[PaymentIdempotencyKeysTable.responseBody]
        )
    }

    private fun storeAndReturn(
        key: String,
        userId: String,
        endpoint: String,
        requestHash: String,
        res: PaymentHttpResult.JsonResponse
    ): PaymentHttpResult.JsonResponse {
        val now = clockMs()
        transaction {
            val exists = PaymentIdempotencyKeysTable.selectAll().where {
                (PaymentIdempotencyKeysTable.idempotencyKey eq key) and
                    (PaymentIdempotencyKeysTable.userId eq userId) and
                    (PaymentIdempotencyKeysTable.endpoint eq endpoint)
            }.any()
            if (!exists) {
                PaymentIdempotencyKeysTable.insert {
                    it[idempotencyKey] = key
                    it[PaymentIdempotencyKeysTable.userId] = userId
                    it[PaymentIdempotencyKeysTable.endpoint] = endpoint
                    it[PaymentIdempotencyKeysTable.requestHash] = requestHash
                    it[responseStatus] = res.status.value
                    it[responseBody] = res.bodyJson
                    it[createdAtMs] = now
                    it[expiresAtMs] = now + config.idempotencyTtlMillis
                }
            }
        }
        return res
    }

    private fun errorJson(status: HttpStatusCode, message: String, code: String): PaymentHttpResult.JsonResponse =
        PaymentHttpResult.JsonResponse(status, json.encodeToString(PaymentErrorResponse(message, code)))
}

fun Route.paymentRoutes(
    paymentService: PaymentSecurityService,
    shopService: NearFlowBackendService,
    webhookSecret: String,
    hmacVerifier: HmacRequestVerifier,
    ipLimiter: GlobalIpRateLimiter,
    trustedProxies: Set<String> = emptySet()
) {
    val webhookJson = Json { ignoreUnknownKeys = true }
    route("/api/v1/payments") {
        authenticate("auth-jwt") {
            secured(
                "write:billing",
                verifier = hmacVerifier,
                ipLimiter = ipLimiter,
                requireSignedRequest = true,
                requireStepUp = true,
                trustedProxies = trustedProxies
            ) {
                post("/razorpay/order") {
                    val principal = call.principal<JWTPrincipal>()!!
                    val shopId = principal.payload.getClaim("shop_id").asString().orEmpty()
                    val userId = principal.payload.subject.orEmpty()
                    val idemKey = call.request.headers["Idempotency-Key"]
                    val rawBody = call.receiveText()
                    val result = paymentService.createSubscriptionOrder(shopId, userId, idemKey, rawBody) as PaymentHttpResult.JsonResponse
                    result.retryAfterSec?.let { call.response.header(HttpHeaders.RetryAfter, it.toString()) }
                    call.respondText(result.bodyJson, ContentType.Application.Json, result.status)
                }

                post("/razorpay/verify") {
                    val principal = call.principal<JWTPrincipal>()!!
                    val shopId = principal.payload.getClaim("shop_id").asString().orEmpty()
                    val userId = principal.payload.subject.orEmpty()
                    val idemKey = call.request.headers["Idempotency-Key"]
                    val rawBody = call.receiveText()
                    val result = paymentService.verifyAndActivateSubscription(shopId, userId, idemKey, rawBody) as PaymentHttpResult.JsonResponse
                    result.retryAfterSec?.let { call.response.header(HttpHeaders.RetryAfter, it.toString()) }
                    call.respondText(result.bodyJson, ContentType.Application.Json, result.status)
                }
            }
        }

        post("/razorpay/webhook") {
            if (!ipLimiter.allow(extractClientIp(call, trustedProxies))) {
                call.response.header(HttpHeaders.RetryAfter, "60")
                call.respondText(
                    """{"error":"Too many requests","code":"IP_RATE_LIMITED"}""",
                    ContentType.Application.Json,
                    HttpStatusCode.TooManyRequests
                )
                return@post
            }
            val sig = call.request.headers["X-Razorpay-Signature"].orEmpty()
            val rawBody = call.receiveText()
            if (!RazorpaySignatureVerifier.verifyWebhookSignature(rawBody, sig, webhookSecret)) {
                call.respondText(
                    """{"error":"Invalid webhook signature","code":"INVALID_WEBHOOK_SIGNATURE"}""",
                    ContentType.Application.Json,
                    HttpStatusCode.Unauthorized
                )
                return@post
            }
            val root = runCatching { webhookJson.parseToJsonElement(rawBody).jsonObject }.getOrNull()
            val eventType = root?.get("event")?.jsonPrimitive?.content.orEmpty()
            val paymentEntity = root?.get("payload")?.jsonObject?.get("payment")?.jsonObject?.get("entity")?.jsonObject
            val orderId = paymentEntity?.get("order_id")?.jsonPrimitive?.content.orEmpty()
            val paymentId = paymentEntity?.get("id")?.jsonPrimitive?.content.orEmpty()

            val headerEventId = call.request.headers["X-Razorpay-Event-Id"]?.trim().orEmpty()
            val dedupEventId = when {
                headerEventId.isNotBlank() -> headerEventId.take(128)
                eventType.isNotBlank() && (orderId.isNotBlank() || paymentId.isNotBlank()) ->
                    CryptoHash.sha256Hex("$eventType|$orderId|$paymentId")
                else -> ""
            }

            if (dedupEventId.isNotBlank()) {
                val alreadyProcessed = withContext(Dispatchers.IO) {
                    transaction {
                        val exists = ProcessedWebhookEventsTable.selectAll().where {
                            ProcessedWebhookEventsTable.eventId eq dedupEventId
                        }.any()
                        if (exists) {
                            true
                        } else {
                            ProcessedWebhookEventsTable.insert {
                                it[eventId] = dedupEventId
                                it[ProcessedWebhookEventsTable.eventType] = eventType.ifBlank { "unknown" }
                                it[processedAtMs] = System.currentTimeMillis()
                            }
                            false
                        }
                    }
                }
                if (alreadyProcessed) {
                    call.respondText("""{"status":"duplicate_ignored"}""", ContentType.Application.Json, HttpStatusCode.OK)
                    return@post
                }
            }

            if (eventType.isNotBlank() && orderId.isNotBlank() && paymentId.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    shopService.reconcileWebhookPaymentEvent(orderId, paymentId, eventType)
                }
            }
            call.respondText("""{"status":"accepted"}""", ContentType.Application.Json, HttpStatusCode.OK)
        }
    }
}
