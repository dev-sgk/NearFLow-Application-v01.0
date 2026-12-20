package com.nascraft.neerflow.data.repository

import com.nascraft.neerflow.data.local.NearFlowLocalDao
import com.nascraft.neerflow.data.local.PendingMutationEntity
import com.nascraft.neerflow.data.local.SnapshotCacheEntity
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.Customer
import com.nascraft.neerflow.data.model.Order
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.OrderStatus
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.model.Product
import com.nascraft.neerflow.data.model.UserRole
import com.nascraft.neerflow.data.remote.AddBatchPayload
import com.nascraft.neerflow.data.remote.AddCustomerPayload
import com.nascraft.neerflow.data.remote.AddExpensePayload
import com.nascraft.neerflow.data.remote.AddStaffPayload
import com.nascraft.neerflow.data.remote.AdjustConsumablePayload
import com.nascraft.neerflow.data.remote.BilingualTextDto
import com.nascraft.neerflow.data.remote.DeliverOrderPayload
import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.remote.OrderItemDto
import com.nascraft.neerflow.data.remote.OwnerSignupPayload
import com.nascraft.neerflow.data.remote.PauseRecurringPayload
import com.nascraft.neerflow.data.remote.PlaceOrderPayload
import com.nascraft.neerflow.data.remote.RateOrderPayload
import com.nascraft.neerflow.data.remote.RecordPaymentPayload
import com.nascraft.neerflow.data.remote.SaveProductPayload
import com.nascraft.neerflow.data.remote.SaveRecurringPayload
import com.nascraft.neerflow.data.remote.SetReadOnlyPayload
import com.nascraft.neerflow.data.remote.SetupWizardPayload
import com.nascraft.neerflow.data.remote.ShopSnapshotCacheDto
import com.nascraft.neerflow.data.remote.SnapshotCodec
import com.nascraft.neerflow.data.remote.SnapshotCodec.toDomain
import com.nascraft.neerflow.data.remote.UpdateCustomerPayload
import com.nascraft.neerflow.data.remote.UpdateOrderStatusPayload
import com.nascraft.neerflow.data.remote.UpdateShopPayload
import com.nascraft.neerflow.data.remote.UpgradeSubscriptionPayload
import com.nascraft.neerflow.data.sample.SampleDataSeeder
import com.nascraft.neerflow.data.sample.SampleNeerFlowRepository
import com.nascraft.neerflow.security.CryptoCipher
import com.nascraft.neerflow.security.TokenStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.util.concurrent.atomic.AtomicLong

/**
 * Offline-first NeerFlowRepository backed by local Room SQLite persistence
 * and an outbox queue synced to the Ktor PostgreSQL backend.
 */
class PersistentNeerFlowRepository(
    private val dao: NearFlowLocalDao,
    private val apiClient: NearFlowApiClient,
    initialLanguage: AppLanguage = AppLanguage.ENGLISH,
    private val cryptoCipher: CryptoCipher? = null,
    private val tokenStore: TokenStorage? = null,
    private val onWipeSecrets: (() -> Unit)? = null
) : NeerFlowRepository {

    private val engine = SampleNeerFlowRepository(initialLanguage = initialLanguage, startWithDemoData = false)
    override val snapshot: StateFlow<ShopSnapshot> = engine.snapshot

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val syncEpoch = AtomicLong(0L)
    private val json = SnapshotCodec.json

    init {
        scope.launch {
            runCatching {
                val cached = dao.getSnapshotCache()
                if (cached != null) {
                    val plainJson = cryptoCipher?.decrypt(cached.snapshotJson) ?: cached.snapshotJson
                    val restored = SnapshotCodec.decode(plainJson)
                    engine.restoreSnapshot(restored)
                } else {
                    persistSnapshotLocally()
                }
            }
            flushOutbox()
            refreshFromServer()
        }
    }

    private fun shopCode(): String = snapshot.value.shop.code.ifBlank { "NEARFLOW" }

    private fun sealSnapshotJson(rawJson: String): String =
        cryptoCipher?.encrypt(rawJson) ?: rawJson

    private fun mergeServerSnapshot(dto: ShopSnapshotCacheDto) {
        val current = snapshot.value
        val hydrated = dto.toDomain(current.subscriptionPlans)
        val verifiedOwnerSession = tokenStore?.getAuthenticatedRole() == "OWNER"
        val resolvedRole = if (current.activeRole == UserRole.OWNER && verifiedOwnerSession) {
            UserRole.OWNER
        } else {
            UserRole.CUSTOMER
        }
        val resolvedCustomers = if (dto.customers.isEmpty() && current.shop.code.equals(dto.shop.code, ignoreCase = true)) {
            val localActive = current.customers.firstOrNull { it.id == current.activeCustomerId }
            if (localActive != null) {
                listOf(localActive.copy(id = hydrated.activeCustomerId))
            } else {
                hydrated.customers
            }
        } else {
            hydrated.customers
        }
        val resolvedShop = hydrated.shop.let { s ->
            // Preserve local shop phone/address when anonymous guest fetch redacts owner metadata
            if (s.address.isBlank() && s.phone.isBlank() && current.shop.code.equals(s.code, ignoreCase = true)) {
                s.copy(
                    address = current.shop.address,
                    phone = current.shop.phone
                )
            } else {
                s
            }
        }
        engine.restoreSnapshot(
            hydrated.copy(
                shop = resolvedShop,
                activeRole = resolvedRole,
                language = current.language,
                customers = resolvedCustomers,
                isDeliveryOfflineMode = current.isDeliveryOfflineMode,
                pendingOfflineDeliveries = current.pendingOfflineDeliveries,
                ownerEmail = hydrated.ownerEmail.ifBlank {
                    if (verifiedOwnerSession && current.shop.code.equals(dto.shop.code, ignoreCase = true)) current.ownerEmail else ""
                },
                isOwnerSignedUp = hydrated.isOwnerSignedUp ||
                    (verifiedOwnerSession && current.isOwnerSignedUp && current.shop.code.equals(dto.shop.code, ignoreCase = true))
            )
        )
    }

    override suspend fun refreshFromServer(shopCode: String?): Boolean {
        val capturedEpoch = syncEpoch.get()
        return syncMutex.withLock {
            if (capturedEpoch != syncEpoch.get()) return@withLock false
            if (runCatching { dao.getPendingMutations().isNotEmpty() }.getOrDefault(false)) {
                return@withLock false
            }
            val targetCode = shopCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() } ?: shopCode()
            val fetched = apiClient.fetchSnapshot(targetCode, snapshot.value.isDemoDataEnabled).getOrNull()
                ?: return@withLock false
            if (capturedEpoch != syncEpoch.get()) return@withLock false
            mergeServerSnapshot(fetched)
            runCatching { persistSnapshotLocally() }
            true
        }
    }

    private fun persistAndSync(method: String? = null, path: String? = null, bodyJson: String = "") {
        val currentJson = SnapshotCodec.encode(snapshot.value)
        val sealedJson = sealSnapshotJson(currentJson)
        val capturedEpoch = syncEpoch.get()
        val capturedPhone = tokenStore?.getAuthenticatedPhone().orEmpty()
        val capturedShop = shopCode()
        scope.launch {
            syncMutex.withLock {
                if (capturedEpoch != syncEpoch.get()) return@withLock
                runCatching {
                    dao.saveSnapshotCache(
                        SnapshotCacheEntity(
                            snapshotJson = sealedJson,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                    if (method != null && path != null) {
                        dao.enqueueMutation(
                            PendingMutationEntity(
                                method = method,
                                path = path,
                                bodyJson = bodyJson,
                                createdAtMs = System.currentTimeMillis(),
                                ownerPhone = capturedPhone,
                                shopCode = capturedShop
                            )
                        )
                    }
                }
            }
            if (method != null && capturedEpoch == syncEpoch.get()) {
                flushOutbox()
            }
        }
    }

    suspend fun flushOutbox() {
        val capturedEpoch = syncEpoch.get()
        syncMutex.withLock {
            if (capturedEpoch != syncEpoch.get()) return@withLock
            val pending = runCatching { dao.getPendingMutations() }.getOrDefault(emptyList())
            val activeShop = shopCode()
            val activePhone = tokenStore?.getAuthenticatedPhone().orEmpty()
            val validQueue = mutableListOf<PendingMutationEntity>()
            for (item in pending) {
                val crossShop = item.shopCode.isNotBlank() && item.shopCode != activeShop
                val crossPhone = item.ownerPhone.isNotBlank() && activePhone.isNotBlank() && item.ownerPhone != activePhone
                if (crossShop || crossPhone) {
                    runCatching { dao.deleteMutation(item.id) }
                } else {
                    validQueue += item
                }
            }
            var latestSnapshot: ShopSnapshotCacheDto? = null
            var queueBlocked = false
            for (item in validQueue) {
                if (capturedEpoch != syncEpoch.get()) break
                val outcome = apiClient.executeMutationWithResponse(item.method, item.path, item.bodyJson)
                when (outcome.status) {
                    NearFlowApiClient.SyncMutationStatus.SUCCEEDED -> {
                        runCatching { dao.deleteMutation(item.id) }
                        if (outcome.snapshotDto != null) {
                            latestSnapshot = outcome.snapshotDto
                        }
                    }
                    NearFlowApiClient.SyncMutationStatus.DROP_PERMANENT -> {
                        runCatching { dao.deleteMutation(item.id) }
                    }
                    NearFlowApiClient.SyncMutationStatus.RETRY_LATER -> {
                        // Preserve strict FIFO ordering if backend is temporarily unreachable
                        queueBlocked = true
                        break
                    }
                }
            }
            if (!queueBlocked && latestSnapshot != null && capturedEpoch == syncEpoch.get()) {
                mergeServerSnapshot(latestSnapshot)
                runCatching { persistSnapshotLocally() }
            }
        }
    }

    private suspend fun persistSnapshotLocally() {
        val currentJson = SnapshotCodec.encode(snapshot.value)
        dao.saveSnapshotCache(
            SnapshotCacheEntity(
                snapshotJson = sealSnapshotJson(currentJson),
                updatedAtMs = System.currentTimeMillis()
            )
        )
    }

    override suspend fun wipeLocalData() {
        syncEpoch.incrementAndGet()
        syncMutex.withLock {
            runCatching {
                dao.clearMutations()
                dao.deleteSnapshotCache()
                onWipeSecrets?.invoke()
            }
        }
        val lang = snapshot.value.language
        val role = snapshot.value.activeRole
        engine.restoreSnapshot(SampleDataSeeder.createFreshSnapshot(lang, role))
    }

    override fun setLanguage(language: AppLanguage) {
        engine.setLanguage(language)
        persistAndSync()
    }

    override fun setRole(role: UserRole) {
        engine.setRole(role)
        persistAndSync()
    }

    override fun setDemoDataEnabled(enabled: Boolean) {
        engine.setDemoDataEnabled(enabled)
        persistAndSync("GET", "/api/v1/shops/${shopCode()}/snapshot?demo=$enabled")
    }

    override fun placeOrder(
        customerId: String,
        items: List<OrderItem>,
        paymentMode: PaymentMode,
        slotEn: String,
        slotTa: String,
        deliveryAddress: String?
    ): Order {
        val placed = engine.placeOrder(customerId, items, paymentMode, slotEn, slotTa, deliveryAddress)
        val payload = PlaceOrderPayload(
            customerId = customerId,
            items = items.map {
                OrderItemDto(
                    productId = it.productId,
                    productName = BilingualTextDto(it.productName.en, it.productName.ta),
                    unitPriceInr = it.unitPriceInr,
                    quantity = it.quantity
                )
            },
            paymentMode = paymentMode.name,
            slotEn = slotEn,
            slotTa = slotTa,
            deliveryAddress = deliveryAddress
        )
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/orders", json.encodeToString(payload))
        return placed
    }

    override fun cancelOrder(orderId: String) {
        engine.cancelOrder(orderId)
        persistAndSync("POST", "/api/v1/orders/$orderId/cancel", "{}")
    }

    override fun rateOrder(orderId: String, rating: Int) {
        engine.rateOrder(orderId, rating)
        persistAndSync("POST", "/api/v1/orders/$orderId/rate", json.encodeToString(RateOrderPayload(rating)))
    }

    override fun createRecurringPlan(customerId: String, product: Product, quantity: Int) {
        engine.createRecurringPlan(customerId, product, quantity)
        val payload = SaveRecurringPayload(
            customerId = customerId,
            productId = product.id,
            quantity = quantity,
            dayEn = "Every Monday",
            dayTa = "திங்கள் தோறும்",
            slotEn = "Morning 7–9 AM",
            slotTa = "காலை 7–9 மணி"
        )
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/recurring", json.encodeToString(payload))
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
        engine.saveRecurringPlan(planId, customerId, product, quantity, dayEn, dayTa, slotEn, slotTa)
        val payload = SaveRecurringPayload(
            planId = planId,
            customerId = customerId,
            productId = product.id,
            quantity = quantity,
            dayEn = dayEn,
            dayTa = dayTa,
            slotEn = slotEn,
            slotTa = slotTa
        )
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/recurring", json.encodeToString(payload))
    }

    override fun skipNextRecurring(planId: String) {
        engine.skipNextRecurring(planId)
        persistAndSync("POST", "/api/v1/recurring/$planId/skip", "{}")
    }

    override fun pauseRecurringForDays(planId: String, days: Int?) {
        engine.pauseRecurringForDays(planId, days)
        persistAndSync("POST", "/api/v1/recurring/$planId/pause", json.encodeToString(PauseRecurringPayload(days)))
    }

    override fun cancelRecurringPlan(planId: String) {
        engine.cancelRecurringPlan(planId)
        persistAndSync("DELETE", "/api/v1/recurring/$planId")
    }

    override fun updateCustomerProfile(
        customerId: String,
        name: String,
        phone: String,
        address: String,
        isPhoneVerified: Boolean?
    ) {
        engine.updateCustomerProfile(customerId, name, phone, address, isPhoneVerified)
        val payload = UpdateCustomerPayload(name, phone, address, isPhoneVerified = isPhoneVerified)
        persistAndSync("PUT", "/api/v1/shops/${shopCode()}/customers/$customerId", json.encodeToString(payload))
    }

    override fun setCustomerNotifications(customerId: String, enabled: Boolean) {
        engine.setCustomerNotifications(customerId, enabled)
        val cust = snapshot.value.customers.firstOrNull { it.id == customerId }
        val payload = UpdateCustomerPayload(
            name = cust?.name.orEmpty(),
            phone = cust?.phone.orEmpty(),
            address = cust?.address.orEmpty(),
            notificationsEnabled = enabled
        )
        persistAndSync("PUT", "/api/v1/shops/${shopCode()}/customers/$customerId", json.encodeToString(payload))
    }

    override fun connectToShopByCode(shopCode: String) {
        engine.connectToShopByCode(shopCode)
        persistAndSync("GET", "/api/v1/shops/${shopCode.trim().uppercase()}/snapshot")
    }

    override fun updateOrderStatus(orderId: String, status: OrderStatus, assignedTo: String?) {
        engine.updateOrderStatus(orderId, status, assignedTo)
        val payload = UpdateOrderStatusPayload(status.name, assignedTo)
        persistAndSync("PATCH", "/api/v1/orders/$orderId/status", json.encodeToString(payload))
    }

    override fun markDelivered(orderId: String, emptyCansReturned: Int, cashCollectedInr: Int) {
        engine.markDelivered(orderId, emptyCansReturned, cashCollectedInr)
        val payload = DeliverOrderPayload(emptyCansReturned, cashCollectedInr)
        persistAndSync("POST", "/api/v1/orders/$orderId/deliver", json.encodeToString(payload))
    }

    override fun toggleRecurringPause(planId: String) {
        engine.toggleRecurringPause(planId)
        val isPaused = snapshot.value.recurringPlans.firstOrNull { it.id == planId }?.isPaused ?: false
        val days = if (isPaused) 7 else null
        persistAndSync("POST", "/api/v1/recurring/$planId/pause", json.encodeToString(PauseRecurringPayload(days)))
    }

    override fun recordCustomerPayment(customerId: String, amountInr: Int, channel: String) {
        engine.recordCustomerPayment(customerId, amountInr, channel)
        val payload = RecordPaymentPayload(amountInr, channel)
        persistAndSync(
            "POST",
            "/api/v1/shops/${shopCode()}/customers/$customerId/payments",
            json.encodeToString(payload)
        )
    }

    override fun setReadOnlyMode(readOnly: Boolean) {
        engine.setReadOnlyMode(readOnly)
        persistAndSync(
            "POST",
            "/api/v1/shops/${shopCode()}/read-only",
            json.encodeToString(SetReadOnlyPayload(readOnly))
        )
    }

    override fun setDeliveryOfflineMode(offline: Boolean) {
        engine.setDeliveryOfflineMode(offline)
        persistAndSync()
    }

    override fun completeDelivery(orderId: String, emptyCansReturned: Int, cashCollectedInr: Int) {
        val wasOffline = snapshot.value.isDeliveryOfflineMode
        engine.completeDelivery(orderId, emptyCansReturned, cashCollectedInr)
        if (wasOffline) {
            persistAndSync()
        } else {
            val payload = DeliverOrderPayload(emptyCansReturned, cashCollectedInr)
            persistAndSync("POST", "/api/v1/orders/$orderId/deliver", json.encodeToString(payload))
        }
    }

    override fun syncOfflineDeliveries() {
        val pending = snapshot.value.pendingOfflineDeliveries
        engine.syncOfflineDeliveries()
        pending.forEach { action ->
            val payload = DeliverOrderPayload(action.emptyCansReturned, action.cashCollectedInr)
            persistAndSync("POST", "/api/v1/orders/${action.orderId}/deliver", json.encodeToString(payload))
        }
        if (pending.isEmpty()) {
            persistAndSync()
        }
    }

    override fun addCustomer(
        name: String,
        phone: String,
        areaEn: String,
        address: String,
        initialEmptyCans: Int
    ): Customer {
        val created = engine.addCustomer(name, phone, areaEn, address, initialEmptyCans)
        val payload = AddCustomerPayload(name, phone, areaEn, address, initialEmptyCans)
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/customers", json.encodeToString(payload))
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
        engine.saveProduct(productId, categoryId, nameEn, nameTa, unitEn, unitTa, priceInr, stockCount, reorderLevel, isAvailable)
        val payload = SaveProductPayload(
            productId, categoryId, nameEn, nameTa, unitEn, unitTa, priceInr, stockCount, reorderLevel, isAvailable
        )
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/products", json.encodeToString(payload))
    }

    override fun addInventoryBatch(
        productId: String,
        batchCode: String,
        quantity: Int,
        expiryDateLabel: String,
        daysToExpiry: Int
    ) {
        engine.addInventoryBatch(productId, batchCode, quantity, expiryDateLabel, daysToExpiry)
        val payload = AddBatchPayload(productId, batchCode, quantity, expiryDateLabel, daysToExpiry)
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/batches", json.encodeToString(payload))
    }

    override fun adjustConsumable(consumableId: String, delta: Int) {
        engine.adjustConsumable(consumableId, delta)
        persistAndSync(
            "POST",
            "/api/v1/shops/${shopCode()}/consumables/$consumableId/adjust",
            json.encodeToString(AdjustConsumablePayload(delta))
        )
    }

    override fun addExpense(categoryEn: String, categoryTa: String, amountInr: Int, note: String) {
        engine.addExpense(categoryEn, categoryTa, amountInr, note)
        val payload = AddExpensePayload(categoryEn, categoryTa, amountInr, note)
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/expenses", json.encodeToString(payload))
    }

    override fun addStaffMember(name: String) {
        engine.addStaffMember(name)
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/staff", json.encodeToString(AddStaffPayload(name)))
    }

    override fun updateShopDetails(
        nameEn: String,
        nameTa: String,
        areaEn: String,
        areaTa: String,
        address: String,
        phone: String
    ) {
        engine.updateShopDetails(nameEn, nameTa, areaEn, areaTa, address, phone)
        val payload = UpdateShopPayload(nameEn, nameTa, areaEn, areaTa, address, phone)
        persistAndSync("PUT", "/api/v1/shops/${shopCode()}", json.encodeToString(payload))
    }

    override fun signUpOwner(email: String) {
        engine.signUpOwner(email)
        persistAndSync(
            "POST",
            "/api/v1/shops/${shopCode()}/onboarding/signup",
            json.encodeToString(OwnerSignupPayload(email))
        )
    }

    override fun setupShopWizard(
        nameEn: String,
        nameTa: String,
        areasCsv: String,
        address: String,
        phone: String
    ) {
        engine.setupShopWizard(nameEn, nameTa, areasCsv, address, phone)
        val payload = SetupWizardPayload(nameEn, nameTa, areasCsv, address, phone)
        persistAndSync("POST", "/api/v1/shops/${shopCode()}/onboarding/wizard", json.encodeToString(payload))
    }

    override fun upgradeSubscription(planId: String, isAnnual: Boolean) {
        engine.upgradeSubscription(planId, isAnnual)
        persistAndSync(
            "POST",
            "/api/v1/shops/${shopCode()}/subscription/upgrade",
            json.encodeToString(UpgradeSubscriptionPayload(planId, isAnnual))
        )
    }

    override fun toggleOnboardingStep(stepId: String) {
        engine.toggleOnboardingStep(stepId)
        persistAndSync()
    }
}
