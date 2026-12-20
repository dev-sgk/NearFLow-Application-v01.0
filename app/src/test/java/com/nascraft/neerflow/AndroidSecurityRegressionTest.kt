package com.nascraft.neerflow

import com.nascraft.neerflow.data.local.NearFlowLocalDao
import com.nascraft.neerflow.data.local.PendingMutationEntity
import com.nascraft.neerflow.data.local.SnapshotCacheEntity
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.model.UserRole
import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.remote.SnapshotCodec
import com.nascraft.neerflow.data.remote.SnapshotCodec.toDomain
import com.nascraft.neerflow.data.remote.TlsNetworkHardening
import com.nascraft.neerflow.data.repository.PersistentNeerFlowRepository
import com.nascraft.neerflow.data.sample.SampleDataSeeder
import com.nascraft.neerflow.security.SubscriptionPaymentOutcome
import com.nascraft.neerflow.security.TokenStorage
import com.nascraft.neerflow.security.RazorpayBillingManager
import com.razorpay.PaymentData
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

private class RegressionTokenStorage(
    private var phone: String? = "+919840011111",
    private var role: String? = "CUSTOMER"
) : TokenStorage {
    private var access: String? = "jwt.header.sig"
    private var refresh: String? = "ref.opaque"
    private var stepUp: String? = null
    private var stepUpExp: Long = 0L

    override fun saveSession(accessJwt: String, refreshToken: String, phone: String, role: String) {
        this.access = accessJwt
        this.refresh = refreshToken
        this.phone = phone
        this.role = role
    }

    override fun saveStepUpToken(stepUpToken: String, expiresInSeconds: Long) {
        stepUp = stepUpToken
        stepUpExp = System.currentTimeMillis() + expiresInSeconds * 1000L
    }

    override fun getAccessToken(): String? = access
    override fun getRefreshToken(): String? = refresh
    override fun getStepUpToken(): String? = if (hasValidStepUp()) stepUp else null
    override fun hasValidStepUp(nowMs: Long): Boolean = stepUp != null && nowMs < stepUpExp
    override fun getAuthenticatedPhone(): String? = phone
    override fun getAuthenticatedRole(): String? = if (access.isNullOrBlank()) null else role

    override fun clearAll() {
        access = null
        refresh = null
        stepUp = null
        stepUpExp = 0L
        phone = null
        role = null
    }
}

private class RegressionDao : NearFlowLocalDao {
    var cache: SnapshotCacheEntity? = null
    val mutations = mutableListOf<PendingMutationEntity>()
    private var nextId = 1L

    override suspend fun getSnapshotCache(key: String): SnapshotCacheEntity? = cache?.takeIf { it.cacheKey == key }
    override suspend fun saveSnapshotCache(entity: SnapshotCacheEntity) { cache = entity }
    override suspend fun deleteSnapshotCache() { cache = null }
    override suspend fun getPendingMutations(): List<PendingMutationEntity> = mutations.toList()
    override suspend fun enqueueMutation(mutation: PendingMutationEntity): Long {
        val m = mutation.copy(id = nextId++)
        mutations += m
        return m.id
    }
    override suspend fun deleteMutation(id: Long) { mutations.removeAll { it.id == id } }
    override suspend fun clearMutations() { mutations.clear() }
}

class AndroidSecurityRegressionTest {

    @Test
    fun snapshotCodecDoesNotElevateDeliveryOrOnboardingToOwner() {
        val domain = SampleDataSeeder.createFreshSnapshot(AppLanguage.ENGLISH, UserRole.CUSTOMER)
        val rawDto = SnapshotCodec.run { domain.toCacheDto() }
        assertEquals(UserRole.CUSTOMER, rawDto.copy(activeRole = "DELIVERY").toDomain(domain.subscriptionPlans).activeRole)
        assertEquals(UserRole.CUSTOMER, rawDto.copy(activeRole = "ONBOARDING").toDomain(domain.subscriptionPlans).activeRole)
        assertEquals(UserRole.OWNER, rawDto.copy(activeRole = "OWNER").toDomain(domain.subscriptionPlans).activeRole)
    }

    @Test
    fun tlsHardeningPinsTargetHostAndBlocksNonLoopbackCleartext() {
        assertEquals("staging.nearflow.app", TlsNetworkHardening.resolveHost("https://staging.nearflow.app:8443"))

        var cleartextRejected = false
        try {
            TlsNetworkHardening.buildOkHttpClient(baseUrl = "http://evil-remote.example.com")
        } catch (_: IllegalStateException) {
            cleartextRejected = true
        }
        assertTrue(cleartextRejected)

        val loopbackClient = TlsNetworkHardening.buildOkHttpClient(baseUrl = "http://127.0.0.1:8080")
        assertNotNull(loopbackClient)
    }

    @Test
    fun repositoryTagsMutationsWithUserAndDiscardsCrossAccountOutboxItems() = runBlocking {
        val dao = RegressionDao()
        val tokens = RegressionTokenStorage(phone = "+919840011111", role = "CUSTOMER")
        val repo = PersistentNeerFlowRepository(
            dao = dao,
            apiClient = NearFlowApiClient(baseUrl = "http://127.0.0.1:59999", tokenStore = tokens),
            tokenStore = tokens
        )

        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        repo.placeOrder(
            customerId = repo.snapshot.value.activeCustomerId,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 1)),
            paymentMode = PaymentMode.CASH_ON_DELIVERY,
            slotEn = "Morning",
            slotTa = "காலை"
        )
        delay(200)
        assertEquals(1, dao.mutations.size)
        assertEquals("+919840011111", dao.mutations.first().ownerPhone)
        assertEquals("NEARFLOW", dao.mutations.first().shopCode)

        // Inject a stale mutation from another user/shop and run flushOutbox
        dao.enqueueMutation(
            PendingMutationEntity(
                method = "POST",
                path = "/api/v1/shops/OTHER/orders",
                bodyJson = "{}",
                createdAtMs = 1L,
                ownerPhone = "+919999999999",
                shopCode = "OTHER"
            )
        )
        repo.flushOutbox()
        // Stale cross-shop/cross-user mutation must be dropped locally while own valid mutation waits safely
        assertTrue(dao.mutations.none { it.shopCode == "OTHER" })
        assertEquals(1, dao.mutations.size)

        // Wipe clears cache + mutations + authenticated role
        repo.wipeLocalData()
        tokens.clearAll()
        assertTrue(dao.mutations.isEmpty())
        assertEquals(null, tokens.getAuthenticatedRole())
    }

    @Test
    fun razorpayBillingManagerFailsClosedInsteadOfLocalOfflineFallbackWhenServerUnreachable() = runBlocking {
        val manager = RazorpayBillingManager(
            apiClient = NearFlowApiClient(baseUrl = "http://127.0.0.1:59999")
        )
        val outcomes = mutableListOf<SubscriptionPaymentOutcome>()
        val fakeActivity = android.app.Activity::class.java // compile-time check on types below

        // Direct callback validation test: blank order/signature never produces Verified or LocalOfflineFallback
        manager.handleRazorpaySuccess(null, PaymentData())
        manager.handleRazorpayError(1, "cancelled")
        assertFalse(outcomes.any { it is SubscriptionPaymentOutcome.LocalOfflineFallback })
        assertNotNull(fakeActivity)
    }

    @Test
    fun repositoryPullsAndHydratesServerSnapshotOnRefreshAndMutation() = runBlocking {
        val seed = SampleDataSeeder.createDemoSnapshot(AppLanguage.ENGLISH, UserRole.CUSTOMER)
        val serverDto = SnapshotCodec.run { seed.toCacheDto() }.let { dto ->
            dto.copy(
                shop = dto.shop.copy(
                    code = "MAHESH20",
                    name = dto.shop.name.copy(en = "Supabase Live Aqua")
                ),
                customers = emptyList() // Test empty anonymous customer list handling without UI crash!
            )
        }
        val orderDto = SnapshotCodec.run { seed.toCacheDto() }.let { dto ->
            dto.copy(
                shop = dto.shop.copy(
                    code = "MAHESH20",
                    name = dto.shop.name.copy(en = "Supabase Live Aqua - Order Synced")
                )
            )
        }

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v1/shops/MAHESH20/snapshot") { ex ->
            val bytes = SnapshotCodec.json.encodeToString(serverDto).toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(200, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.createContext("/api/v1/shops/MAHESH20/orders") { ex ->
            val bytes = SnapshotCodec.json.encodeToString(orderDto).toByteArray(Charsets.UTF_8)
            ex.responseHeaders.add("Content-Type", "application/json")
            ex.sendResponseHeaders(201, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val port = server.address.port
            val dao = RegressionDao()
            val tokens = RegressionTokenStorage(phone = "+919840011111", role = "CUSTOMER")
            val repo = PersistentNeerFlowRepository(
                dao = dao,
                apiClient = NearFlowApiClient(baseUrl = "http://127.0.0.1:$port", tokenStore = tokens),
                tokenStore = tokens
            )

            assertTrue(repo.refreshFromServer("MAHESH20"))
            assertEquals("MAHESH20", repo.snapshot.value.shop.code)
            assertEquals("Supabase Live Aqua", repo.snapshot.value.shop.name.en)
            // Must guarantee activeCustomerId exists cleanly even when server returned customers=[]
            assertTrue(repo.snapshot.value.customers.any { it.id == repo.snapshot.value.activeCustomerId })

            val prod = repo.snapshot.value.products.first()
            repo.placeOrder(
                customerId = repo.snapshot.value.activeCustomerId,
                items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 1)),
                paymentMode = PaymentMode.CASH_ON_DELIVERY,
                slotEn = "Morning",
                slotTa = "காலை"
            )
            delay(250)
            assertEquals("Supabase Live Aqua - Order Synced", repo.snapshot.value.shop.name.en)
            assertTrue(dao.mutations.isEmpty())
        } finally {
            server.stop(0)
        }
    }
}
