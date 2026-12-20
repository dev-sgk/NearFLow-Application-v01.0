package com.nascraft.neerflow.data.model

enum class UserRole {
    CUSTOMER,
    OWNER
}

enum class AppLanguage(val tag: String, val displayLabel: String) {
    ENGLISH("en", "English"),
    TAMIL("ta", "தமிழ்");

    companion object {
        fun fromTag(tag: String): AppLanguage =
            entries.firstOrNull { tag.startsWith(it.tag, ignoreCase = true) } ?: ENGLISH
    }
}

/**
 * Bilingual shop-authored text with automatic fallback when one translation is empty (PRD 6.4).
 */
data class BilingualText(
    val en: String,
    val ta: String
) {
    fun resolve(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> en.ifBlank { ta }
        AppLanguage.TAMIL -> ta.ifBlank { en }
    }
}

enum class CategoryArtType {
    WATER_CANS,
    RICE,
    DAL,
    OTHERS
}

data class Shop(
    val id: String,
    val code: String,
    val name: BilingualText,
    val area: BilingualText,
    val address: String,
    val phone: String,
    val inviteLink: String,
    val subscriptionPlanName: String,
    val trialDaysRemaining: Int,
    val isReadOnly: Boolean = false
)

data class Category(
    val id: String,
    val name: BilingualText,
    val artType: CategoryArtType
)

data class Product(
    val id: String,
    val categoryId: String,
    val name: BilingualText,
    val unit: BilingualText,
    val priceInr: Int,
    val isAvailable: Boolean,
    val stockCount: Int,
    val reorderLevel: Int,
    val nearestExpiryDays: Int? = null
) {
    val isLowStock: Boolean get() = stockCount <= reorderLevel
    val isExpiringSoon: Boolean get() = nearestExpiryDays != null && nearestExpiryDays <= 14
}

data class InventoryBatch(
    val id: String,
    val productId: String,
    val batchCode: String,
    val quantity: Int,
    val expiryDateLabel: String,
    val daysToExpiry: Int
)

data class ConsumableItem(
    val id: String,
    val name: BilingualText,
    val quantity: Int,
    val unitLabel: BilingualText,
    val reorderLevel: Int
)

data class Customer(
    val id: String,
    val name: String,
    val phone: String,
    val area: BilingualText,
    val address: String,
    val outstandingBalanceInr: Int,
    val emptyCansHeld: Int,
    val emptyCansReturnedTotal: Int = 0,
    val depositPerCanInr: Int,
    val cansThisMonth: Int,
    val isPhoneVerified: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val isInactive: Boolean = false
)
