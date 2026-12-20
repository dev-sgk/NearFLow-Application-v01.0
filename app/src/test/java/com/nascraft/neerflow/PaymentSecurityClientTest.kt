package com.nascraft.neerflow

import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.remote.PaymentOrderDto
import com.nascraft.neerflow.security.RazorpayBillingManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentSecurityClientTest {

    @Test
    fun tokenizedCheckoutOptionsIncludeSaveFlagAndExcludeRawCardData() {
        val manager = RazorpayBillingManager(apiClient = NearFlowApiClient())
        val order = PaymentOrderDto(
            txId = "tx_12345",
            merchantId = BuildConfig.RAZORPAY_MERCHANT_ID,
            razorpayKeyId = "rzp_test_livekey",
            razorpayOrderId = "order_abc999",
            amountPaise = 117900L,
            subtotalInr = 999,
            gstInr = 180,
            currency = "INR",
            planId = "growth",
            isAnnual = false,
            tokenize = true
        )

        val options = manager.buildTokenizedCheckoutParams(
            order = order,
            ownerEmail = "owner@nearflow.app",
            ownerPhone = "+91 9840012345",
            shopCode = "MAHESH20"
        )

        assertEquals(1, options["save"])
        assertEquals("order_abc999", options["order_id"])
        assertEquals(117900L, options["amount"])
        assertEquals("INR", options["currency"])
        assertEquals("cust_mahesh20", options["customer_id"])
        assertEquals(BuildConfig.RAZORPAY_MERCHANT_ID, "nearflow_merchant_live")
        assertFalse(options.containsKey("card"))
        assertFalse(options.containsKey("cvv"))
        @Suppress("UNCHECKED_CAST")
        val retry = options["retry"] as Map<String, Any>
        assertTrue(retry["enabled"] as Boolean)
    }
}
