package com.nascraft.neerflow

import com.nascraft.neerflow.data.local.NearFlowLocalDao
import com.nascraft.neerflow.data.local.PendingMutationEntity
import com.nascraft.neerflow.data.local.SnapshotCacheEntity
import com.nascraft.neerflow.data.model.OrderItem
import com.nascraft.neerflow.data.model.PaymentMode
import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.remote.TlsNetworkHardening
import com.nascraft.neerflow.data.repository.PersistentNeerFlowRepository
import com.nascraft.neerflow.security.AesGcmCodec
import com.nascraft.neerflow.security.CryptoCipher
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private class FakeAesGcmCipher : CryptoCipher {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    override fun encrypt(plainText: String): String = AesGcmCodec.encryptWithKey(key, plainText)
    override fun decrypt(cipherPayload: String): String = AesGcmCodec.decryptWithKey(key, cipherPayload)
}

private class FakeCryptoDao : NearFlowLocalDao {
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
        mutations += mutation.copy(id = assigned)
        return assigned
    }

    override suspend fun deleteMutation(id: Long) {
        mutations.removeAll { it.id == id }
    }

    override suspend fun clearMutations() {
        mutations.clear()
    }
}

class DataProtectionTest {

    @Test
    fun aesGcmEncryptionUsesUniqueIvAndDetectsTampering() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val piiAddress = "Flat 4C, Gandhi Salai, Anna Nagar East, Chennai"

        val c1 = AesGcmCodec.encryptWithKey(key, piiAddress)
        val c2 = AesGcmCodec.encryptWithKey(key, piiAddress)

        assertTrue(c1.startsWith("v1:"))
        assertNotEquals(c1, c2) // Fresh random 12-byte IV each encryption
        assertEquals(piiAddress, AesGcmCodec.decryptWithKey(key, c1))
        assertEquals(piiAddress, AesGcmCodec.decryptWithKey(key, c2))

        // Flip last character inside GCM payload -> must reject with GeneralSecurityException
        val chars = c1.toCharArray()
        chars[chars.lastIndex] = if (chars.last() == 'A') 'B' else 'A'
        val tampered = String(chars)
        var rejected = false
        try {
            AesGcmCodec.decryptWithKey(key, tampered)
        } catch (_: GeneralSecurityException) {
            rejected = true
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test
    fun encryptedCacheHidesPiiAndLogoutWipesAllLocalData() = runBlocking {
        val dao = FakeCryptoDao()
        val cipher = FakeAesGcmCipher()
        var wipedSecrets = false

        val repo = PersistentNeerFlowRepository(
            dao = dao,
            apiClient = NearFlowApiClient(baseUrl = "http://127.0.0.1:59999"),
            cryptoCipher = cipher,
            onWipeSecrets = { wipedSecrets = true }
        )

        val secretAddress = "99 Secret Jubilee Hill"
        val secretPhone = "9876543210"
        repo.updateCustomerProfile(
            customerId = repo.snapshot.value.activeCustomerId,
            name = "Arjun",
            phone = secretPhone,
            address = secretAddress,
            isPhoneVerified = true
        )
        val prod = repo.snapshot.value.products.first { it.id == "prod_20l_can" }
        repo.placeOrder(
            customerId = repo.snapshot.value.activeCustomerId,
            items = listOf(OrderItem(prod.id, prod.name, prod.priceInr, 2)),
            paymentMode = PaymentMode.MONTH_END_CREDIT,
            slotEn = "Morning 7–9 AM",
            slotTa = "காலை 7–9 மணி",
            deliveryAddress = secretAddress
        )

        delay(250)

        val storedCipher = dao.cache!!.snapshotJson
        assertTrue(storedCipher.startsWith("v1:"))
        assertFalse(storedCipher.contains(secretAddress))
        assertFalse(storedCipher.contains(secretPhone))
        assertTrue(dao.mutations.isNotEmpty())

        // Logout -> full local wipe
        repo.wipeLocalData()
        assertTrue(wipedSecrets)
        assertNull(dao.cache)
        assertTrue(dao.mutations.isEmpty())
        assertTrue(repo.snapshot.value.orders.isEmpty())
        assertEquals("", repo.snapshot.value.customers.first().name)
    }

    @Test
    fun tlsPinningAppliesToHttpsProdAndNotLocalHttpDev() {
        val httpsClient = TlsNetworkHardening.buildOkHttpClient(
            baseUrl = "https://api.nearflow.app",
            host = "api.nearflow.app",
            primaryPin = "sha256/AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=",
            backupPin = "sha256/BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB="
        )
        val prodPins = httpsClient.certificatePinner.findMatchingPins("api.nearflow.app")
        assertEquals(2, prodPins.size)
        assertEquals(1, httpsClient.connectionSpecs.size)
        assertTrue(httpsClient.connectionSpecs.first().isTls)
        assertTrue(
            okhttp3.TlsVersion.TLS_1_3 in httpsClient.connectionSpecs.first().tlsVersions.orEmpty()
        )

        val localClient = TlsNetworkHardening.buildOkHttpClient(baseUrl = "http://10.0.2.2:8080")
        assertTrue(localClient.connectionSpecs.any { !it.isTls })
    }
}
