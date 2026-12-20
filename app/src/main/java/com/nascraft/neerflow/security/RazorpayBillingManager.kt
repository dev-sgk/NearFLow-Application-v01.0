package com.nascraft.neerflow.security

import android.app.Activity
import com.nascraft.neerflow.BuildConfig
import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.remote.PaymentOrderDto
import com.nascraft.neerflow.data.remote.VerifyPaymentDto
import com.nascraft.neerflow.data.remote.VerifyPaymentPayload
import com.razorpay.Checkout
import com.razorpay.PaymentData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

sealed class SubscriptionPaymentOutcome {
    data class Verified(val response: VerifyPaymentDto) : SubscriptionPaymentOutcome()
    data object LocalOfflineFallback : SubscriptionPaymentOutcome()
    data class Failed(val reason: String) : SubscriptionPaymentOutcome()
}

/**
 * Coordinates Owner SaaS subscription billing via Razorpay Checkout with card/UPI tokenization,
 * Idempotency-Key generation, and strict server-side amount/merchant/HMAC verification.
 * Customer orders in v1 never invoke Razorpay (COD & Month-End Credit only per PRD 1.5).
 */
class RazorpayBillingManager(
    private val apiClient: NearFlowApiClient,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main)
) {
    @Volatile
    private var pendingOrder: PaymentOrderDto? = null
    @Volatile
    private var pendingShopCode: String? = null
    @Volatile
    private var pendingOwnerPhone: String? = null
    @Volatile
    private var pendingCallback: ((SubscriptionPaymentOutcome) -> Unit)? = null

    fun clearPendingSession() {
        pendingOrder = null
        pendingShopCode = null
        pendingOwnerPhone = null
        pendingCallback = null
    }

    /**
     * Initiates server-side Razorpay order creation with a unique Idempotency-Key and launches
     * tokenized Razorpay Checkout when a live Razorpay key is active.
     */
    fun startOwnerSubscriptionPayment(
        activity: Activity,
        planId: String,
        isAnnual: Boolean,
        expectedPaise: Long,
        ownerEmail: String,
        ownerPhone: String,
        shopCode: String,
        onOutcome: (SubscriptionPaymentOutcome) -> Unit
    ) {
        val createIdemKey = UUID.randomUUID().toString()
        scope.launch {
            val orderResult = apiClient.createSubscriptionOrder(
                planId = planId,
                isAnnual = isAnnual,
                clientExpectedPaise = expectedPaise,
                idempotencyKey = createIdemKey
            )
            val order = orderResult.getOrNull()
            if (order == null) {
                val reason = orderResult.exceptionOrNull()?.message ?: "Server unreachable for payment initiation"
                onOutcome(SubscriptionPaymentOutcome.Failed(reason))
                return@launch
            }
            if (order.merchantId != BuildConfig.RAZORPAY_MERCHANT_ID || order.amountPaise <= 0L) {
                onOutcome(SubscriptionPaymentOutcome.Failed("Merchant validation failed"))
                return@launch
            }
            if (order.razorpayKeyId.startsWith("rzp_test_nearflow_demo") && !BuildConfig.DEBUG) {
                onOutcome(SubscriptionPaymentOutcome.Failed("Live payment key not configured"))
                return@launch
            }

            pendingOrder = order
            pendingShopCode = shopCode.trim().uppercase()
            pendingOwnerPhone = ownerPhone.trim()
            pendingCallback = onOutcome

            runCatching {
                Checkout.preload(activity.applicationContext)
                val checkout = Checkout().apply { setKeyID(order.razorpayKeyId) }
                val options = buildTokenizedCheckoutOptions(
                    order = order,
                    ownerEmail = ownerEmail,
                    ownerPhone = ownerPhone,
                    shopCode = shopCode
                )
                checkout.open(activity, options)
            }.onFailure { err ->
                clearPendingSession()
                onOutcome(SubscriptionPaymentOutcome.Failed(err.message ?: "Unable to open Razorpay"))
            }
        }
    }

    fun buildTokenizedCheckoutParams(
        order: PaymentOrderDto,
        ownerEmail: String,
        ownerPhone: String,
        shopCode: String
    ): Map<String, Any> {
        val prefill = mutableMapOf<String, Any>().apply {
            if (ownerEmail.isNotBlank()) put("email", ownerEmail)
            if (ownerPhone.isNotBlank()) put("contact", ownerPhone)
        }
        return mapOf(
            "name" to "NearFlow SaaS",
            "description" to "Subscription: ${order.planId.uppercase()} (${if (order.isAnnual) "Annual" else "Monthly"})",
            "order_id" to order.razorpayOrderId,
            "currency" to order.currency,
            "amount" to order.amountPaise,
            "save" to if (order.tokenize) 1 else 0,
            "customer_id" to "cust_${shopCode.lowercase()}",
            "prefill" to prefill,
            "retry" to mapOf("enabled" to true, "max_count" to 2),
            "theme" to mapOf("color" to "#1F06AC")
        )
    }

    fun buildTokenizedCheckoutOptions(
        order: PaymentOrderDto,
        ownerEmail: String,
        ownerPhone: String,
        shopCode: String
    ): JSONObject {
        val params = buildTokenizedCheckoutParams(order, ownerEmail, ownerPhone, shopCode)
        return JSONObject().apply {
            params.forEach { (k, v) ->
                when (v) {
                    is Map<*, *> -> put(k, JSONObject(v))
                    else -> put(k, v)
                }
            }
        }
    }

    fun handleRazorpaySuccess(paymentId: String?, data: PaymentData?) {
        val order = pendingOrder
        val callback = pendingCallback
        clearPendingSession()
        if (order == null || callback == null || data == null) return

        val resolvedPaymentId = (data.paymentId ?: paymentId.orEmpty()).trim()
        val resolvedOrderId = (data.orderId ?: order.razorpayOrderId).trim()
        val signature = data.signature.orEmpty().trim()
        if (resolvedPaymentId.isBlank() || signature.isBlank() || resolvedOrderId != order.razorpayOrderId) {
            callback(SubscriptionPaymentOutcome.Failed("Payment callback validation failed"))
            return
        }

        val verifyIdemKey = UUID.randomUUID().toString()
        scope.launch {
            val verifyRes = apiClient.verifySubscriptionPayment(
                payload = VerifyPaymentPayload(
                    razorpayOrderId = resolvedOrderId,
                    razorpayPaymentId = resolvedPaymentId,
                    razorpaySignature = signature,
                    merchantId = order.merchantId,
                    amountPaise = order.amountPaise,
                    currency = order.currency
                ),
                idempotencyKey = verifyIdemKey
            )
            verifyRes.onSuccess { dto ->
                callback(SubscriptionPaymentOutcome.Verified(dto))
            }.onFailure { err ->
                callback(SubscriptionPaymentOutcome.Failed(err.message ?: "Server verification failed"))
            }
        }
    }

    fun handleRazorpayError(code: Int, response: String?) {
        val callback = pendingCallback
        clearPendingSession()
        callback?.invoke(
            SubscriptionPaymentOutcome.Failed("Payment cancelled or failed ($code): ${response.orEmpty()}")
        )
    }
}
