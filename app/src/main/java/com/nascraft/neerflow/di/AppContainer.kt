package com.nascraft.neerflow.di

import android.content.Context
import com.nascraft.neerflow.data.local.NearFlowDatabase
import com.nascraft.neerflow.data.model.AppLanguage
import com.nascraft.neerflow.data.remote.NearFlowApiClient
import com.nascraft.neerflow.data.repository.NeerFlowRepository
import com.nascraft.neerflow.data.repository.PersistentNeerFlowRepository
import com.nascraft.neerflow.security.AndroidKeystoreCryptoManager
import com.nascraft.neerflow.security.BiometricStepUpManager
import com.nascraft.neerflow.security.EncryptedSecureTokenStore
import com.nascraft.neerflow.security.RazorpayBillingManager
import com.nascraft.neerflow.security.TokenStorage

class AppContainer(
    context: Context,
    initialLanguage: AppLanguage = AppLanguage.ENGLISH
) {
    private val cryptoManager = AndroidKeystoreCryptoManager(context)
    private val database = NearFlowDatabase.getInstance(
        context = context,
        passphrase = cryptoManager.getOrCreateDbPassphrase {
            context.applicationContext.deleteDatabase(NearFlowDatabase.DB_NAME)
        }
    )
    val tokenStore: TokenStorage = EncryptedSecureTokenStore(context)
    val biometricStepUpManager = BiometricStepUpManager()
    val apiClient = NearFlowApiClient(tokenStore = tokenStore)
    val razorpayBillingManager = RazorpayBillingManager(apiClient = apiClient)

    val repository: NeerFlowRepository = PersistentNeerFlowRepository(
        dao = database.localDao(),
        apiClient = apiClient,
        initialLanguage = initialLanguage,
        cryptoCipher = cryptoManager,
        tokenStore = tokenStore,
        onWipeSecrets = {
            tokenStore.clearAll()
            cryptoManager.wipeCryptoState()
            database.clearAllTables()
        }
    )
}
