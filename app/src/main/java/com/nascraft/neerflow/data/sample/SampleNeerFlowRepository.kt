package com.nascraft.neerflow.data.sample

import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.BilingualText
import com.nascraft.neerflow.data.model.Customer
import com.nascraft.neerflow.data.model.ExpenseEntry
import com.nascraft.neerflow.data.model.InventoryBatch
import com.nascraft.neerflow.data.model.LedgerEntry
import com.nascraft.neerflow.data.model.LedgerEntryType
import com.nascraft.neerflow.data.model.Order
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.model.Product
import com.nascraft.neerflow.data.model.RecurringPlan
import com.nascraft.neerflow.data.model.UserRole
import com.nascraft.neerflow.data.repository.NeerFlowRepository
import com.nascraft.neerflow.data.repository.OfflineDeliveryAction
import com.nascraft.neerflow.data.repository.ShopSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

class SampleNeerFlowRepository(
    initialLanguage: AppLanguage = AppLanguage.ENGLISH,
    startWithDemoData: Boolean = false
) : NeerFlowRepository {

    private val _snapshot = MutableStateFlow(
        if (startWithDemoData) {
            SampleDataSeeder.createDemoSnapshot(initialLanguage)
        } else {
            SampleDataSeeder.createFreshSnapshot(initialLanguage)
        }
    )
    override val snapshot: StateFlow<ShopSnapshot> = _snapshot.asStateFlow()

    private val orderCounter = AtomicInteger(1001)

    fun restoreSnapshot(restored: ShopSnapshot) {
        _snapshot.value = restored
    }

    override fun setLanguage(language: AppLanguage) {
        _snapshot.update { it.copy(language = language) }
    }

    override fun setRole(role: UserRole) {
        _snapshot.update { it.copy(activeRole = role) }
    }

    override fun setDemoDataEnabled(enabled: Boolean) {
        _snapshot.update { current ->
            if (enabled) {
                SampleDataSeeder.createDemoSnapshot(current.language, current.activeRole)
            } else {
                SampleDataSeeder.createFreshSnapshot(current.language, current.activeRole)
            }
        }
    }

    override fun placeOrder(
        customerId: String,
        items: List<OrderItem>,
        paymentMode: PaymentMode,
        slotEn: String,
        slotTa: String,
        deliveryAddress: String?
    ): Order {
        val current = _snapshot.value
        val customer = current.customers.first { it.id == customerId }
        val total = items.sumOf { it.lineTotalInr }
        val number = orderCounter.getAndIncrement()
        val cansOrdered = items.filter { it.productId.contains("can") }.sumOf { it.quantity }
        val resolvedAddress = deliveryAddress?.takeIf { it.isNotBlank() } ?: customer.address
        val newOrder = Order(
            id = "ord_$number",
            orderNumber = "#NF-$number",
            customerId = customer.id,
            customerName = customer.name.ifBlank { "Customer" },
            customerPhone = customer.phone,
            area = customer.area,
            address = resolvedAddress,
            items = items,
            totalInr = total,
            status = OrderStatus.PLACED,
            paymentMode = paymentMode,
            slotLabel = BilingualText(slotEn, slotTa),
            createdAtLabel = "Just now"
        )
        _snapshot.update { state ->
            val updatedCustomers = state.customers.map { cust ->
                if (cust.id == customerId) {
                    cust.copy(
                        address = resolvedAddress,
                        cansThisMonth = cust.cansThisMonth + cansOrdered,
                        outstandingBalanceInr = if (paymentMode == PaymentMode.MONTH_END_CREDIT) {
                            cust.outstandingBalanceInr + total
                        } else {
                            cust.outstandingBalanceInr
                        }
                    )
                } else {
                    cust
                }
            }
            val newLedger = if (paymentMode == PaymentMode.MONTH_END_CREDIT) {
                listOf(
                    LedgerEntry(
                        id = "led_${System.nanoTime()}",
                        customerId = customerId,
                        dateLabel = "Today",
                        description = BilingualText(
                            "Order ${newOrder.orderNumber}",
                            "ஆர்டர் ${newOrder.orderNumber}"
                        ),
                        amountInr = total,
                        type = LedgerEntryType.BILL
                    )
                ) + state.ledgerEntries
            } else {
                state.ledgerEntries
            }
            state.copy(
                orders = listOf(newOrder) + state.orders,
                customers = updatedCustomers,
                ledgerEntries = newLedger
            )
        }
        return newOrder
    }

    override fun cancelOrder(orderId: String) {
        _snapshot.update { state ->
            val target = state.orders.firstOrNull { it.id == orderId } ?: return@update state
            if (target.status != OrderStatus.PLACED && target.status != OrderStatus.CONFIRMED) {
                return@update state
            }
            val cansCancelled = target.items.filter { it.productId.contains("can") }.sumOf { it.quantity }
            val updatedOrders = state.orders.map {
                if (it.id == orderId) it.copy(status = OrderStatus.CANCELLED) else it
            }
            val updatedCustomers = state.customers.map { cust ->
                if (cust.id == target.customerId) {
                    cust.copy(
                        cansThisMonth = (cust.cansThisMonth - cansCancelled).coerceAtLeast(0),
                        outstandingBalanceInr = if (target.paymentMode == PaymentMode.MONTH_END_CREDIT) {
                            (cust.outstandingBalanceInr - target.totalInr).coerceAtLeast(0)
                        } else {
                            cust.outstandingBalanceInr
                        }
                    )
                } else {
                    cust
                }
            }
            state.copy(orders = updatedOrders, customers = updatedCustomers)
        }
    }

    override fun rateOrder(orderId: String, rating: Int) {
        val clamped = rating.coerceIn(1, 5)
        _snapshot.update { state ->
            state.copy(
                orders = state.orders.map { order ->
                    if (order.id == orderId) order.copy(rating = clamped) else order
                }
            )
        }
    }

    override fun createRecurringPlan(customerId: String, product: Product, quantity: Int) {
        saveRecurringPlan(
            planId = null,
            customerId = customerId,
            product = product,
            quantity = quantity,
            dayEn = "Every Monday",
            dayTa = "திங்கள் தோறும்",
            slotEn = "Morning 7–9 AM",
            slotTa = "காலை 7–9 மணி"
        )
    }

    override fun saveRecurringPlan(
        planId: String?,
        customerId: String,
        product: Product,
        quantity: Int,
        dayEn: String,
        dayTa: String,
        slotEn: String,
        slotTa: String
    ) {
        _snapshot.update { state ->
            val schedule = BilingualText(
                "$quantity × ${product.name.en} • $dayEn",
                "$dayTa $quantity × ${product.name.ta}"
            )
            val nextLabel = BilingualText("$dayEn, $slotEn", "$dayTa, $slotTa")
            if (planId == null) {
                val plan = RecurringPlan(
                    id = "rec_${System.nanoTime()}",
                    customerId = customerId,
                    productId = product.id,
                    productName = product.name,
                    quantity = quantity,
                    dayLabel = BilingualText(dayEn, dayTa),
                    slotLabel = BilingualText(slotEn, slotTa),
                    scheduleLabel = schedule,
                    nextDeliveryLabel = nextLabel
                )
                state.copy(recurringPlans = listOf(plan) + state.recurringPlans)
            } else {
                state.copy(
                    recurringPlans = state.recurringPlans.map { plan ->
                        if (plan.id == planId) {
                            plan.copy(
                                productId = product.id,
                                productName = product.name,
                                quantity = quantity,
                                dayLabel = BilingualText(dayEn, dayTa),
                                slotLabel = BilingualText(slotEn, slotTa),
                                scheduleLabel = schedule,
                                nextDeliveryLabel = nextLabel
                            )
                        } else {
                            plan
                        }
                    }
                )
            }
        }
    }

    override fun skipNextRecurring(planId: String) {
        _snapshot.update { state ->
            state.copy(
                recurringPlans = state.recurringPlans.map { plan ->
                    if (plan.id == planId) plan.copy(skippedNext = !plan.skippedNext) else plan
                }
            )
        }
    }

    override fun pauseRecurringForDays(planId: String, days: Int?) {
        _snapshot.update { state ->
            state.copy(
                recurringPlans = state.recurringPlans.map { plan ->
                    if (plan.id == planId) {
                        if (days == null) {
                            plan.copy(isPaused = false, pausedUntilLabel = null)
                        } else {
                            plan.copy(isPaused = true, pausedUntilLabel = "$days days")
                        }
                    } else {
                        plan
                    }
                }
            )
        }
    }

    override fun cancelRecurringPlan(planId: String) {
        _snapshot.update { state ->
            state.copy(recurringPlans = state.recurringPlans.filterNot { it.id == planId })
        }
    }

    override fun updateCustomerProfile(
        customerId: String,
        name: String,
        phone: String,
        address: String,
        isPhoneVerified: Boolean?
    ) {
        _snapshot.update { state ->
            state.copy(
                customers = state.customers.map { cust ->
                    if (cust.id == customerId) {
                        cust.copy(
                            name = name.trim(),
                            phone = phone.trim(),
                            address = address.trim(),
                            isPhoneVerified = isPhoneVerified ?: cust.isPhoneVerified
                        )
                    } else {
                        cust
                    }
                }
            )
        }
    }

    override fun setCustomerNotifications(customerId: String, enabled: Boolean) {
        _snapshot.update { state ->
            state.copy(
                customers = state.customers.map { cust ->
                    if (cust.id == customerId) cust.copy(notificationsEnabled = enabled) else cust
                }
            )
        }
    }

    override fun connectToShopByCode(shopCode: String) {
        val clean = shopCode.trim().uppercase().ifBlank { return }
        _snapshot.update { state ->
            if (clean == "MAHESH20") {
                state.copy(
                    shop = state.shop.copy(
                        code = "MAHESH20",
                        name = BilingualText("Mahesh Water Supply", "மகேஷ் வாட்டர் சப்ளை"),
                        inviteLink = "https://nearflow.app/join/MAHESH20"
                    )
                )
            } else {
                state.copy(
                    shop = state.shop.copy(
                        code = clean,
                        name = BilingualText("Shop ($clean)", "கடை ($clean)"),
                        inviteLink = "https://nearflow.app/join/$clean"
                    )
                )
            }
        }
    }

    override fun updateOrderStatus(orderId: String, status: OrderStatus, assignedTo: String?) {
        _snapshot.update { state ->
            state.copy(
                orders = state.orders.map { order ->
                    if (order.id == orderId) {
                        order.copy(
                            status = status,
                            assignedToName = assignedTo ?: order.assignedToName
                        )
                    } else {
                        order
                    }
                }
            )
        }
    }

    override fun markDelivered(
        orderId: String,
        emptyCansReturned: Int,
        cashCollectedInr: Int
    ) {
        _snapshot.update { state ->
            val target = state.orders.firstOrNull { it.id == orderId } ?: return@update state
            if (target.status == OrderStatus.DELIVERED) return@update state

            val cansDelivered = target.items
                .filter { it.productId.contains("can") }
                .sumOf { it.quantity }

            val updatedOrders = state.orders.map { order ->
                if (order.id == orderId) {
                    order.copy(
                        status = OrderStatus.DELIVERED,
                        emptyCansReturned = emptyCansReturned,
                        cashCollectedInr = cashCollectedInr
                    )
                } else {
                    order
                }
            }

            val updatedProducts = state.products.map { product ->
                val orderedQty = target.items.firstOrNull { it.productId == product.id }?.quantity ?: 0
                if (orderedQty > 0) {
                    product.copy(stockCount = (product.stockCount - orderedQty).coerceAtLeast(0))
                } else {
                    product
                }
            }

            val balanceDelta = if (target.paymentMode == PaymentMode.MONTH_END_CREDIT) {
                -cashCollectedInr
            } else {
                (target.totalInr - cashCollectedInr).coerceAtLeast(0)
            }
            val updatedCustomers = state.customers.map { cust ->
                if (cust.id == target.customerId) {
                    cust.copy(
                        outstandingBalanceInr = (cust.outstandingBalanceInr + balanceDelta).coerceAtLeast(0),
                        emptyCansHeld = (cust.emptyCansHeld + cansDelivered - emptyCansReturned).coerceAtLeast(0),
                        emptyCansReturnedTotal = cust.emptyCansReturnedTotal + emptyCansReturned
                    )
                } else {
                    cust
                }
            }

            val newLedger = buildList {
                if (target.paymentMode != PaymentMode.MONTH_END_CREDIT) {
                    add(
                        LedgerEntry(
                            id = "led_${System.nanoTime()}",
                            customerId = target.customerId,
                            dateLabel = "Today",
                            description = BilingualText(
                                "Order ${target.orderNumber}",
                                "ஆர்டர் ${target.orderNumber}"
                            ),
                            amountInr = target.totalInr,
                            type = LedgerEntryType.BILL
                        )
                    )
                }
                if (cashCollectedInr > 0) {
                    add(
                        LedgerEntry(
                            id = "led_pay_${System.nanoTime()}",
                            customerId = target.customerId,
                            dateLabel = "Today",
                            description = BilingualText(
                                "Cash collected (${target.orderNumber})",
                                "பணம் வசூல் (${target.orderNumber})"
                            ),
                            amountInr = -cashCollectedInr,
                            type = LedgerEntryType.PAYMENT,
                            paymentChannel = "Cash"
                        )
                    )
                }
                addAll(state.ledgerEntries)
            }

            state.copy(
                orders = updatedOrders,
                products = updatedProducts,
                customers = updatedCustomers,
                ledgerEntries = newLedger,
                onboardingSteps = state.onboardingSteps.map { step ->
                    if (step.id == "step_ord") step.copy(isDone = true) else step
                }
            )
        }
    }

    override fun toggleRecurringPause(planId: String) {
        _snapshot.update { state ->
            state.copy(
                recurringPlans = state.recurringPlans.map { plan ->
                    if (plan.id == planId) {
                        plan.copy(isPaused = !plan.isPaused, pausedUntilLabel = null)
                    } else {
                        plan
                    }
                }
            )
        }
    }

    override fun recordCustomerPayment(customerId: String, amountInr: Int, channel: String) {
        if (amountInr <= 0) return
        _snapshot.update { state ->
            val updatedCustomers = state.customers.map { cust ->
                if (cust.id == customerId) {
                    cust.copy(outstandingBalanceInr = (cust.outstandingBalanceInr - amountInr).coerceAtLeast(0))
                } else {
                    cust
                }
            }
            val entry = LedgerEntry(
                id = "led_rec_${System.nanoTime()}",
                customerId = customerId,
                dateLabel = "Today",
                description = BilingualText(
                    "Payment received ($channel)",
                    "பணம் பெறப்பட்டது ($channel)"
                ),
                amountInr = -amountInr,
                type = LedgerEntryType.PAYMENT,
                paymentChannel = channel
            )
            state.copy(
                customers = updatedCustomers,
                ledgerEntries = listOf(entry) + state.ledgerEntries
            )
        }
    }

    override fun setReadOnlyMode(readOnly: Boolean) {
        _snapshot.update { state ->
            state.copy(shop = state.shop.copy(isReadOnly = readOnly))
        }
    }

    override fun setDeliveryOfflineMode(offline: Boolean) {
        _snapshot.update { it.copy(isDeliveryOfflineMode = offline) }
    }

    override fun completeDelivery(orderId: String, emptyCansReturned: Int, cashCollectedInr: Int) {
        if (_snapshot.value.isDeliveryOfflineMode) {
            _snapshot.update { state ->
                val filtered = state.pendingOfflineDeliveries.filterNot { it.orderId == orderId }
                state.copy(
                    pendingOfflineDeliveries = filtered + OfflineDeliveryAction(
                        orderId = orderId,
                        emptyCansReturned = emptyCansReturned,
                        cashCollectedInr = cashCollectedInr
                    )
                )
            }
        } else {
            markDelivered(orderId, emptyCansReturned, cashCollectedInr)
        }
    }

    override fun syncOfflineDeliveries() {
        val pending = _snapshot.value.pendingOfflineDeliveries
        pending.forEach { action ->
            markDelivered(action.orderId, action.emptyCansReturned, action.cashCollectedInr)
        }
        _snapshot.update {
            it.copy(
                isDeliveryOfflineMode = false,
                pendingOfflineDeliveries = emptyList()
            )
        }
    }

    override fun addCustomer(
        name: String,
        phone: String,
        areaEn: String,
        address: String,
        initialEmptyCans: Int
    ): Customer {
        val created = Customer(
            id = "cust_${System.nanoTime()}",
            name = name.trim(),
            phone = phone.trim(),
            area = BilingualText(areaEn.trim(), areaEn.trim()),
            address = address.trim(),
            outstandingBalanceInr = 0,
            emptyCansHeld = initialEmptyCans.coerceAtLeast(0),
            depositPerCanInr = 150,
            cansThisMonth = 0
        )
        _snapshot.update { state ->
            state.copy(
                customers = state.customers + created,
                onboardingSteps = state.onboardingSteps.map { step ->
                    if (step.id == "step_cust") step.copy(isDone = true) else step
                }
            )
        }
        return created
    }

    override fun saveProduct(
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
    ) {
        _snapshot.update { state ->
            val updatedProducts = if (productId == null) {
                state.products + Product(
                    id = "prod_${System.nanoTime()}",
                    categoryId = categoryId,
                    name = BilingualText(nameEn.trim(), nameTa.ifBlank { nameEn }.trim()),
                    unit = BilingualText(unitEn.trim(), unitTa.ifBlank { unitEn }.trim()),
                    priceInr = priceInr.coerceAtLeast(1),
                    isAvailable = isAvailable,
                    stockCount = stockCount.coerceAtLeast(0),
                    reorderLevel = reorderLevel.coerceAtLeast(1)
                )
            } else {
                state.products.map { existing ->
                    if (existing.id == productId) {
                        existing.copy(
                            categoryId = categoryId,
                            name = BilingualText(nameEn.trim(), nameTa.ifBlank { nameEn }.trim()),
                            unit = BilingualText(unitEn.trim(), unitTa.ifBlank { unitEn }.trim()),
                            priceInr = priceInr.coerceAtLeast(1),
                            isAvailable = isAvailable,
                            stockCount = stockCount.coerceAtLeast(0),
                            reorderLevel = reorderLevel.coerceAtLeast(1)
                        )
                    } else {
                        existing
                    }
                }
            }
            state.copy(
                products = updatedProducts,
                onboardingSteps = state.onboardingSteps.map { step ->
                    if (step.id == "step_prod") step.copy(isDone = true) else step
                }
            )
        }
    }

    override fun addInventoryBatch(
        productId: String,
        batchCode: String,
        quantity: Int,
        expiryDateLabel: String,
        daysToExpiry: Int
    ) {
        if (quantity <= 0) return
        _snapshot.update { state ->
            val batch = InventoryBatch(
                id = "batch_${System.nanoTime()}",
                productId = productId,
                batchCode = batchCode.trim().uppercase(),
                quantity = quantity,
                expiryDateLabel = expiryDateLabel.trim(),
                daysToExpiry = daysToExpiry
            )
            val updatedProducts = state.products.map { prod ->
                if (prod.id == productId) {
                    val nearest = listOfNotNull(prod.nearestExpiryDays, daysToExpiry).minOrNull()
                    prod.copy(
                        stockCount = prod.stockCount + quantity,
                        nearestExpiryDays = nearest
                    )
                } else {
                    prod
                }
            }
            state.copy(
                batches = listOf(batch) + state.batches,
                products = updatedProducts
            )
        }
    }

    override fun adjustConsumable(consumableId: String, delta: Int) {
        _snapshot.update { state ->
            state.copy(
                consumables = state.consumables.map { item ->
                    if (item.id == consumableId) {
                        item.copy(quantity = (item.quantity + delta).coerceAtLeast(0))
                    } else {
                        item
                    }
                }
            )
        }
    }

    override fun addExpense(
        categoryEn: String,
        categoryTa: String,
        amountInr: Int,
        note: String
    ) {
        if (amountInr <= 0) return
        _snapshot.update { state ->
            val entry = ExpenseEntry(
                id = "exp_${System.nanoTime()}",
                category = BilingualText(categoryEn.trim(), categoryTa.ifBlank { categoryEn }.trim()),
                amountInr = amountInr,
                dateLabel = "Today",
                note = note.trim()
            )
            state.copy(expenses = listOf(entry) + state.expenses)
        }
    }

    override fun addStaffMember(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        _snapshot.update { state ->
            if (clean in state.staffMembers) state else state.copy(staffMembers = state.staffMembers + clean)
        }
    }

    override fun updateShopDetails(
        nameEn: String,
        nameTa: String,
        areaEn: String,
        areaTa: String,
        address: String,
        phone: String
    ) {
        _snapshot.update { state ->
            state.copy(
                shop = state.shop.copy(
                    name = BilingualText(nameEn.trim(), nameTa.ifBlank { nameEn }.trim()),
                    area = BilingualText(areaEn.trim(), areaTa.ifBlank { areaEn }.trim()),
                    address = address.trim(),
                    phone = phone.trim()
                )
            )
        }
    }

    override fun signUpOwner(email: String) {
        val clean = email.trim()
        if (clean.isBlank()) return
        _snapshot.update { state ->
            state.copy(
                ownerEmail = clean,
                isOwnerSignedUp = true
            )
        }
    }

    override fun setupShopWizard(
        nameEn: String,
        nameTa: String,
        areasCsv: String,
        address: String,
        phone: String
    ) {
        val areasList = areasCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        val primaryArea = areasList.firstOrNull() ?: _snapshot.value.shop.area.en
        _snapshot.update { state ->
            state.copy(
                shop = state.shop.copy(
                    name = BilingualText(nameEn.trim(), nameTa.ifBlank { nameEn }.trim()),
                    area = BilingualText(primaryArea, primaryArea),
                    address = address.trim(),
                    phone = phone.trim()
                ),
                deliveryAreas = areasList,
                onboardingSteps = state.onboardingSteps.map { step ->
                    if (step.id == "step_prod") step.copy(isDone = true) else step
                }
            )
        }
    }

    override fun upgradeSubscription(planId: String, isAnnual: Boolean) {
        _snapshot.update { state ->
            val tier = state.subscriptionPlans.firstOrNull { it.id == planId }
                ?: state.subscriptionPlans.firstOrNull()
            val label = if (tier != null) {
                if (isAnnual) "${tier.name.en} Annual" else "${tier.name.en} Monthly"
            } else {
                "Growth Plan"
            }
            state.copy(
                shop = state.shop.copy(
                    subscriptionPlanName = label,
                    trialDaysRemaining = if (isAnnual) 365 else 30,
                    isReadOnly = false
                )
            )
        }
    }

    override fun toggleOnboardingStep(stepId: String) {
        _snapshot.update { state ->
            state.copy(
                onboardingSteps = state.onboardingSteps.map { step ->
                    if (step.id == stepId) step.copy(isDone = !step.isDone) else step
                }
            )
        }
    }
}
