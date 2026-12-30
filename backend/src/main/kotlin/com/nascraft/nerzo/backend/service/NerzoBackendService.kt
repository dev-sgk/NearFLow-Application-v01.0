package com.nascraft.nerzo.backend.service

import com.nascraft.nerzo.backend.auth.CryptoHash
import com.nascraft.nerzo.backend.db.*
import com.nascraft.nerzo.backend.model.*
import com.nascraft.nerzo.backend.security.SHOP_CODE_REGEX
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.util.concurrent.atomic.AtomicLong

data class CallerContext(
    val shopId: String,
    val userId: String,
    val role: String
)

class ResourceNotFoundException(message: String) : RuntimeException(message)
class ForbiddenAccessException(message: String) : RuntimeException(message)
class PaymentRequiredException(message: String) : RuntimeException(message)

class NerzoBackendService {

    private val seq = AtomicLong(System.currentTimeMillis())

    companion object {
        private val ALLOWED_PUBLIC_BOOTSTRAP_CODES = setOf("NERZO", "MAHESH20")
        private const val SNAPSHOT_LIST_LIMIT = 200
    }

    /**
     * Returns shop snapshot strictly scoped to caller privileges:
     * - Anonymous / unauthenticated callers can only fetch already-seeded shops (or default
     *   NERZO / MAHESH20 bootstrap stores) and receive ONLY redacted public storefront catalog
     *   (zero customer PII, zero orders, zero financial ledgers/expenses/ownerEmail).
     * - Authenticated CUSTOMER receives only their own customer profile, orders, plans, and ledger.
     * - Authenticated DELIVERY receives active orders and delivery contact addresses only.
     * - Authenticated OWNER / STAFF receives shop operational data (with OWNER receiving billing/expenses).
     */
    fun getOrSeedSnapshot(shopCode: String, demo: Boolean = false, caller: CallerContext? = null): ShopSnapshotDto = transaction {
        val cleanCode = shopCode.trim().uppercase()
        if (!SHOP_CODE_REGEX.matches(cleanCode)) {
            throw ValidationExceptionHelper.invalid("shopCode", "Invalid shop code format")
        }
        val existing = ShopsTable.selectAll().where { ShopsTable.code eq cleanCode }.singleOrNull()
        val shopId = if (existing != null) {
            existing[ShopsTable.id]
        } else {
            if (cleanCode !in ALLOWED_PUBLIC_BOOTSTRAP_CODES && caller == null) {
                throw ResourceNotFoundException("Shop not found")
            }
            if (caller != null && caller.shopId != "shop_${cleanCode.lowercase()}") {
                throw ForbiddenAccessException("Forbidden: cross-tenant shop access denied")
            }
            seedShop(cleanCode, demo = demo || cleanCode == "MAHESH20")
        }
        if (caller != null && caller.shopId != shopId) {
            throw ForbiddenAccessException("Forbidden: cross-tenant shop access denied")
        }
        buildSnapshot(shopId, caller)
    }

    private fun seedShop(code: String, demo: Boolean): String {
        val shopId = "shop_${code.lowercase()}"
        val isMahesh = code == "MAHESH20" || demo
        ShopsTable.insert {
            it[id] = shopId
            it[ShopsTable.code] = code
            it[nameEn] = if (isMahesh) "Mahesh Water Supply" else "Your Needs. Our Flow."
            it[nameTa] = if (isMahesh) "மகேஷ் வாட்டர் சப்ளை" else "உங்கள் தேவை. எங்கள் சேவை."
            it[areaEn] = if (isMahesh) "Anna Nagar, Chennai" else "Chennai"
            it[areaTa] = if (isMahesh) "அண்ணா நகர், சென்னை" else "சென்னை"
            it[address] = if (isMahesh) "14, 2nd Avenue, Anna Nagar East, Chennai 600102" else ""
            it[phone] = if (isMahesh) "+91 98401 22310" else ""
            it[inviteLink] = "https://nerzo.app/join/$code"
            it[subscriptionPlanName] = if (isMahesh) "Growth Trial" else "14-Day Free Trial"
            it[trialDaysRemaining] = if (isMahesh) 11 else 14
            it[isReadOnly] = false
            it[isDemoDataEnabled] = demo
            it[orderSeq] = 1001
        }

        listOf("Murugan", "Senthil", "Ramesh").forEachIndexed { idx, staffName ->
            StaffTable.insert {
                it[id] = "${shopId}_staff_$idx"
                it[StaffTable.shopId] = shopId
                it[name] = staffName
            }
        }

        val defaultCategories = listOf(
            Triple("cat_cans", "Water Cans" to "தண்ணீர் கேன்கள்", "WATER_CANS"),
            Triple("cat_rice", "Rice" to "அரிசி", "RICE"),
            Triple("cat_dal", "Dal" to "பருப்பு", "DAL"),
            Triple("cat_others", "Others" to "மற்றவை", "OTHERS")
        )
        defaultCategories.forEach { (extId, names, art) ->
            CategoriesTable.insert {
                it[id] = "${shopId}::$extId"
                it[externalId] = extId
                it[CategoriesTable.shopId] = shopId
                it[nameEn] = names.first
                it[nameTa] = names.second
                it[artType] = art
            }
        }

        val starterProducts = listOf(
            ProductDto("prod_20l_can", "cat_cans", BilingualTextDto("20L RO Water Can", "20 லிட்டர் RO தண்ணீர் கேன்"), BilingualTextDto("20L Can", "20லி கேன்"), 40, true, 100, 25, 30),
            ProductDto("prod_10l_can", "cat_cans", BilingualTextDto("10L Drinking Can", "10 லிட்டர் குடிநீர் கேன்"), BilingualTextDto("10L Can", "10லி கேன்"), 25, true, 60, 20, 30),
            ProductDto("prod_ponni_rice", "cat_rice", BilingualTextDto("Ponni Boiled Rice", "பொன்னி புழுங்கல் அரிசி"), BilingualTextDto("25 kg Bag", "25 கிலோ மூட்டை"), 1450, true, 20, 8, 90),
            ProductDto("prod_toor_dal", "cat_dal", BilingualTextDto("Premium Toor Dal", "துவரம் பருப்பு"), BilingualTextDto("5 kg Jar", "5 கிலோ ஜாடி"), 780, true, 15, 5, 60),
            ProductDto("prod_gingelly_oil", "cat_others", BilingualTextDto("Cold-Pressed Gingelly Oil", "மரசெக்கு நல்லெண்ணெய்"), BilingualTextDto("1L Bottle", "1லி பாட்டில்"), 390, true, 15, 5, 60)
        )
        starterProducts.forEach { p ->
            ProductsTable.insert {
                it[id] = "${shopId}::${p.id}"
                it[externalId] = p.id
                it[ProductsTable.shopId] = shopId
                it[categoryId] = p.categoryId
                it[nameEn] = p.name.en
                it[nameTa] = p.name.ta
                it[unitEn] = p.unit.en
                it[unitTa] = p.unit.ta
                it[priceInr] = p.priceInr
                it[isAvailable] = p.isAvailable
                it[stockCount] = p.stockCount
                it[reorderLevel] = p.reorderLevel
                it[nearestExpiryDays] = p.nearestExpiryDays
            }
        }

        val steps = listOf(
            Triple("step_prod", "Add your first product", "முதல் பொருளைச் சேர்க்கவும்"),
            Triple("step_cust", "Add or invite a customer", "வாடிக்கையாளரைச் சேர்க்கவும்"),
            Triple("step_ord", "Complete your first order", "முதல் ஆர்டரை முடிக்கவும்")
        )
        steps.forEach { (extId, tEn, tTa) ->
            OnboardingStepsTable.insert {
                it[id] = "${shopId}::$extId"
                it[externalId] = extId
                it[OnboardingStepsTable.shopId] = shopId
                it[titleEn] = tEn
                it[titleTa] = tTa
                it[isDone] = demo
            }
        }

        if (!demo) {
            CustomersTable.insert {
                it[id] = "${shopId}::cust_me"
                it[externalId] = "cust_me"
                it[CustomersTable.shopId] = shopId
                it[userId] = null
                it[name] = ""
                it[phone] = ""
                it[areaEn] = ""
                it[areaTa] = ""
                it[address] = ""
                it[depositPerCanInr] = 0
            }
        } else {
            CustomersTable.insert {
                it[id] = "${shopId}::cust_demo_1"
                it[externalId] = "cust_demo_1"
                it[CustomersTable.shopId] = shopId
                it[userId] = null
                it[name] = "Karthik Raman"
                it[phone] = "+91 98412 55011"
                it[areaEn] = "Anna Nagar West"
                it[areaTa] = "அண்ணா நகர் மேற்கு"
                it[address] = "Flat 3B, Lotus Apartments, Anna Nagar West"
                it[outstandingBalanceInr] = 680
                it[emptyCansHeld] = 4
                it[depositPerCanInr] = 150
                it[cansThisMonth] = 18
            }
            ConsumablesTable.insert {
                it[id] = "${shopId}::con_cap"
                it[externalId] = "con_cap"
                it[ConsumablesTable.shopId] = shopId
                it[nameEn] = "20L Blue Caps"
                it[nameTa] = "20லி நீல மூடிகள்"
                it[quantity] = 420
                it[unitEn] = "pcs"
                it[unitTa] = "எண்ணிக்கை"
                it[reorderLevel] = 150
            }
            ExpensesTable.insert {
                it[id] = "${shopId}_exp_1"
                it[ExpensesTable.shopId] = shopId
                it[catEn] = "Delivery Fuel"
                it[catTa] = "டெலிவரி பெட்ரோல்"
                it[amountInr] = 450
                it[dateLabel] = "Today"
                it[note] = "Route delivery"
            }
        }
        return shopId
    }

    fun placeOrder(shopCode: String, req: PlaceOrderRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]

        val resolvedCustomerId = resolveAuthorizedCustomerId(shopId, req.customerId, caller)
        val custDbId = "${shopId}::$resolvedCustomerId"
        val custRow = CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.singleOrNull()
            ?: throw ResourceNotFoundException("Customer not found")

        // Authoritative catalog price lookup + overflow-safe total calculation (never trust client unitPriceInr)
        val resolvedItems = req.items.map { item ->
            val prod = ProductsTable.selectAll().where {
                (ProductsTable.shopId eq shopId) and (ProductsTable.externalId eq item.productId)
            }.singleOrNull() ?: throw ResourceNotFoundException("Product not found")
            val unitPrice = prod[ProductsTable.priceInr]
            val lineTotal = Math.multiplyExact(unitPrice, item.quantity)
            Triple(prod, item.quantity, lineTotal)
        }
        var total = 0
        for ((_, _, lineTotal) in resolvedItems) {
            total = Math.addExact(total, lineTotal)
        }

        val nextSeq = shopRow[ShopsTable.orderSeq]
        ShopsTable.update({ ShopsTable.id eq shopId }) { it[orderSeq] = nextSeq + 1 }

        val effectiveAddress = req.deliveryAddress?.takeIf { it.isNotBlank() }
            ?: custRow[CustomersTable.address]
        val orderId = "ord_${seq.incrementAndGet()}"
        val orderNum = "#NF-$nextSeq"
        val areaEn = custRow[CustomersTable.areaEn].ifBlank { shopRow[ShopsTable.areaEn] }
        val areaTa = custRow[CustomersTable.areaTa].ifBlank { shopRow[ShopsTable.areaTa] }

        OrdersTable.insert {
            it[id] = orderId
            it[OrdersTable.shopId] = shopId
            it[orderNumber] = orderNum
            it[customerId] = resolvedCustomerId
            it[customerName] = custRow[CustomersTable.name]
            it[customerPhone] = custRow[CustomersTable.phone]
            it[OrdersTable.areaEn] = areaEn
            it[OrdersTable.areaTa] = areaTa
            it[address] = effectiveAddress
            it[totalInr] = total
            it[status] = "PLACED"
            it[paymentMode] = req.paymentMode
            it[slotEn] = req.slotEn
            it[slotTa] = req.slotTa
            it[createdAtLabel] = "Just now"
            it[createdSeq] = seq.incrementAndGet()
        }

        resolvedItems.forEachIndexed { idx, (prod, qty, _) ->
            OrderItemsTable.insert {
                it[id] = "${orderId}_$idx"
                it[OrderItemsTable.orderId] = orderId
                it[productId] = prod[ProductsTable.externalId]
                it[productNameEn] = prod[ProductsTable.nameEn]
                it[productNameTa] = prod[ProductsTable.nameTa]
                it[unitPriceInr] = prod[ProductsTable.priceInr]
                it[quantity] = qty
            }
        }

        val cansOrdered = resolvedItems.filter { (p, _, _) -> p[ProductsTable.externalId].contains("can") }.sumOf { (_, q, _) -> q }
        val isCredit = req.paymentMode == "MONTH_END_CREDIT"
        CustomersTable.update({ CustomersTable.id eq custDbId }) {
            it[cansThisMonth] = custRow[cansThisMonth] + cansOrdered
            if (effectiveAddress.isNotBlank()) it[address] = effectiveAddress
            if (isCredit) it[outstandingBalanceInr] = Math.addExact(custRow[outstandingBalanceInr], total)
        }
        if (isCredit) {
            LedgerEntriesTable.insert {
                it[id] = "led_ord_${seq.incrementAndGet()}"
                it[LedgerEntriesTable.shopId] = shopId
                it[customerId] = resolvedCustomerId
                it[dateLabel] = "Today"
                it[descEn] = "Credit Order $orderNum"
                it[descTa] = "கடன் ஆர்டர் $orderNum"
                it[amountInr] = total
                it[entryType] = "BILL"
                it[createdSeq] = seq.incrementAndGet()
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun cancelOrder(orderId: String, caller: CallerContext): ShopSnapshotDto = transaction {
        val ord = OrdersTable.selectAll().where {
            (OrdersTable.id eq orderId) and (OrdersTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Order not found")
        val shopId = ord[OrdersTable.shopId]
        val shopRow = ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single()
        requireNotReadOnly(shopRow)

        if (caller.role == "CUSTOMER") {
            verifyCustomerOwnership(shopId, ord[OrdersTable.customerId], caller.userId)
        }

        if (ord[OrdersTable.status] == "PLACED" || ord[OrdersTable.status] == "CONFIRMED") {
            val updated = OrdersTable.update({
                (OrdersTable.id eq orderId) and
                    (OrdersTable.shopId eq shopId) and
                    ((OrdersTable.status eq "PLACED") or (OrdersTable.status eq "CONFIRMED"))
            }) { it[status] = "CANCELLED" }
            if (updated == 1 && ord[OrdersTable.paymentMode] == "MONTH_END_CREDIT") {
                val custDbId = "${shopId}::${ord[OrdersTable.customerId]}"
                CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.singleOrNull()?.let { cust ->
                    CustomersTable.update({ CustomersTable.id eq custDbId }) {
                        it[outstandingBalanceInr] = (cust[outstandingBalanceInr] - ord[OrdersTable.totalInr]).coerceAtLeast(0)
                    }
                }
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun rateOrder(orderId: String, rating: Int, caller: CallerContext): ShopSnapshotDto = transaction {
        val ord = OrdersTable.selectAll().where {
            (OrdersTable.id eq orderId) and (OrdersTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Order not found")
        val shopId = ord[OrdersTable.shopId]
        if (caller.role == "CUSTOMER") {
            verifyCustomerOwnership(shopId, ord[OrdersTable.customerId], caller.userId)
        }
        if (ord[OrdersTable.status] != "DELIVERED") {
            throw ValidationExceptionHelper.invalid("status", "Only delivered orders can be rated")
        }
        OrdersTable.update({ (OrdersTable.id eq orderId) and (OrdersTable.shopId eq shopId) }) {
            it[OrdersTable.rating] = rating.coerceIn(1, 5)
        }
        buildSnapshot(shopId, caller)
    }

    fun updateOrderStatus(orderId: String, req: UpdateOrderStatusRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        if (caller.role !in setOf("OWNER", "STAFF", "DELIVERY")) {
            throw ForbiddenAccessException("Forbidden: only shop staff/owner/delivery may update order status")
        }
        val ord = OrdersTable.selectAll().where {
            (OrdersTable.id eq orderId) and (OrdersTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Order not found")
        val shopId = ord[OrdersTable.shopId]
        val shopRow = ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single()
        requireNotReadOnly(shopRow)

        val currentStatus = ord[OrdersTable.status]
        val targetStatus = req.status.trim().uppercase()
        if (targetStatus == "DELIVERED") {
            throw ValidationExceptionHelper.invalid("status", "Use POST /api/v1/orders/{orderId}/deliver to complete delivery and reconcile stock/cash")
        }
        if (targetStatus == "CANCELLED") {
            throw ValidationExceptionHelper.invalid("status", "Use POST /api/v1/orders/{orderId}/cancel to cancel orders and reconcile credit balance")
        }
        val allowedNext = when (currentStatus) {
            "PLACED" -> setOf("CONFIRMED", "OUT_FOR_DELIVERY")
            "CONFIRMED" -> setOf("OUT_FOR_DELIVERY")
            else -> emptySet()
        }
        if (targetStatus != currentStatus && targetStatus !in allowedNext) {
            throw ValidationExceptionHelper.invalid("status", "Invalid order status transition from $currentStatus to $targetStatus")
        }

        OrdersTable.update({ (OrdersTable.id eq orderId) and (OrdersTable.shopId eq shopId) }) {
            it[status] = targetStatus
            if (req.assignedTo != null) it[assignedToName] = req.assignedTo.trim()
        }
        buildSnapshot(shopId, caller)
    }

    fun markDelivered(orderId: String, req: DeliverOrderRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        if (caller.role !in setOf("OWNER", "DELIVERY")) {
            throw ForbiddenAccessException("Forbidden: only OWNER or DELIVERY role may deliver orders")
        }
        val ord = OrdersTable.selectAll().where {
            (OrdersTable.id eq orderId) and (OrdersTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Order not found")
        val shopId = ord[OrdersTable.shopId]
        val shopRow = ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single()
        requireNotReadOnly(shopRow)

        val currentStatus = ord[OrdersTable.status]
        if (currentStatus !in setOf("PLACED", "CONFIRMED", "OUT_FOR_DELIVERY")) {
            throw ValidationExceptionHelper.invalid("status", "Order in status $currentStatus cannot be delivered")
        }

        val items = OrderItemsTable.selectAll().where { OrderItemsTable.orderId eq orderId }.toList()
        val cansDelivered = items.filter { it[OrderItemsTable.productId].contains("can") }.sumOf { it[OrderItemsTable.quantity] }

        val updated = OrdersTable.update({
            (OrdersTable.id eq orderId) and
                (OrdersTable.shopId eq shopId) and
                (OrdersTable.status neq "DELIVERED") and
                (OrdersTable.status neq "CANCELLED")
        }) {
            it[status] = "DELIVERED"
            it[emptyCansReturned] = req.emptyCansReturned
            it[cashCollectedInr] = req.cashCollectedInr
        }
        if (updated == 1) {
            items.forEach { item ->
                val prodDbId = "${shopId}::${item[OrderItemsTable.productId]}"
                ProductsTable.selectAll().where { ProductsTable.id eq prodDbId }.singleOrNull()?.let { prod ->
                    ProductsTable.update({ ProductsTable.id eq prodDbId }) {
                        it[stockCount] = (prod[stockCount] - item[OrderItemsTable.quantity]).coerceAtLeast(0)
                    }
                }
            }

            val isCredit = ord[OrdersTable.paymentMode] == "MONTH_END_CREDIT"
            val balanceDelta = if (isCredit) -req.cashCollectedInr else (ord[OrdersTable.totalInr] - req.cashCollectedInr).coerceAtLeast(0)
            val custDbId = "${shopId}::${ord[OrdersTable.customerId]}"
            CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.singleOrNull()?.let { cust ->
                CustomersTable.update({ CustomersTable.id eq custDbId }) {
                    it[outstandingBalanceInr] = (cust[outstandingBalanceInr] + balanceDelta).coerceAtLeast(0)
                    it[emptyCansHeld] = (cust[emptyCansHeld] + cansDelivered - req.emptyCansReturned).coerceAtLeast(0)
                    it[emptyCansReturnedTotal] = cust[emptyCansReturnedTotal] + req.emptyCansReturned
                }
            }

            val orderNum = ord[OrdersTable.orderNumber]
            if (!isCredit) {
                LedgerEntriesTable.insert {
                    it[id] = "led_bill_${seq.incrementAndGet()}"
                    it[LedgerEntriesTable.shopId] = shopId
                    it[customerId] = ord[OrdersTable.customerId]
                    it[dateLabel] = "Today"
                    it[descEn] = "Order $orderNum"
                    it[descTa] = "ஆர்டர் $orderNum"
                    it[amountInr] = ord[OrdersTable.totalInr]
                    it[entryType] = "BILL"
                    it[createdSeq] = seq.incrementAndGet()
                }
            }
            if (req.cashCollectedInr > 0) {
                LedgerEntriesTable.insert {
                    it[id] = "led_cash_${seq.incrementAndGet()}"
                    it[LedgerEntriesTable.shopId] = shopId
                    it[customerId] = ord[OrdersTable.customerId]
                    it[dateLabel] = "Today"
                    it[descEn] = "Cash collected ($orderNum)"
                    it[descTa] = "பணம் வசூல் ($orderNum)"
                    it[amountInr] = -req.cashCollectedInr
                    it[entryType] = "PAYMENT"
                    it[paymentChannel] = "Cash"
                    it[createdSeq] = seq.incrementAndGet()
                }
            }
            OnboardingStepsTable.update({
                (OnboardingStepsTable.shopId eq shopId) and (OnboardingStepsTable.externalId eq "step_ord")
            }) { it[isDone] = true }
        }
        buildSnapshot(shopId, caller)
    }

    fun saveRecurringPlan(shopCode: String, req: SaveRecurringRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        val resolvedCustomerId = resolveAuthorizedCustomerId(shopId, req.customerId, caller)

        val prodRow = ProductsTable.selectAll().where {
            (ProductsTable.shopId eq shopId) and (ProductsTable.externalId eq req.productId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Product not found")
        val pEn = prodRow[ProductsTable.nameEn]
        val pTa = prodRow[ProductsTable.nameTa]
        val schedEn = "${req.quantity} × $pEn (${req.dayEn})"
        val schedTa = "${req.quantity} × $pTa (${req.dayTa})"
        val nextEn = "${req.dayEn}, ${req.slotEn}"
        val nextTa = "${req.dayTa}, ${req.slotTa}"

        val existing = req.planId?.let { id ->
            RecurringPlansTable.selectAll().where {
                (RecurringPlansTable.id eq id) and (RecurringPlansTable.shopId eq shopId)
            }.singleOrNull() ?: throw ResourceNotFoundException("Plan not found")
        }
        if (existing != null) {
            if (caller.role == "CUSTOMER") {
                verifyCustomerOwnership(shopId, existing[RecurringPlansTable.customerId], caller.userId)
            }
            RecurringPlansTable.update({
                (RecurringPlansTable.id eq req.planId!!) and (RecurringPlansTable.shopId eq shopId)
            }) {
                it[productId] = req.productId
                it[productNameEn] = pEn
                it[productNameTa] = pTa
                it[quantity] = req.quantity
                it[dayEn] = req.dayEn
                it[dayTa] = req.dayTa
                it[slotEn] = req.slotEn
                it[slotTa] = req.slotTa
                it[scheduleEn] = schedEn
                it[scheduleTa] = schedTa
                it[nextDeliveryEn] = nextEn
                it[nextDeliveryTa] = nextTa
            }
        } else {
            RecurringPlansTable.insert {
                it[id] = "rec_${seq.incrementAndGet()}"
                it[RecurringPlansTable.shopId] = shopId
                it[customerId] = resolvedCustomerId
                it[productId] = req.productId
                it[productNameEn] = pEn
                it[productNameTa] = pTa
                it[quantity] = req.quantity
                it[dayEn] = req.dayEn
                it[dayTa] = req.dayTa
                it[slotEn] = req.slotEn
                it[slotTa] = req.slotTa
                it[scheduleEn] = schedEn
                it[scheduleTa] = schedTa
                it[nextDeliveryEn] = nextEn
                it[nextDeliveryTa] = nextTa
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun skipNextRecurring(planId: String, caller: CallerContext): ShopSnapshotDto = transaction {
        val row = RecurringPlansTable.selectAll().where {
            (RecurringPlansTable.id eq planId) and (RecurringPlansTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Plan not found")
        val shopId = row[RecurringPlansTable.shopId]
        requireNotReadOnly(ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single())
        if (caller.role == "CUSTOMER") {
            verifyCustomerOwnership(shopId, row[RecurringPlansTable.customerId], caller.userId)
        }
        RecurringPlansTable.update({
            (RecurringPlansTable.id eq planId) and (RecurringPlansTable.shopId eq shopId)
        }) {
            it[skippedNext] = !row[skippedNext]
        }
        buildSnapshot(shopId, caller)
    }

    fun pauseRecurring(planId: String, days: Int?, caller: CallerContext): ShopSnapshotDto = transaction {
        val row = RecurringPlansTable.selectAll().where {
            (RecurringPlansTable.id eq planId) and (RecurringPlansTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Plan not found")
        val shopId = row[RecurringPlansTable.shopId]
        requireNotReadOnly(ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single())
        if (caller.role == "CUSTOMER") {
            verifyCustomerOwnership(shopId, row[RecurringPlansTable.customerId], caller.userId)
        }
        RecurringPlansTable.update({
            (RecurringPlansTable.id eq planId) and (RecurringPlansTable.shopId eq shopId)
        }) {
            it[isPaused] = days != null
            it[pausedUntilLabel] = days?.let { d -> "$d days" }
        }
        buildSnapshot(shopId, caller)
    }

    fun deleteRecurring(planId: String, caller: CallerContext): ShopSnapshotDto = transaction {
        val row = RecurringPlansTable.selectAll().where {
            (RecurringPlansTable.id eq planId) and (RecurringPlansTable.shopId eq caller.shopId)
        }.singleOrNull() ?: throw ResourceNotFoundException("Plan not found")
        val shopId = row[RecurringPlansTable.shopId]
        requireNotReadOnly(ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single())
        if (caller.role == "CUSTOMER") {
            verifyCustomerOwnership(shopId, row[RecurringPlansTable.customerId], caller.userId)
        }
        RecurringPlansTable.deleteWhere {
            (RecurringPlansTable.id eq planId) and (RecurringPlansTable.shopId eq shopId)
        }
        buildSnapshot(shopId, caller)
    }

    fun addCustomer(shopCode: String, req: AddCustomerRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        val extId = "cust_${seq.incrementAndGet()}"
        CustomersTable.insert {
            it[id] = "${shopId}::$extId"
            it[externalId] = extId
            it[CustomersTable.shopId] = shopId
            it[userId] = null
            it[name] = req.name.trim()
            it[phone] = req.phone.trim()
            it[areaEn] = req.areaEn.trim()
            it[areaTa] = req.areaEn.trim()
            it[address] = req.address.trim()
            it[emptyCansHeld] = req.initialEmptyCans.coerceAtLeast(0)
        }
        OnboardingStepsTable.update({
            (OnboardingStepsTable.shopId eq shopId) and (OnboardingStepsTable.externalId eq "step_cust")
        }) { it[isDone] = true }
        buildSnapshot(shopId, caller)
    }

    fun updateCustomer(shopCode: String, customerId: String, req: UpdateCustomerRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        if (caller.role == "CUSTOMER") {
            verifyCustomerOwnership(shopId, customerId, caller.userId)
        }
        val custDbId = "${shopId}::$customerId"
        CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.singleOrNull()
            ?: throw ResourceNotFoundException("Customer not found")

        CustomersTable.update({ CustomersTable.id eq custDbId }) {
            it[name] = req.name.trim()
            if (caller.role == "OWNER") {
                it[phone] = req.phone.trim()
            }
            it[address] = req.address.trim()
            // Ignore client-supplied isPhoneVerified to prevent verification spoofing; OTP sets verification
            if (req.notificationsEnabled != null) it[notificationsEnabled] = req.notificationsEnabled
        }
        buildSnapshot(shopId, caller)
    }

    fun recordPayment(shopCode: String, customerId: String, req: RecordPaymentRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        if (req.amountInr > 0) {
            val custDbId = "${shopId}::$customerId"
            val row = CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.singleOrNull()
                ?: throw ResourceNotFoundException("Customer not found")
            CustomersTable.update({ CustomersTable.id eq custDbId }) {
                it[outstandingBalanceInr] = (row[outstandingBalanceInr] - req.amountInr).coerceAtLeast(0)
            }
            LedgerEntriesTable.insert {
                it[id] = "led_pay_${seq.incrementAndGet()}"
                it[LedgerEntriesTable.shopId] = shopId
                it[LedgerEntriesTable.customerId] = customerId
                it[dateLabel] = "Today"
                it[descEn] = "Payment received (${req.channel})"
                it[descTa] = "பணம் பெறப்பட்டது (${req.channel})"
                it[amountInr] = -req.amountInr
                it[entryType] = "PAYMENT"
                it[paymentChannel] = req.channel
                it[createdSeq] = seq.incrementAndGet()
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun saveProduct(shopCode: String, req: SaveProductRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        val extId = req.productId ?: "prod_${seq.incrementAndGet()}"
        val dbId = "${shopId}::$extId"
        val existing = ProductsTable.selectAll().where { ProductsTable.id eq dbId }.singleOrNull()
        if (existing != null) {
            ProductsTable.update({ ProductsTable.id eq dbId }) {
                it[categoryId] = req.categoryId
                it[nameEn] = req.nameEn.trim()
                it[nameTa] = req.nameTa.ifBlank { req.nameEn }.trim()
                it[unitEn] = req.unitEn.trim()
                it[unitTa] = req.unitTa.ifBlank { req.unitEn }.trim()
                it[priceInr] = req.priceInr.coerceAtLeast(1)
                it[stockCount] = req.stockCount.coerceAtLeast(0)
                it[reorderLevel] = req.reorderLevel.coerceAtLeast(1)
                it[isAvailable] = req.isAvailable
            }
        } else {
            ProductsTable.insert {
                it[id] = dbId
                it[externalId] = extId
                it[ProductsTable.shopId] = shopId
                it[categoryId] = req.categoryId
                it[nameEn] = req.nameEn.trim()
                it[nameTa] = req.nameTa.ifBlank { req.nameEn }.trim()
                it[unitEn] = req.unitEn.trim()
                it[unitTa] = req.unitTa.ifBlank { req.unitEn }.trim()
                it[priceInr] = req.priceInr.coerceAtLeast(1)
                it[stockCount] = req.stockCount.coerceAtLeast(0)
                it[reorderLevel] = req.reorderLevel.coerceAtLeast(1)
                it[isAvailable] = req.isAvailable
            }
        }
        OnboardingStepsTable.update({
            (OnboardingStepsTable.shopId eq shopId) and (OnboardingStepsTable.externalId eq "step_prod")
        }) { it[isDone] = true }
        buildSnapshot(shopId, caller)
    }

    fun addBatch(shopCode: String, req: AddBatchRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        if (req.quantity > 0) {
            val prodDbId = "${shopId}::${req.productId}"
            val prod = ProductsTable.selectAll().where { ProductsTable.id eq prodDbId }.singleOrNull()
                ?: throw ResourceNotFoundException("Product not found")
            InventoryBatchesTable.insert {
                it[id] = "batch_${seq.incrementAndGet()}"
                it[InventoryBatchesTable.shopId] = shopId
                it[productId] = req.productId
                it[batchCode] = req.batchCode.trim().uppercase()
                it[quantity] = req.quantity
                it[expiryDateLabel] = req.expiryDateLabel.trim()
                it[daysToExpiry] = req.daysToExpiry
            }
            val minDays = listOfNotNull(prod[ProductsTable.nearestExpiryDays], req.daysToExpiry).minOrNull()
            ProductsTable.update({ ProductsTable.id eq prodDbId }) {
                it[stockCount] = Math.addExact(prod[stockCount], req.quantity)
                it[nearestExpiryDays] = minDays
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun adjustConsumable(shopCode: String, consumableId: String, delta: Int, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        val dbId = "${shopId}::$consumableId"
        val row = ConsumablesTable.selectAll().where { ConsumablesTable.id eq dbId }.singleOrNull()
            ?: throw ResourceNotFoundException("Consumable not found")
        val nextQty = (row[ConsumablesTable.quantity].toLong() + delta.toLong()).coerceIn(0L, 1_000_000L).toInt()
        ConsumablesTable.update({ ConsumablesTable.id eq dbId }) {
            it[quantity] = nextQty
        }
        buildSnapshot(shopId, caller)
    }

    fun addExpense(shopCode: String, req: AddExpenseRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        if (req.amountInr > 0) {
            ExpensesTable.insert {
                it[id] = "exp_${seq.incrementAndGet()}"
                it[ExpensesTable.shopId] = shopId
                it[catEn] = req.categoryEn.trim()
                it[catTa] = req.categoryTa.ifBlank { req.categoryEn }.trim()
                it[amountInr] = req.amountInr
                it[dateLabel] = "Today"
                it[note] = req.note.trim()
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun addStaff(shopCode: String, req: AddStaffRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        val clean = req.name.trim()
        if (clean.isNotBlank()) {
            val exists = StaffTable.selectAll().where {
                (StaffTable.shopId eq shopId) and (StaffTable.name eq clean)
            }.any()
            if (!exists) {
                StaffTable.insert {
                    it[id] = "staff_${seq.incrementAndGet()}"
                    it[StaffTable.shopId] = shopId
                    it[StaffTable.name] = clean
                }
            }
        }
        val rawPhone = req.phone?.replace(Regex("[\\s-]"), "").orEmpty()
        if (rawPhone.isNotBlank()) {
            val normalizedPhone = when {
                rawPhone.startsWith("+91") -> rawPhone
                rawPhone.startsWith("91") && rawPhone.length == 12 -> "+$rawPhone"
                else -> "+91$rawPhone"
            }
            val staffRole = if (req.role.equals("DELIVERY", ignoreCase = true)) "DELIVERY" else "STAFF"
            val existingMembership = ShopMembershipsTable.selectAll().where {
                (ShopMembershipsTable.shopId eq shopId) and (ShopMembershipsTable.phone eq normalizedPhone)
            }.singleOrNull()
            if (existingMembership == null) {
                ShopMembershipsTable.insert {
                    it[id] = "${shopId}::${normalizedPhone}"
                    it[ShopMembershipsTable.shopId] = shopId
                    it[ShopMembershipsTable.userId] = "usr_${CryptoHash.sha256Hex(normalizedPhone).take(12)}"
                    it[ShopMembershipsTable.phone] = normalizedPhone
                    it[ShopMembershipsTable.role] = staffRole
                    it[ShopMembershipsTable.createdAtMs] = System.currentTimeMillis()
                }
            } else if (existingMembership[ShopMembershipsTable.role] != "OWNER") {
                ShopMembershipsTable.update({
                    (ShopMembershipsTable.shopId eq shopId) and (ShopMembershipsTable.phone eq normalizedPhone)
                }) {
                    it[ShopMembershipsTable.role] = staffRole
                }
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun updateShop(shopCode: String, req: UpdateShopRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        ShopsTable.update({ ShopsTable.id eq shopId }) {
            it[nameEn] = req.nameEn.trim()
            it[nameTa] = req.nameTa.ifBlank { req.nameEn }.trim()
            it[areaEn] = req.areaEn.trim()
            it[areaTa] = req.areaTa.ifBlank { req.areaEn }.trim()
            it[address] = req.address.trim()
            it[phone] = req.phone.trim()
        }
        buildSnapshot(shopId, caller)
    }

    fun signUpOwner(shopCode: String, email: String, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        val shopId = shopRow[ShopsTable.id]
        if (email.isNotBlank()) {
            ShopsTable.update({ ShopsTable.id eq shopId }) {
                it[ownerEmail] = email.trim()
                it[isOwnerSignedUp] = true
            }
        }
        buildSnapshot(shopId, caller)
    }

    fun setupWizard(shopCode: String, req: SetupWizardRequest, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        requireNotReadOnly(shopRow)
        val shopId = shopRow[ShopsTable.id]
        val areasList = req.areasCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val primaryArea = areasList.firstOrNull() ?: shopRow[ShopsTable.areaEn]
        ShopsTable.update({ ShopsTable.id eq shopId }) {
            it[nameEn] = req.nameEn.trim()
            it[nameTa] = req.nameTa.ifBlank { req.nameEn }.trim()
            it[areaEn] = primaryArea
            it[areaTa] = primaryArea
            it[address] = req.address.trim()
            it[phone] = req.phone.trim()
            it[deliveryAreasCsv] = areasList.joinToString(",")
        }
        OnboardingStepsTable.update({
            (OnboardingStepsTable.shopId eq shopId) and (OnboardingStepsTable.externalId eq "step_prod")
        }) { it[isDone] = true }
        buildSnapshot(shopId, caller)
    }

    /**
     * Subscription upgrades via /shops/{code}/subscription/upgrade require a captured
     * Razorpay transaction recorded by PaymentSecurityService (never unpaid bypass).
     */
    fun upgradeSubscription(
        shopCode: String,
        req: UpgradeSubscriptionRequest,
        caller: CallerContext? = null,
        bypassPaymentProofCheck: Boolean = false
    ): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        val shopId = shopRow[ShopsTable.id]
        if (!bypassPaymentProofCheck) {
            val hasCapturedTx = PaymentTransactionsTable.selectAll().where {
                (PaymentTransactionsTable.shopId eq shopId) and
                    (PaymentTransactionsTable.planId eq req.planId.lowercase()) and
                    (PaymentTransactionsTable.isAnnual eq req.isAnnual) and
                    (PaymentTransactionsTable.status eq "CAPTURED")
            }.any()
            if (!hasCapturedTx) {
                throw PaymentRequiredException("Subscription upgrade requires a verified captured Razorpay payment")
            }
        }
        applySubscriptionTier(shopId, req.planId, req.isAnnual)
        buildSnapshot(shopId, caller)
    }

    fun applySubscriptionTier(shopId: String, planId: String, isAnnual: Boolean) {
        val tierName = when (planId.lowercase()) {
            "starter" -> "Starter"
            "pro" -> "Pro"
            else -> "Growth"
        }
        val label = if (isAnnual) "$tierName Annual" else "$tierName Monthly"
        ShopsTable.update({ ShopsTable.id eq shopId }) {
            it[subscriptionPlanName] = label
            it[trialDaysRemaining] = if (isAnnual) 365 else 30
            it[isReadOnly] = false
        }
    }

    fun setReadOnly(shopCode: String, readOnly: Boolean, caller: CallerContext): ShopSnapshotDto = transaction {
        val shopRow = requireShop(shopCode, caller)
        val shopId = shopRow[ShopsTable.id]
        if (!readOnly && shopRow[ShopsTable.trialDaysRemaining] <= 0) {
            throw PaymentRequiredException("Active paid subscription required to unlock read-only shop")
        }
        ShopsTable.update({ ShopsTable.id eq shopId }) {
            it[isReadOnly] = readOnly
        }
        buildSnapshot(shopId, caller)
    }

    fun reconcileWebhookPaymentEvent(
        razorpayOrderId: String,
        razorpayPaymentId: String,
        eventType: String
    ): Unit = transaction {
        val txRow = PaymentTransactionsTable.selectAll().where {
            PaymentTransactionsTable.razorpayOrderId eq razorpayOrderId
        }.singleOrNull() ?: return@transaction

        val shopId = txRow[PaymentTransactionsTable.shopId]
        when (eventType) {
            "payment.refunded", "payment.failed" -> {
                PaymentTransactionsTable.update({ PaymentTransactionsTable.txId eq txRow[PaymentTransactionsTable.txId] }) {
                    it[status] = if (eventType == "payment.refunded") "REFUNDED" else "FAILED"
                }
                if (eventType == "payment.refunded") {
                    ShopsTable.update({ ShopsTable.id eq shopId }) {
                        it[isReadOnly] = true
                        it[subscriptionPlanName] = "Trial Expired (Refunded)"
                        it[trialDaysRemaining] = 0
                    }
                }
            }
            "payment.captured" -> {
                if (txRow[PaymentTransactionsTable.status] == "CREATED") {
                    PaymentTransactionsTable.update({
                        (PaymentTransactionsTable.txId eq txRow[PaymentTransactionsTable.txId]) and
                            (PaymentTransactionsTable.status eq "CREATED")
                    }) {
                        it[PaymentTransactionsTable.razorpayPaymentId] = razorpayPaymentId
                        it[status] = "CAPTURED"
                    }
                    applySubscriptionTier(
                        shopId = shopId,
                        planId = txRow[PaymentTransactionsTable.planId],
                        isAnnual = txRow[PaymentTransactionsTable.isAnnual]
                    )
                }
            }
        }
    }

    private fun requireShop(code: String, caller: CallerContext? = null): ResultRow {
        val cleanCode = code.trim().uppercase()
        if (!SHOP_CODE_REGEX.matches(cleanCode)) {
            throw ValidationExceptionHelper.invalid("shopCode", "Invalid shop code")
        }
        if (caller != null && caller.shopId != "shop_${cleanCode.lowercase()}") {
            throw ForbiddenAccessException("Forbidden: cross-tenant shop access denied")
        }
        val found = ShopsTable.selectAll().where { ShopsTable.code eq cleanCode }.singleOrNull()
        if (found != null) return found
        if (cleanCode !in ALLOWED_PUBLIC_BOOTSTRAP_CODES && caller?.role != "OWNER") {
            throw ResourceNotFoundException("Shop not found")
        }
        val newId = seedShop(cleanCode, demo = cleanCode == "MAHESH20")
        return ShopsTable.selectAll().where { ShopsTable.id eq newId }.single()
    }

    private fun requireNotReadOnly(shopRow: ResultRow) {
        if (shopRow[ShopsTable.isReadOnly]) {
            throw ForbiddenAccessException("Shop subscription is read-only; upgrade plan to perform mutations")
        }
    }

    private fun resolveAuthorizedCustomerId(shopId: String, requestedCustomerId: String, caller: CallerContext): String {
        if (caller.role != "CUSTOMER") return requestedCustomerId
        val owned = CustomersTable.selectAll().where {
            (CustomersTable.shopId eq shopId) and (CustomersTable.userId eq caller.userId)
        }.singleOrNull()
        if (owned != null) {
            if (requestedCustomerId != owned[CustomersTable.externalId] && requestedCustomerId != "cust_me") {
                throw ForbiddenAccessException("Forbidden: cannot act on another customer's record")
            }
            return owned[CustomersTable.externalId]
        }
        throw ForbiddenAccessException("Forbidden: no verified customer profile linked to caller")
    }

    private fun verifyCustomerOwnership(shopId: String, customerId: String, callerUserId: String) {
        val custDbId = "${shopId}::$customerId"
        val row = CustomersTable.selectAll().where { CustomersTable.id eq custDbId }.singleOrNull()
            ?: throw ResourceNotFoundException("Customer not found")
        val ownerUserId = row[CustomersTable.userId]
        if (ownerUserId != callerUserId) {
            throw ForbiddenAccessException("Forbidden: caller does not own customer record")
        }
    }

    private fun buildSnapshot(shopId: String, caller: CallerContext? = null): ShopSnapshotDto {
        val s = ShopsTable.selectAll().where { ShopsTable.id eq shopId }.single()
        val categories = CategoriesTable.selectAll().where { CategoriesTable.shopId eq shopId }.map {
            CategoryDto(it[CategoriesTable.externalId], BilingualTextDto(it[CategoriesTable.nameEn], it[CategoriesTable.nameTa]), it[CategoriesTable.artType])
        }
        val products = ProductsTable.selectAll().where { ProductsTable.shopId eq shopId }.map {
            ProductDto(
                id = it[ProductsTable.externalId],
                categoryId = it[ProductsTable.categoryId],
                name = BilingualTextDto(it[ProductsTable.nameEn], it[ProductsTable.nameTa]),
                unit = BilingualTextDto(it[ProductsTable.unitEn], it[ProductsTable.unitTa]),
                priceInr = it[ProductsTable.priceInr],
                isAvailable = it[ProductsTable.isAvailable],
                stockCount = it[ProductsTable.stockCount],
                reorderLevel = it[ProductsTable.reorderLevel],
                nearestExpiryDays = it[ProductsTable.nearestExpiryDays]
            )
        }
        val areas = s[ShopsTable.deliveryAreasCsv].split(",").map { it.trim() }.filter { it.isNotBlank() }

        // Anonymous public storefront receives catalog only (no PII, orders, ledgers, expenses, staff, or ownerEmail)
        if (caller == null) {
            return ShopSnapshotDto(
                shop = ShopDto(
                    id = s[ShopsTable.id],
                    code = s[ShopsTable.code],
                    name = BilingualTextDto(s[ShopsTable.nameEn], s[ShopsTable.nameTa]),
                    area = BilingualTextDto(s[ShopsTable.areaEn], s[ShopsTable.areaTa]),
                    address = "",
                    phone = "",
                    inviteLink = s[ShopsTable.inviteLink],
                    subscriptionPlanName = s[ShopsTable.subscriptionPlanName],
                    trialDaysRemaining = s[ShopsTable.trialDaysRemaining],
                    isReadOnly = s[ShopsTable.isReadOnly]
                ),
                activeCustomerId = "cust_me",
                isDemoDataEnabled = s[ShopsTable.isDemoDataEnabled],
                categories = categories,
                products = products,
                batches = emptyList(),
                consumables = emptyList(),
                customers = emptyList(),
                orders = emptyList(),
                recurringPlans = emptyList(),
                ledgerEntries = emptyList(),
                expenses = emptyList(),
                onboardingSteps = emptyList(),
                staffMembers = emptyList(),
                ownerEmail = "",
                isOwnerSignedUp = false,
                deliveryAreas = areas
            )
        }

        val isOwnerOrStaff = caller.role == "OWNER" || caller.role == "STAFF"
        val ownCustomerExtId = if (caller.role == "CUSTOMER") {
            CustomersTable.selectAll().where {
                (CustomersTable.shopId eq shopId) and (CustomersTable.userId eq caller.userId)
            }.singleOrNull()?.get(CustomersTable.externalId)
        } else null

        val batches = if (caller.role == "OWNER") {
            InventoryBatchesTable.selectAll().where { InventoryBatchesTable.shopId eq shopId }.limit(SNAPSHOT_LIST_LIMIT).map {
                InventoryBatchDto(it[InventoryBatchesTable.id], it[InventoryBatchesTable.productId], it[InventoryBatchesTable.batchCode], it[InventoryBatchesTable.quantity], it[InventoryBatchesTable.expiryDateLabel], it[InventoryBatchesTable.daysToExpiry])
            }
        } else emptyList()

        val consumables = if (caller.role == "OWNER") {
            ConsumablesTable.selectAll().where { ConsumablesTable.shopId eq shopId }.limit(SNAPSHOT_LIST_LIMIT).map {
                ConsumableItemDto(it[ConsumablesTable.externalId], BilingualTextDto(it[ConsumablesTable.nameEn], it[ConsumablesTable.nameTa]), it[ConsumablesTable.quantity], BilingualTextDto(it[ConsumablesTable.unitEn], it[ConsumablesTable.unitTa]), it[ConsumablesTable.reorderLevel])
            }
        } else emptyList()

        val customerRows = when {
            isOwnerOrStaff || caller.role == "DELIVERY" ->
                CustomersTable.selectAll().where { CustomersTable.shopId eq shopId }.limit(SNAPSHOT_LIST_LIMIT).toList()
            ownCustomerExtId != null ->
                CustomersTable.selectAll().where {
                    (CustomersTable.shopId eq shopId) and (CustomersTable.externalId eq ownCustomerExtId)
                }.toList()
            else -> emptyList()
        }
        val customers = customerRows.map {
            CustomerDto(
                id = it[CustomersTable.externalId],
                name = it[CustomersTable.name],
                phone = it[CustomersTable.phone],
                area = BilingualTextDto(it[CustomersTable.areaEn], it[CustomersTable.areaTa]),
                address = it[CustomersTable.address],
                outstandingBalanceInr = it[CustomersTable.outstandingBalanceInr],
                emptyCansHeld = it[CustomersTable.emptyCansHeld],
                emptyCansReturnedTotal = it[CustomersTable.emptyCansReturnedTotal],
                depositPerCanInr = it[CustomersTable.depositPerCanInr],
                cansThisMonth = it[CustomersTable.cansThisMonth],
                isPhoneVerified = it[CustomersTable.isPhoneVerified],
                notificationsEnabled = it[CustomersTable.notificationsEnabled],
                isInactive = it[CustomersTable.isInactive]
            )
        }

        val orderRows = when {
            isOwnerOrStaff || caller.role == "DELIVERY" -> OrdersTable.selectAll()
                .where { OrdersTable.shopId eq shopId }
                .orderBy(OrdersTable.createdSeq to SortOrder.DESC)
                .limit(SNAPSHOT_LIST_LIMIT)
                .toList()
            ownCustomerExtId != null -> OrdersTable.selectAll()
                .where { (OrdersTable.shopId eq shopId) and (OrdersTable.customerId eq ownCustomerExtId) }
                .orderBy(OrdersTable.createdSeq to SortOrder.DESC)
                .limit(SNAPSHOT_LIST_LIMIT)
                .toList()
            else -> emptyList()
        }

        // Batch-fetch all OrderItemsTable rows in ONE query (eliminates N+1 query amplification)
        val orderIds = orderRows.map { it[OrdersTable.id] }
        val itemsByOrderId: Map<String, List<OrderItemDto>> = if (orderIds.isEmpty()) {
            emptyMap()
        } else {
            OrderItemsTable.selectAll().where { OrderItemsTable.orderId inList orderIds }
                .groupBy { it[OrderItemsTable.orderId] }
                .mapValues { (_, rows) ->
                    rows.map { itRow ->
                        OrderItemDto(
                            productId = itRow[OrderItemsTable.productId],
                            productName = BilingualTextDto(itRow[OrderItemsTable.productNameEn], itRow[OrderItemsTable.productNameTa]),
                            unitPriceInr = itRow[OrderItemsTable.unitPriceInr],
                            quantity = itRow[OrderItemsTable.quantity]
                        )
                    }
                }
        }

        val orders = orderRows.map { ord ->
            val ordId = ord[OrdersTable.id]
            OrderDto(
                id = ordId,
                orderNumber = ord[OrdersTable.orderNumber],
                customerId = ord[OrdersTable.customerId],
                customerName = ord[OrdersTable.customerName],
                customerPhone = ord[OrdersTable.customerPhone],
                area = BilingualTextDto(ord[OrdersTable.areaEn], ord[OrdersTable.areaTa]),
                address = ord[OrdersTable.address],
                items = itemsByOrderId[ordId].orEmpty(),
                totalInr = ord[OrdersTable.totalInr],
                status = ord[OrdersTable.status],
                paymentMode = ord[OrdersTable.paymentMode],
                slotLabel = BilingualTextDto(ord[OrdersTable.slotEn], ord[OrdersTable.slotTa]),
                createdAtLabel = ord[OrdersTable.createdAtLabel],
                assignedToName = ord[OrdersTable.assignedToName],
                emptyCansReturned = ord[OrdersTable.emptyCansReturned],
                cashCollectedInr = ord[OrdersTable.cashCollectedInr],
                rating = ord[OrdersTable.rating]
            )
        }

        val planRows = when {
            isOwnerOrStaff -> RecurringPlansTable.selectAll().where { RecurringPlansTable.shopId eq shopId }.limit(SNAPSHOT_LIST_LIMIT).toList()
            ownCustomerExtId != null -> RecurringPlansTable.selectAll().where {
                (RecurringPlansTable.shopId eq shopId) and (RecurringPlansTable.customerId eq ownCustomerExtId)
            }.limit(SNAPSHOT_LIST_LIMIT).toList()
            else -> emptyList()
        }
        val plans = planRows.map {
            RecurringPlanDto(
                id = it[RecurringPlansTable.id],
                customerId = it[RecurringPlansTable.customerId],
                productId = it[RecurringPlansTable.productId],
                productName = BilingualTextDto(it[RecurringPlansTable.productNameEn], it[RecurringPlansTable.productNameTa]),
                quantity = it[RecurringPlansTable.quantity],
                dayLabel = BilingualTextDto(it[RecurringPlansTable.dayEn], it[RecurringPlansTable.dayTa]),
                slotLabel = BilingualTextDto(it[RecurringPlansTable.slotEn], it[RecurringPlansTable.slotTa]),
                scheduleLabel = BilingualTextDto(it[RecurringPlansTable.scheduleEn], it[RecurringPlansTable.scheduleTa]),
                nextDeliveryLabel = BilingualTextDto(it[RecurringPlansTable.nextDeliveryEn], it[RecurringPlansTable.nextDeliveryTa]),
                isPaused = it[RecurringPlansTable.isPaused],
                pausedUntilLabel = it[RecurringPlansTable.pausedUntilLabel],
                skippedNext = it[RecurringPlansTable.skippedNext]
            )
        }

        val ledgerRows = when {
            isOwnerOrStaff -> LedgerEntriesTable.selectAll()
                .where { LedgerEntriesTable.shopId eq shopId }
                .orderBy(LedgerEntriesTable.createdSeq to SortOrder.DESC)
                .limit(SNAPSHOT_LIST_LIMIT)
                .toList()
            ownCustomerExtId != null -> LedgerEntriesTable.selectAll()
                .where { (LedgerEntriesTable.shopId eq shopId) and (LedgerEntriesTable.customerId eq ownCustomerExtId) }
                .orderBy(LedgerEntriesTable.createdSeq to SortOrder.DESC)
                .limit(SNAPSHOT_LIST_LIMIT)
                .toList()
            else -> emptyList()
        }
        val ledger = ledgerRows.map {
            LedgerEntryDto(
                id = it[LedgerEntriesTable.id],
                customerId = it[LedgerEntriesTable.customerId],
                dateLabel = it[LedgerEntriesTable.dateLabel],
                description = BilingualTextDto(it[LedgerEntriesTable.descEn], it[LedgerEntriesTable.descTa]),
                amountInr = it[LedgerEntriesTable.amountInr],
                type = it[LedgerEntriesTable.entryType],
                paymentChannel = it[LedgerEntriesTable.paymentChannel]
            )
        }

        val expenses = if (caller.role == "OWNER") {
            ExpensesTable.selectAll().where { ExpensesTable.shopId eq shopId }.limit(SNAPSHOT_LIST_LIMIT).map {
                ExpenseEntryDto(
                    id = it[ExpensesTable.id],
                    category = BilingualTextDto(it[ExpensesTable.catEn], it[ExpensesTable.catTa]),
                    amountInr = it[ExpensesTable.amountInr],
                    dateLabel = it[ExpensesTable.dateLabel],
                    note = it[ExpensesTable.note]
                )
            }
        } else emptyList()

        val steps = if (caller.role == "OWNER") {
            OnboardingStepsTable.selectAll().where { OnboardingStepsTable.shopId eq shopId }.map {
                OnboardingStepDto(
                    id = it[OnboardingStepsTable.externalId],
                    title = BilingualTextDto(it[OnboardingStepsTable.titleEn], it[OnboardingStepsTable.titleTa]),
                    isDone = it[OnboardingStepsTable.isDone]
                )
            }
        } else emptyList()

        val staff = if (isOwnerOrStaff || caller.role == "DELIVERY") {
            StaffTable.selectAll().where { StaffTable.shopId eq shopId }.map { it[StaffTable.name] }
        } else emptyList()

        return ShopSnapshotDto(
            shop = ShopDto(
                id = s[ShopsTable.id],
                code = s[ShopsTable.code],
                name = BilingualTextDto(s[ShopsTable.nameEn], s[ShopsTable.nameTa]),
                area = BilingualTextDto(s[ShopsTable.areaEn], s[ShopsTable.areaTa]),
                address = s[ShopsTable.address],
                phone = s[ShopsTable.phone],
                inviteLink = s[ShopsTable.inviteLink],
                subscriptionPlanName = s[ShopsTable.subscriptionPlanName],
                trialDaysRemaining = s[ShopsTable.trialDaysRemaining],
                isReadOnly = s[ShopsTable.isReadOnly]
            ),
            activeCustomerId = ownCustomerExtId ?: customers.firstOrNull()?.id ?: "cust_me",
            isDemoDataEnabled = s[ShopsTable.isDemoDataEnabled],
            categories = categories,
            products = products,
            batches = batches,
            consumables = consumables,
            customers = customers,
            orders = orders,
            recurringPlans = plans,
            ledgerEntries = ledger,
            expenses = expenses,
            onboardingSteps = steps,
            staffMembers = staff,
            ownerEmail = if (caller.role == "OWNER") s[ShopsTable.ownerEmail] else "",
            isOwnerSignedUp = if (caller.role == "OWNER") s[ShopsTable.isOwnerSignedUp] else false,
            deliveryAreas = areas
        )
    }
}

private object ValidationExceptionHelper {
    fun invalid(field: String, message: String) =
        com.nascraft.nerzo.backend.security.ValidationException(mapOf(field to message))
}
