package com.nascraft.neerflow.data.model

enum class OrderStatus {
    PLACED,
    CONFIRMED,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED
}

/**
 * Customer checkout supports COD and Month-End Credit in v1 UI.
 */
enum class PaymentMode {
    CASH_ON_DELIVERY,
    MONTH_END_CREDIT
}

data class OrderItem(
    val productId: String,
    val productName: BilingualText,
    val unitPriceInr: Int,
    val quantity: Int
) {
    val lineTotalInr: Int get() = unitPriceInr * quantity
}

data class Order(
    val id: String,
    val orderNumber: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val area: BilingualText,
    val address: String,
    val items: List<OrderItem>,
    val totalInr: Int,
    val status: OrderStatus,
    val paymentMode: PaymentMode,
    val slotLabel: BilingualText,
    val createdAtLabel: String,
    val assignedToName: String? = null,
    val emptyCansReturned: Int = 0,
    val cashCollectedInr: Int = 0,
    val rating: Int? = null
)

data class RecurringPlan(
    val id: String,
    val customerId: String,
    val productId: String,
    val productName: BilingualText,
    val quantity: Int,
    val dayLabel: BilingualText = BilingualText("Every Monday", "திங்கள் தோறும்"),
    val slotLabel: BilingualText = BilingualText("Morning 7–9 AM", "காலை 7–9 மணி"),
    val scheduleLabel: BilingualText,
    val nextDeliveryLabel: BilingualText,
    val isPaused: Boolean = false,
    val pausedUntilLabel: String? = null,
    val skippedNext: Boolean = false
)
