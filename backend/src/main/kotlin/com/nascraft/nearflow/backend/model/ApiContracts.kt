package com.nascraft.nearflow.backend.model

import kotlinx.serialization.Serializable

@Serializable
data class BilingualTextDto(
    val en: String,
    val ta: String
)

@Serializable
data class ShopDto(
    val id: String,
    val code: String,
    val name: BilingualTextDto,
    val area: BilingualTextDto,
    val address: String,
    val phone: String,
    val inviteLink: String,
    val subscriptionPlanName: String,
    val trialDaysRemaining: Int,
    val isReadOnly: Boolean = false
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: BilingualTextDto,
    val artType: String
)

@Serializable
data class ProductDto(
    val id: String,
    val categoryId: String,
    val name: BilingualTextDto,
    val unit: BilingualTextDto,
    val priceInr: Int,
    val isAvailable: Boolean,
    val stockCount: Int,
    val reorderLevel: Int,
    val nearestExpiryDays: Int? = null
)

@Serializable
data class InventoryBatchDto(
    val id: String,
    val productId: String,
    val batchCode: String,
    val quantity: Int,
    val expiryDateLabel: String,
    val daysToExpiry: Int
)

@Serializable
data class ConsumableItemDto(
    val id: String,
    val name: BilingualTextDto,
    val quantity: Int,
    val unitLabel: BilingualTextDto,
    val reorderLevel: Int
)

@Serializable
data class CustomerDto(
    val id: String,
    val name: String,
    val phone: String,
    val area: BilingualTextDto,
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

@Serializable
data class OrderItemDto(
    val productId: String,
    val productName: BilingualTextDto,
    val unitPriceInr: Int,
    val quantity: Int
)

@Serializable
data class OrderDto(
    val id: String,
    val orderNumber: String,
    val customerId: String,
    val customerName: String,
    val customerPhone: String,
    val area: BilingualTextDto,
    val address: String,
    val items: List<OrderItemDto>,
    val totalInr: Int,
    val status: String,
    val paymentMode: String,
    val slotLabel: BilingualTextDto,
    val createdAtLabel: String,
    val assignedToName: String? = null,
    val emptyCansReturned: Int = 0,
    val cashCollectedInr: Int = 0,
    val rating: Int? = null
)

@Serializable
data class RecurringPlanDto(
    val id: String,
    val customerId: String,
    val productId: String,
    val productName: BilingualTextDto,
    val quantity: Int,
    val dayLabel: BilingualTextDto,
    val slotLabel: BilingualTextDto,
    val scheduleLabel: BilingualTextDto,
    val nextDeliveryLabel: BilingualTextDto,
    val isPaused: Boolean = false,
    val pausedUntilLabel: String? = null,
    val skippedNext: Boolean = false
)

@Serializable
data class LedgerEntryDto(
    val id: String,
    val customerId: String,
    val dateLabel: String,
    val description: BilingualTextDto,
    val amountInr: Int,
    val type: String,
    val paymentChannel: String? = null
)

@Serializable
data class ExpenseEntryDto(
    val id: String,
    val category: BilingualTextDto,
    val amountInr: Int,
    val dateLabel: String,
    val note: String
)

@Serializable
data class OnboardingStepDto(
    val id: String,
    val title: BilingualTextDto,
    val isDone: Boolean
)

@Serializable
data class ShopSnapshotDto(
    val shop: ShopDto,
    val activeCustomerId: String,
    val isDemoDataEnabled: Boolean,
    val categories: List<CategoryDto>,
    val products: List<ProductDto>,
    val batches: List<InventoryBatchDto>,
    val consumables: List<ConsumableItemDto>,
    val customers: List<CustomerDto>,
    val orders: List<OrderDto>,
    val recurringPlans: List<RecurringPlanDto>,
    val ledgerEntries: List<LedgerEntryDto>,
    val expenses: List<ExpenseEntryDto>,
    val onboardingSteps: List<OnboardingStepDto>,
    val staffMembers: List<String>,
    val ownerEmail: String,
    val isOwnerSignedUp: Boolean,
    val deliveryAreas: List<String>
)

@Serializable
data class PlaceOrderRequest(
    val customerId: String,
    val items: List<OrderItemDto>,
    val paymentMode: String,
    val slotEn: String,
    val slotTa: String,
    val deliveryAddress: String? = null
)

@Serializable
data class UpdateOrderStatusRequest(
    val status: String,
    val assignedTo: String? = null
)

@Serializable
data class DeliverOrderRequest(
    val emptyCansReturned: Int,
    val cashCollectedInr: Int
)

@Serializable
data class RateOrderRequest(val rating: Int)

@Serializable
data class SaveRecurringRequest(
    val planId: String? = null,
    val customerId: String,
    val productId: String,
    val quantity: Int,
    val dayEn: String,
    val dayTa: String,
    val slotEn: String,
    val slotTa: String
)

@Serializable
data class PauseRecurringRequest(val days: Int? = null)

@Serializable
data class AddCustomerRequest(
    val name: String,
    val phone: String,
    val areaEn: String,
    val address: String,
    val initialEmptyCans: Int = 0
)

@Serializable
data class UpdateCustomerRequest(
    val name: String,
    val phone: String,
    val address: String,
    val isPhoneVerified: Boolean? = null,
    val notificationsEnabled: Boolean? = null
)

@Serializable
data class RecordPaymentRequest(
    val amountInr: Int,
    val channel: String
)

@Serializable
data class SaveProductRequest(
    val productId: String? = null,
    val categoryId: String,
    val nameEn: String,
    val nameTa: String,
    val unitEn: String,
    val unitTa: String,
    val priceInr: Int,
    val stockCount: Int,
    val reorderLevel: Int,
    val isAvailable: Boolean = true
)

@Serializable
data class AddBatchRequest(
    val productId: String,
    val batchCode: String,
    val quantity: Int,
    val expiryDateLabel: String,
    val daysToExpiry: Int
)

@Serializable
data class AdjustConsumableRequest(val delta: Int)

@Serializable
data class AddExpenseRequest(
    val categoryEn: String,
    val categoryTa: String,
    val amountInr: Int,
    val note: String
)

@Serializable
data class AddStaffRequest(
    val name: String,
    val phone: String? = null,
    val role: String = "STAFF"
)

@Serializable
data class UpdateShopRequest(
    val nameEn: String,
    val nameTa: String,
    val areaEn: String,
    val areaTa: String,
    val address: String,
    val phone: String
)

@Serializable
data class OwnerSignupRequest(val email: String)

@Serializable
data class SetupWizardRequest(
    val nameEn: String,
    val nameTa: String,
    val areasCsv: String,
    val address: String,
    val phone: String
)

@Serializable
data class UpgradeSubscriptionRequest(
    val planId: String,
    val isAnnual: Boolean
)

@Serializable
data class SetReadOnlyRequest(val readOnly: Boolean)

@Serializable
data class HealthResponse(
    val status: String,
    val database: String
)
