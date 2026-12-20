package com.nascraft.neerflow.data.remote

import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.BilingualText
import com.nascraft.neerflow.data.model.Category
import com.nascraft.neerflow.data.model.CategoryArtType
import com.nascraft.neerflow.data.model.ConsumableItem
import com.nascraft.neerflow.data.model.Customer
import com.nascraft.neerflow.data.model.ExpenseEntry
import com.nascraft.neerflow.data.model.InventoryBatch
import com.nascraft.neerflow.data.model.LedgerEntry
import com.nascraft.neerflow.data.model.LedgerEntryType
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
import com.nascraft.neerflow.data.repository.OfflineDeliveryAction
import com.nascraft.neerflow.data.repository.ShopSnapshot
import com.nascraft.neerflow.data.sample.SampleDataSeeder
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BilingualTextDto(val en: String, val ta: String)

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
data class CategoryDto(val id: String, val name: BilingualTextDto, val artType: String)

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
data class OnboardingStepDto(val id: String, val title: BilingualTextDto, val isDone: Boolean)

@Serializable
data class OfflineDeliveryActionDto(val orderId: String, val emptyCansReturned: Int, val cashCollectedInr: Int)

@Serializable
data class ShopSnapshotCacheDto(
    val shop: ShopDto,
    val activeRole: String = UserRole.CUSTOMER.name,
    val activeCustomerId: String,
    val languageTag: String = AppLanguage.ENGLISH.tag,
    val isDemoDataEnabled: Boolean = false,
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
    val isDeliveryOfflineMode: Boolean = false,
    val pendingOfflineDeliveries: List<OfflineDeliveryActionDto> = emptyList(),
    val ownerEmail: String = "",
    val isOwnerSignedUp: Boolean = false,
    val deliveryAreas: List<String> = emptyList()
)

// API mutation request DTOs matching Ktor backend
@Serializable
data class PlaceOrderPayload(
    val customerId: String,
    val items: List<OrderItemDto>,
    val paymentMode: String,
    val slotEn: String,
    val slotTa: String,
    val deliveryAddress: String? = null
)

@Serializable
data class DeliverOrderPayload(val emptyCansReturned: Int, val cashCollectedInr: Int)

@Serializable
data class UpdateOrderStatusPayload(val status: String, val assignedTo: String? = null)

@Serializable
data class RateOrderPayload(val rating: Int)

@Serializable
data class SaveRecurringPayload(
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
data class PauseRecurringPayload(val days: Int? = null)

@Serializable
data class AddCustomerPayload(
    val name: String,
    val phone: String,
    val areaEn: String,
    val address: String,
    val initialEmptyCans: Int = 0
)

@Serializable
data class UpdateCustomerPayload(
    val name: String,
    val phone: String,
    val address: String,
    val isPhoneVerified: Boolean? = null,
    val notificationsEnabled: Boolean? = null
)

@Serializable
data class RecordPaymentPayload(val amountInr: Int, val channel: String)

@Serializable
data class SaveProductPayload(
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
data class AddBatchPayload(
    val productId: String,
    val batchCode: String,
    val quantity: Int,
    val expiryDateLabel: String,
    val daysToExpiry: Int
)

@Serializable
data class AdjustConsumablePayload(val delta: Int)

@Serializable
data class AddExpensePayload(
    val categoryEn: String,
    val categoryTa: String,
    val amountInr: Int,
    val note: String
)

@Serializable
data class AddStaffPayload(val name: String)

@Serializable
data class UpdateShopPayload(
    val nameEn: String,
    val nameTa: String,
    val areaEn: String,
    val areaTa: String,
    val address: String,
    val phone: String
)

@Serializable
data class OwnerSignupPayload(val email: String)

@Serializable
data class SetupWizardPayload(
    val nameEn: String,
    val nameTa: String,
    val areasCsv: String,
    val address: String,
    val phone: String
)

@Serializable
data class UpgradeSubscriptionPayload(val planId: String, val isAnnual: Boolean)

@Serializable
data class SetReadOnlyPayload(val readOnly: Boolean)

object SnapshotCodec {
    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(snapshot: ShopSnapshot): String = json.encodeToString(snapshot.toCacheDto())

    fun decode(raw: String, subscriptionPlans: List<SubscriptionPlanTier> = SampleDataSeeder.createFreshSnapshot().subscriptionPlans): ShopSnapshot {
        val dto = json.decodeFromString<ShopSnapshotCacheDto>(raw)
        return dto.toDomain(subscriptionPlans)
    }

    private fun BilingualText.toDto() = BilingualTextDto(en, ta)
    private fun BilingualTextDto.toDomain() = BilingualText(en, ta)

    fun ShopSnapshot.toCacheDto(): ShopSnapshotCacheDto = ShopSnapshotCacheDto(
        shop = ShopDto(
            id = shop.id,
            code = shop.code,
            name = shop.name.toDto(),
            area = shop.area.toDto(),
            address = shop.address,
            phone = shop.phone,
            inviteLink = shop.inviteLink,
            subscriptionPlanName = shop.subscriptionPlanName,
            trialDaysRemaining = shop.trialDaysRemaining,
            isReadOnly = shop.isReadOnly
        ),
        activeRole = activeRole.name,
        activeCustomerId = activeCustomerId,
        languageTag = language.tag,
        isDemoDataEnabled = isDemoDataEnabled,
        categories = categories.map { CategoryDto(it.id, it.name.toDto(), it.artType.name) },
        products = products.map {
            ProductDto(
                it.id, it.categoryId, it.name.toDto(), it.unit.toDto(),
                it.priceInr, it.isAvailable, it.stockCount, it.reorderLevel, it.nearestExpiryDays
            )
        },
        batches = batches.map {
            InventoryBatchDto(it.id, it.productId, it.batchCode, it.quantity, it.expiryDateLabel, it.daysToExpiry)
        },
        consumables = consumables.map {
            ConsumableItemDto(it.id, it.name.toDto(), it.quantity, it.unitLabel.toDto(), it.reorderLevel)
        },
        customers = customers.map {
            CustomerDto(
                it.id, it.name, it.phone, it.area.toDto(), it.address,
                it.outstandingBalanceInr, it.emptyCansHeld, it.emptyCansReturnedTotal,
                it.depositPerCanInr, it.cansThisMonth, it.isPhoneVerified,
                it.notificationsEnabled, it.isInactive
            )
        },
        orders = orders.map { ord ->
            OrderDto(
                ord.id, ord.orderNumber, ord.customerId, ord.customerName, ord.customerPhone,
                ord.area.toDto(), ord.address,
                ord.items.map { OrderItemDto(it.productId, it.productName.toDto(), it.unitPriceInr, it.quantity) },
                ord.totalInr, ord.status.name, ord.paymentMode.name, ord.slotLabel.toDto(),
                ord.createdAtLabel, ord.assignedToName, ord.emptyCansReturned, ord.cashCollectedInr, ord.rating
            )
        },
        recurringPlans = recurringPlans.map {
            RecurringPlanDto(
                it.id, it.customerId, it.productId, it.productName.toDto(), it.quantity,
                it.dayLabel.toDto(), it.slotLabel.toDto(), it.scheduleLabel.toDto(),
                it.nextDeliveryLabel.toDto(), it.isPaused, it.pausedUntilLabel, it.skippedNext
            )
        },
        ledgerEntries = ledgerEntries.map {
            LedgerEntryDto(it.id, it.customerId, it.dateLabel, it.description.toDto(), it.amountInr, it.type.name, it.paymentChannel)
        },
        expenses = expenses.map {
            ExpenseEntryDto(it.id, it.category.toDto(), it.amountInr, it.dateLabel, it.note)
        },
        onboardingSteps = onboardingSteps.map { OnboardingStepDto(it.id, it.title.toDto(), it.isDone) },
        staffMembers = staffMembers,
        isDeliveryOfflineMode = isDeliveryOfflineMode,
        pendingOfflineDeliveries = pendingOfflineDeliveries.map {
            OfflineDeliveryActionDto(it.orderId, it.emptyCansReturned, it.cashCollectedInr)
        },
        ownerEmail = ownerEmail,
        isOwnerSignedUp = isOwnerSignedUp,
        deliveryAreas = deliveryAreas
    )

    fun ShopSnapshotCacheDto.toDomain(subscriptionPlans: List<SubscriptionPlanTier>): ShopSnapshot {
        val shopDomain = Shop(
            id = shop.id,
            code = shop.code,
            name = shop.name.toDomain(),
            area = shop.area.toDomain(),
            address = shop.address,
            phone = shop.phone,
            inviteLink = shop.inviteLink,
            subscriptionPlanName = shop.subscriptionPlanName,
            trialDaysRemaining = shop.trialDaysRemaining,
            isReadOnly = shop.isReadOnly
        )
        val resolvedCustId = activeCustomerId.ifBlank { "cust_me" }
        val mappedCustomers = customers.map {
            Customer(
                it.id, it.name, it.phone, it.area.toDomain(), it.address,
                it.outstandingBalanceInr, it.emptyCansHeld, it.emptyCansReturnedTotal,
                it.depositPerCanInr, it.cansThisMonth, it.isPhoneVerified,
                it.notificationsEnabled, it.isInactive
            )
        }.let { list ->
            if (list.any { it.id == resolvedCustId }) list
            else list + Customer(
                id = resolvedCustId,
                name = "",
                phone = "",
                area = shopDomain.area,
                address = "",
                outstandingBalanceInr = 0,
                emptyCansHeld = 0,
                emptyCansReturnedTotal = 0,
                depositPerCanInr = 150,
                cansThisMonth = 0,
                isPhoneVerified = false,
                notificationsEnabled = true,
                isInactive = false
            )
        }
        return ShopSnapshot(
            shop = shopDomain,
            activeRole = when (activeRole) {
                UserRole.OWNER.name -> UserRole.OWNER
                else -> UserRole.CUSTOMER
            },
            activeCustomerId = resolvedCustId,
            language = AppLanguage.fromTag(languageTag),
            isDemoDataEnabled = isDemoDataEnabled,
            categories = categories.map {
                Category(
                    it.id,
                    it.name.toDomain(),
                    runCatching { CategoryArtType.valueOf(it.artType) }.getOrDefault(CategoryArtType.OTHERS)
                )
            },
            products = products.map {
                Product(
                    it.id, it.categoryId, it.name.toDomain(), it.unit.toDomain(),
                    it.priceInr, it.isAvailable, it.stockCount, it.reorderLevel, it.nearestExpiryDays
                )
            },
            batches = batches.map {
                InventoryBatch(it.id, it.productId, it.batchCode, it.quantity, it.expiryDateLabel, it.daysToExpiry)
            },
            consumables = consumables.map {
                ConsumableItem(it.id, it.name.toDomain(), it.quantity, it.unitLabel.toDomain(), it.reorderLevel)
            },
            customers = mappedCustomers,
            orders = orders.map { ord ->
                Order(
                    ord.id, ord.orderNumber, ord.customerId, ord.customerName, ord.customerPhone,
                    ord.area.toDomain(), ord.address,
                    ord.items.map { OrderItem(it.productId, it.productName.toDomain(), it.unitPriceInr, it.quantity) },
                    ord.totalInr,
                    runCatching { OrderStatus.valueOf(ord.status) }.getOrDefault(OrderStatus.PLACED),
                    runCatching { PaymentMode.valueOf(ord.paymentMode) }.getOrDefault(PaymentMode.CASH_ON_DELIVERY),
                    ord.slotLabel.toDomain(), ord.createdAtLabel, ord.assignedToName,
                    ord.emptyCansReturned, ord.cashCollectedInr, ord.rating
                )
            },
            recurringPlans = recurringPlans.map {
                RecurringPlan(
                    it.id, it.customerId, it.productId, it.productName.toDomain(), it.quantity,
                    it.dayLabel.toDomain(), it.slotLabel.toDomain(), it.scheduleLabel.toDomain(),
                    it.nextDeliveryLabel.toDomain(), it.isPaused, it.pausedUntilLabel, it.skippedNext
                )
            },
            ledgerEntries = ledgerEntries.map {
                LedgerEntry(
                    it.id, it.customerId, it.dateLabel, it.description.toDomain(), it.amountInr,
                    runCatching { LedgerEntryType.valueOf(it.type) }.getOrDefault(LedgerEntryType.BILL),
                    it.paymentChannel
                )
            },
            expenses = expenses.map {
                ExpenseEntry(it.id, it.category.toDomain(), it.amountInr, it.dateLabel, it.note)
            },
            subscriptionPlans = subscriptionPlans,
            onboardingSteps = onboardingSteps.map { OnboardingStep(it.id, it.title.toDomain(), it.isDone) },
            staffMembers = staffMembers,
            isDeliveryOfflineMode = isDeliveryOfflineMode,
            pendingOfflineDeliveries = pendingOfflineDeliveries.map {
                OfflineDeliveryAction(it.orderId, it.emptyCansReturned, it.cashCollectedInr)
            },
            ownerEmail = ownerEmail,
            isOwnerSignedUp = isOwnerSignedUp,
            deliveryAreas = deliveryAreas
        )
    }
}
