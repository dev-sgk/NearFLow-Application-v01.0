package com.nascraft.neerflow.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

interface TokenStorage {
    fun saveSession(accessJwt: String, refreshToken: String, phone: String, role: String)
    fun saveStepUpToken(stepUpToken: String, expiresInSeconds: Long)
    fun getAccessToken(): String?
    fun getRefreshToken(): String?
    fun getStepUpToken(): String?
    fun hasValidStepUp(nowMs: Long = System.currentTimeMillis()): Boolean
    fun getAuthenticatedPhone(): String?
    fun getAuthenticatedRole(): String?
    fun clearAll()
}

@Suppress("DEPRECATION")
class EncryptedSecureTokenStore(context: Context) : TokenStorage {

    private val masterKey = MasterKey.Builder(context.applicationContext)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        context.applicationContext,
        "nearflow_secure_tokens",
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    override fun saveSession(accessJwt: String, refreshToken: String, phone: String, role: String) {
        prefs.edit()
            .putString(KEY_ACCESS_JWT, accessJwt)
            .putString(KEY_REFRESH_TOKEN, refreshToken)
            .putString(KEY_PHONE, phone)
            .putString(KEY_ROLE, role)
            .apply()
    }

    override fun saveStepUpToken(stepUpToken: String, expiresInSeconds: Long) {
        val expiresAt = System.currentTimeMillis() + (expiresInSeconds * 1000L)
        prefs.edit()
            .putString(KEY_STEP_UP_JWT, stepUpToken)
            .putLong(KEY_STEP_UP_EXP_MS, expiresAt)
            .apply()
    }

    override fun getAccessToken(): String? = prefs.getString(KEY_ACCESS_JWT, null)

    override fun getRefreshToken(): String? = prefs.getString(KEY_REFRESH_TOKEN, null)

    override fun getStepUpToken(): String? =
        if (hasValidStepUp()) prefs.getString(KEY_STEP_UP_JWT, null) else null

    override fun hasValidStepUp(nowMs: Long): Boolean {
        val token = prefs.getString(KEY_STEP_UP_JWT, null) ?: return false
        val expMs = prefs.getLong(KEY_STEP_UP_EXP_MS, 0L)
        return token.isNotBlank() && nowMs < expMs
    }

    override fun getAuthenticatedPhone(): String? = prefs.getString(KEY_PHONE, null)

    override fun getAuthenticatedRole(): String? =
        if (getAccessToken().isNullOrBlank()) null else prefs.getString(KEY_ROLE, null)

    override fun clearAll() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_ACCESS_JWT = "access_jwt"
        const val KEY_REFRESH_TOKEN = "refresh_token"
        const val KEY_STEP_UP_JWT = "step_up_jwt"
        const val KEY_STEP_UP_EXP_MS = "step_up_exp_ms"
        const val KEY_PHONE = "auth_phone"
        const val KEY_ROLE = "auth_role"
    }
}
