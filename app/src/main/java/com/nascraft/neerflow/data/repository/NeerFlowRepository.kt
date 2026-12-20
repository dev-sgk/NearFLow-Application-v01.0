package com.nascraft.neerflow.data.repository

import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.Category
import com.nascraft.neerflow.data.model.ConsumableItem
import com.nascraft.neerflow.data.model.Customer
import com.nascraft.neerflow.data.model.ExpenseEntry
import com.nascraft.neerflow.data.model.InventoryBatch
import com.nascraft.neerflow.data.model.LedgerEntry
import com.nascraft.neerflow.data.model.OnboardingStep
import com.nascraft.neerflow.data.model.Order
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.model.Product
import com.nascraft.neerflow.data.model.RecurringPlan
import com.nascraft.neerflow.data.model.Shop
import com.nascraft.neerflow.data.model.SubscriptionPlanTier
import com.nascraft.neerflow.data.model.UserRole
import kotlinx.coroutines.flow.StateFlow

data class OfflineDeliveryAction(
    val orderId: String,
    val emptyCansReturned: Int,
    val cashCollectedInr: Int
)

data class ShopSnapshot(
    val shop: Shop,
    val activeRole: UserRole,
    val activeCustomerId: String,
    val language: AppLanguage,
    val isDemoDataEnabled: Boolean,
    val categories: List<Category>,
    val products: List<Product>,
    val batches: List<InventoryBatch>,
    val consumables: List<ConsumableItem>,
    val customers: List<Customer>,
    val orders: List<Order>,
    val recurringPlans: List<RecurringPlan>,
    val ledgerEntries: List<LedgerEntry>,
    val expenses: List<ExpenseEntry>,
    val subscriptionPlans: List<SubscriptionPlanTier>,
    val onboardingSteps: List<OnboardingStep>,
    val staffMembers: List<String> = listOf("Murugan", "Senthil", "Ramesh"),
    val isDeliveryOfflineMode: Boolean = false,
    val pendingOfflineDeliveries: List<OfflineDeliveryAction> = emptyList(),
    val ownerEmail: String = "",
    val isOwnerSignedUp: Boolean = false,
    val deliveryAreas: List<String> = emptyList()
)

interface NeerFlowRepository {
    val snapshot: StateFlow<ShopSnapshot>

    fun setLanguage(language: AppLanguage)
    fun setRole(role: UserRole)
    fun setDemoDataEnabled(enabled: Boolean)
    fun placeOrder(
        customerId: String,
        items: List<OrderItem>,
        paymentMode: PaymentMode,
        slotEn: String,
        slotTa: String,
        deliveryAddress: String? = null
    ): Order

    fun cancelOrder(orderId: String)
    fun rateOrder(orderId: String, rating: Int)

    fun createRecurringPlan(customerId: String, product: Product, quantity: Int)
    fun saveRecurringPlan(
        planId: String?,
        customerId: String,
        product: Product,
        quantity: Int,
        dayEn: String,
        dayTa: String,
        slotEn: String,
        slotTa: String
    )
    fun skipNextRecurring(planId: String)
    fun pauseRecurringForDays(planId: String, days: Int?)
    fun cancelRecurringPlan(planId: String)

    fun updateCustomerProfile(
        customerId: String,
        name: String,
        phone: String,
        address: String,
        isPhoneVerified: Boolean? = null
    )
    fun setCustomerNotifications(customerId: String, enabled: Boolean)
    fun connectToShopByCode(shopCode: String)

    fun updateOrderStatus(orderId: String, status: OrderStatus, assignedTo: String? = null)
    fun markDelivered(
        orderId: String,
        emptyCansReturned: Int,
        cashCollectedInr: Int
    )

    fun toggleRecurringPause(planId: String)
    fun recordCustomerPayment(customerId: String, amountInr: Int, channel: String)
    fun setReadOnlyMode(readOnly: Boolean)

    // Phase 4: Delivery offline sync & Owner operations
    fun setDeliveryOfflineMode(offline: Boolean)
    fun completeDelivery(orderId: String, emptyCansReturned: Int, cashCollectedInr: Int)
    fun syncOfflineDeliveries()
    fun addCustomer(
        name: String,
        phone: String,
        areaEn: String,
        address: String,
        initialEmptyCans: Int = 0
    ): Customer
    fun saveProduct(
        productId: String?,
        categoryId: String,
        nameEn: String,
        nameTa: String,
        unitEn: String,
        unitTa: String,
        priceInr: Int,
        stockCount: Int,
        reorderLevel: Int,
        isAvailable: Boolean
    )
    fun addInventoryBatch(
        productId: String,
        batchCode: String,
        quantity: Int,
        expiryDateLabel: String,
        daysToExpiry: Int
    )
    fun adjustConsumable(consumableId: String, delta: Int)
    fun addExpense(categoryEn: String, categoryTa: String, amountInr: Int, note: String)
    fun addStaffMember(name: String)
    fun updateShopDetails(
        nameEn: String,
        nameTa: String,
        areaEn: String,
        areaTa: String,
        address: String,
        phone: String
    )

    // Phase 5: Owner Onboarding, Trial & Subscription Upgrade
    fun signUpOwner(email: String)
    fun setupShopWizard(
        nameEn: String,
        nameTa: String,
        areasCsv: String,
        address: String,
        phone: String
    )
    fun upgradeSubscription(planId: String, isAnnual: Boolean)
    fun toggleOnboardingStep(stepId: String)

    // Two-way server sync & refresh from backend (PostgreSQL/Supabase)
    suspend fun refreshFromServer(shopCode: String? = null): Boolean = false

    // Section 2: Secure Data Wipe on Logout
    suspend fun wipeLocalData() {}
}
