package com.nascraft.neerflow.data.model

enum class LedgerEntryType {
    BILL,
    PAYMENT,
    DEPOSIT_ADJUSTMENT
}

data class LedgerEntry(
    val id: String,
    val customerId: String,
    val dateLabel: String,
    val description: BilingualText,
    val amountInr: Int,
    val type: LedgerEntryType,
    val paymentChannel: String? = null
)

data class ExpenseEntry(
    val id: String,
    val category: BilingualText,
    val amountInr: Int,
    val dateLabel: String,
    val note: String
)

data class SubscriptionPlanTier(
    val id: String,
    val name: BilingualText,
    val monthlyPriceInr: Int,
    val annualPriceInr: Int,
    val customerLimitLabel: BilingualText,
    val staffLimitLabel: BilingualText,
    val highlights: List<BilingualText>,
    val isPopular: Boolean = false
)

data class OnboardingStep(
    val id: String,
    val title: BilingualText,
    val isDone: Boolean
)
