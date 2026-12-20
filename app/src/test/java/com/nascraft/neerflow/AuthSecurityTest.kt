package com.nascraft.neerflow

import com.nascraft.neerflow.data.remote.SnapshotCodec
import com.nascraft.neerflow.data.remote.TokenPairDto
import com.nascraft.neerflow.security.TokenStorage
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryTokenStorage : TokenStorage {
    private var access: String? = null
    private var refresh: String? = null
    private var stepUp: String? = null
    private var stepUpExpMs: Long = 0L
    private var phone: String? = null
    private var role: String? = null

    override fun saveSession(accessJwt: String, refreshToken: String, phone: String, role: String) {
        this.access = accessJwt
        this.refresh = refreshToken
        this.phone = phone
        this.role = role
    }

    override fun saveStepUpToken(stepUpToken: String, expiresInSeconds: Long) {
        this.stepUp = stepUpToken
        this.stepUpExpMs = 1_000_000L + expiresInSeconds * 1000L
    }

    override fun getAccessToken(): String? = access
    override fun getRefreshToken(): String? = refresh
    override fun getStepUpToken(): String? = if (hasValidStepUp(1_000_000L)) stepUp else null
    override fun hasValidStepUp(nowMs: Long): Boolean = stepUp != null && nowMs < stepUpExpMs
    override fun getAuthenticatedPhone(): String? = phone
    override fun getAuthenticatedRole(): String? = if (access.isNullOrBlank()) null else role

    override fun clearAll() {
        access = null
        refresh = null
        stepUp = null
        stepUpExpMs = 0L
        phone = null
        role = null
    }
}

class AuthSecurityTest {

    @Test
    fun tokenStoreStepUpValidityWindowAndLogoutClearWork() {
        val store = InMemoryTokenStorage()
        store.saveSession("jwt.access", "ref.opaque", "+919840012345", "CUSTOMER")
        store.saveStepUpToken("jwt.stepup", expiresInSeconds = 300)

        assertTrue(store.hasValidStepUp(nowMs = 1_100_000L))
        assertFalse(store.hasValidStepUp(nowMs = 1_400_000L))
        assertEquals("+919840012345", store.getAuthenticatedPhone())

        store.clearAll()
        assertNull(store.getAccessToken())
        assertNull(store.getRefreshToken())
        assertFalse(store.hasValidStepUp(nowMs = 1_100_000L))
    }

    @Test
    fun authTokenPairDtoRoundTripSerializesCleanly() {
        val dto = TokenPairDto(
            accessToken = "header.payload.sig",
            refreshToken = "opaque-refresh-token",
            expiresInSeconds = 900,
            userId = "usr_123",
            role = "OWNER",
            shopId = "shop_nearflow"
        )
        val raw = SnapshotCodec.json.encodeToString(dto)
        val decoded = SnapshotCodec.json.decodeFromString<TokenPairDto>(raw)
        assertEquals(dto, decoded)
    }
}
