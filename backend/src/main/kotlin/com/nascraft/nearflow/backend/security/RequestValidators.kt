package com.nascraft.nearflow.backend.security

import com.nascraft.nearflow.backend.model.*

class ValidationException(val fieldErrors: Map<String, String>) :
    IllegalArgumentException("Validation failed: ${fieldErrors.entries.joinToString { "${it.key}=${it.value}" }}")

/**
 * Centralized Kotlin server-side validators for API request contracts.
 */
object RequestValidators {
    private val emailRegex = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val phoneRegex = Regex("^(?:\\+91|91)?[\\s-]?[6-9]\\d{9}$")
    private val unsafeCharsRegex = Regex(".*(<script|</script|javascript:|onerror=|onload=|\\u0000).*", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val allowedOrderStatuses = setOf("PLACED", "CONFIRMED", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED")

    private fun checkSafeText(value: String, field: String, errors: MutableMap<String, String>, maxLen: Int = 200, allowBlank: Boolean = false) {
        val trimmed = value.trim()
        if (!allowBlank && trimmed.isBlank()) {
            errors[field] = "Must not be blank"
        } else if (trimmed.length > maxLen) {
            errors[field] = "Exceeds max length ($maxLen)"
        } else if (unsafeCharsRegex.matches(trimmed)) {
            errors[field] = "Contains disallowed script/control pattern"
        }
    }

    private fun finish(errors: Map<String, String>) {
        if (errors.isNotEmpty()) throw ValidationException(errors)
    }

    fun validate(req: PlaceOrderRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.customerId, "customerId", errors, 64)
        if (req.items.isEmpty()) {
            errors["items"] = "Order must contain at least 1 item"
        } else if (req.items.size > 50) {
            errors["items"] = "Order cannot contain more than 50 line items"
        }
        req.items.forEachIndexed { idx, item ->
            checkSafeText(item.productId, "items[$idx].productId", errors, 64)
            if (item.quantity !in 1..500) errors["items[$idx].quantity"] = "Must be between 1 and 500"
            if (item.unitPriceInr !in 1..100_000) errors["items[$idx].unitPriceInr"] = "Must be between 1 and 100000"
        }
        if (req.paymentMode !in setOf("CASH_ON_DELIVERY", "MONTH_END_CREDIT")) {
            errors["paymentMode"] = "Unsupported customer payment mode"
        }
        checkSafeText(req.slotEn, "slotEn", errors, 64)
        checkSafeText(req.slotTa, "slotTa", errors, 64, allowBlank = true)
        req.deliveryAddress?.let { checkSafeText(it, "deliveryAddress", errors, 300, allowBlank = true) }
        finish(errors)
    }

    fun validate(req: UpdateOrderStatusRequest) {
        val errors = mutableMapOf<String, String>()
        if (req.status.trim().uppercase() !in allowedOrderStatuses) {
            errors["status"] = "Unsupported order status"
        }
        req.assignedTo?.let { checkSafeText(it, "assignedTo", errors, 120, allowBlank = true) }
        finish(errors)
    }

    fun validate(req: DeliverOrderRequest) {
        val errors = mutableMapOf<String, String>()
        if (req.emptyCansReturned !in 0..500) errors["emptyCansReturned"] = "Must be between 0 and 500"
        if (req.cashCollectedInr !in 0..500_000) errors["cashCollectedInr"] = "Out of allowed range"
        finish(errors)
    }

    fun validate(req: RateOrderRequest) {
        val errors = mutableMapOf<String, String>()
        if (req.rating !in 1..5) errors["rating"] = "Rating must be between 1 and 5"
        finish(errors)
    }

    fun validate(req: SaveRecurringRequest) {
        val errors = mutableMapOf<String, String>()
        req.planId?.let { checkSafeText(it, "planId", errors, 64) }
        checkSafeText(req.customerId, "customerId", errors, 64)
        checkSafeText(req.productId, "productId", errors, 64)
        if (req.quantity !in 1..100) errors["quantity"] = "Quantity must be between 1 and 100"
        checkSafeText(req.dayEn, "dayEn", errors, 64)
        checkSafeText(req.dayTa, "dayTa", errors, 64, allowBlank = true)
        checkSafeText(req.slotEn, "slotEn", errors, 64)
        checkSafeText(req.slotTa, "slotTa", errors, 64, allowBlank = true)
        finish(errors)
    }

    fun validatePauseDays(days: Int?) {
        val errors = mutableMapOf<String, String>()
        if (days != null && days !in 1..90) {
            errors["days"] = "Pause duration must be between 1 and 90 days"
        }
        finish(errors)
    }

    fun validate(req: AddCustomerRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.name, "name", errors, 120)
        if (!phoneRegex.matches(req.phone.replace(Regex("[\\s-]"), ""))) {
            errors["phone"] = "Valid Indian 10-digit mobile number required"
        }
        checkSafeText(req.areaEn, "areaEn", errors, 120)
        checkSafeText(req.address, "address", errors, 300, allowBlank = true)
        if (req.initialEmptyCans !in 0..500) errors["initialEmptyCans"] = "Must be between 0 and 500"
        finish(errors)
    }

    fun validate(req: UpdateCustomerRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.name, "name", errors, 120, allowBlank = true)
        if (req.phone.isNotBlank() && !phoneRegex.matches(req.phone.replace(Regex("[\\s-]"), ""))) {
            errors["phone"] = "Valid Indian 10-digit mobile number required"
        }
        checkSafeText(req.address, "address", errors, 300, allowBlank = true)
        finish(errors)
    }

    fun validate(req: RecordPaymentRequest) {
        val errors = mutableMapOf<String, String>()
        if (req.amountInr !in 1..500_000) errors["amountInr"] = "Amount must be between 1 and 500000"
        checkSafeText(req.channel, "channel", errors, 32)
        finish(errors)
    }

    fun validate(req: SaveProductRequest) {
        val errors = mutableMapOf<String, String>()
        req.productId?.let { checkSafeText(it, "productId", errors, 64) }
        checkSafeText(req.categoryId, "categoryId", errors, 64)
        checkSafeText(req.nameEn, "nameEn", errors, 120)
        checkSafeText(req.nameTa, "nameTa", errors, 120, allowBlank = true)
        checkSafeText(req.unitEn, "unitEn", errors, 64)
        checkSafeText(req.unitTa, "unitTa", errors, 64, allowBlank = true)
        if (req.priceInr !in 1..100_000) errors["priceInr"] = "Price must be between 1 and 100000"
        if (req.stockCount !in 0..1_000_000) errors["stockCount"] = "Must be between 0 and 1000000"
        if (req.reorderLevel !in 1..100_000) errors["reorderLevel"] = "Must be between 1 and 100000"
        finish(errors)
    }

    fun validate(req: AddBatchRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.productId, "productId", errors, 64)
        checkSafeText(req.batchCode, "batchCode", errors, 64)
        if (req.quantity !in 1..100_000) errors["quantity"] = "Quantity must be between 1 and 100000"
        checkSafeText(req.expiryDateLabel, "expiryDateLabel", errors, 64)
        if (req.daysToExpiry !in 0..3650) errors["daysToExpiry"] = "Days to expiry must be between 0 and 3650"
        finish(errors)
    }

    fun validate(req: AdjustConsumableRequest) {
        val errors = mutableMapOf<String, String>()
        if (req.delta !in -100_000..100_000 || req.delta == 0) {
            errors["delta"] = "Delta must be non-zero between -100000 and 100000"
        }
        finish(errors)
    }

    fun validate(req: AddExpenseRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.categoryEn, "categoryEn", errors, 120)
        checkSafeText(req.categoryTa, "categoryTa", errors, 120, allowBlank = true)
        if (req.amountInr !in 1..1_000_000) errors["amountInr"] = "Amount must be between 1 and 1000000"
        checkSafeText(req.note, "note", errors, 300, allowBlank = true)
        finish(errors)
    }

    fun validate(req: AddStaffRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.name, "name", errors, 120)
        val phoneVal = req.phone?.trim().orEmpty()
        if (phoneVal.isNotEmpty() && !phoneRegex.matches(phoneVal.replace(Regex("[\\s-]"), ""))) {
            errors["phone"] = "Valid Indian 10-digit mobile number required"
        }
        if (req.role.uppercase() !in setOf("STAFF", "DELIVERY")) {
            errors["role"] = "Role must be STAFF or DELIVERY"
        }
        finish(errors)
    }

    fun validate(req: UpdateShopRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.nameEn, "nameEn", errors, 160)
        checkSafeText(req.nameTa, "nameTa", errors, 160, allowBlank = true)
        checkSafeText(req.areaEn, "areaEn", errors, 160)
        checkSafeText(req.areaTa, "areaTa", errors, 160, allowBlank = true)
        checkSafeText(req.address, "address", errors, 300, allowBlank = true)
        if (req.phone.isNotBlank() && !phoneRegex.matches(req.phone.replace(Regex("[\\s-]"), ""))) {
            errors["phone"] = "Valid Indian 10-digit mobile number required"
        }
        finish(errors)
    }

    fun validate(req: SetupWizardRequest) {
        val errors = mutableMapOf<String, String>()
        checkSafeText(req.nameEn, "nameEn", errors, 160)
        checkSafeText(req.nameTa, "nameTa", errors, 160, allowBlank = true)
        checkSafeText(req.areasCsv, "areasCsv", errors, 500)
        checkSafeText(req.address, "address", errors, 300, allowBlank = true)
        if (req.phone.isNotBlank() && !phoneRegex.matches(req.phone.replace(Regex("[\\s-]"), ""))) {
            errors["phone"] = "Valid Indian 10-digit mobile number required"
        }
        finish(errors)
    }

    fun validate(req: OwnerSignupRequest) {
        val errors = mutableMapOf<String, String>()
        if (!emailRegex.matches(req.email.trim())) errors["email"] = "Valid email address required"
        finish(errors)
    }

    fun validate(req: UpgradeSubscriptionRequest) {
        val errors = mutableMapOf<String, String>()
        if (req.planId.lowercase() !in setOf("starter", "growth", "pro")) {
            errors["planId"] = "Unknown plan tier"
        }
        finish(errors)
    }
}
