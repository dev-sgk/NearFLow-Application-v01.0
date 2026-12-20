package com.nascraft.neerflow

import com.nascraft.neerflow.data.local.NearFlowLocalDao
import com.nascraft.neerflow.data.local.PendingMutationEntity
import com.nascraft.neerflow.data.local.SnapshotCacheEntity
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.remote.SnapshotCodec
import com.nascraft.neerflow.data.repository.PersistentNeerFlowRepository
import com.nascraft.neerflow.data.sample.SampleNeerFlowRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryLocalDao : NearFlowLocalDao {
    var cache: SnapshotCacheEntity? = null
    val mutations = mutableListOf<PendingMutationEntity>()
    private var nextId = 1L

    override suspend fun getSnapshotCache(key: String): SnapshotCacheEntity? =
        cache?.takeIf { it.cacheKey == key }

    override suspend fun saveSnapshotCache(entity: SnapshotCacheEntity) {
        cache = entity
    }

    override suspend fun deleteSnapshotCache() {
        cache = null
    }

    override suspend fun getPendingMutations(): List<PendingMutationEntity> = mutations.toList()

    override suspend fun enqueueMutation(mutation: PendingMutationEntity): Long {
        val assigned = nextId++
        mutations.add(mutation.copy(id = assigned))
        return assigned
    }

    override suspend fun deleteMutation(id: Long) {
        mutations.removeAll { it.id == id }
    }

    override suspend fun clearMutations() {
        mutations.clear()
    }
}

class PersistentSyncTest {

    @Test
    fun snapshotCodecPreservesFullStateAcrossSerialization() {
        val repo = SampleNeerFlowRepository(AppLanguage.TAMIL)
        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        val custId = repo.snapshot.value.activeCustomerId

        repo.signUpOwner("owner@nearflow.app")
        repo.setupShopWizard("Kaveri Aqua", "காவேரி", "Adyar, Thiruvanmiyur", "5 Besant Rd", "9840011223")
        val order = repo.placeOrder(
            customerId = custId,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 2)),
            paymentMode = PaymentMode.MONTH_END_CREDIT,
            slotEn = "Morning 7–9 AM",
            slotTa = "காலை 7–9 மணி",
            deliveryAddress = "5 Besant Rd"
        )
        repo.markDelivered(order.id, emptyCansReturned = 1, cashCollectedInr = 0)
        repo.addExpense("Fuel", "பெட்ரோல்", 300, "Morning trip")

        val encoded = SnapshotCodec.encode(repo.snapshot.value)
        val decoded = SnapshotCodec.decode(encoded)

        assertEquals(AppLanguage.TAMIL, decoded.language)
        assertEquals("Kaveri Aqua", decoded.shop.name.en)
        assertEquals(listOf("Adyar", "Thiruvanmiyur"), decoded.deliveryAreas)
        assertEquals(1, decoded.orders.size)
        assertEquals(80, decoded.customers.first().outstandingBalanceInr)
        assertEquals(1, decoded.customers.first().emptyCansHeld)
        assertEquals(1, decoded.expenses.size)
    }

    @Test
    fun persistentRepositoryCachesLocallyAndQueuesOfflineMutations() = runBlocking {
        val dao = InMemoryLocalDao()
        val apiClient = NearFlowApiClient(baseUrl = "http://127.0.0.1:59999") // unreachable port -> stays queued
        val repo = PersistentNeerFlowRepository(dao = dao, apiClient = apiClient)

        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        repo.placeOrder(
            customerId = repo.snapshot.value.activeCustomerId,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 3)),
            paymentMode = PaymentMode.CASH_ON_DELIVERY,
            slotEn = "Evening 5–7 PM",
            slotTa = "மாலை 5–7 மணி"
        )

        // Wait briefly for IO coroutine to persist to fake Room DAO
        delay(250)

        assertTrue(dao.cache != null)
        assertEquals(1, dao.mutations.size)
        assertEquals("POST", dao.mutations.first().method)
        assertTrue(dao.mutations.first().path.endsWith("/orders"))

        val restored = SnapshotCodec.decode(dao.cache!!.snapshotJson)
        assertEquals(1, restored.orders.size)
        assertEquals(120, restored.orders.first().totalInr)
    }
}
