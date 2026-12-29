package com.nascraft.nerzo.di

import android.content.Context
import com.nascraft.nerzo.data.local.NerzoDatabase
import com.nascraft.nerzo.data.model.AppLanguage
import com.nascraft.nerzo.data.remote.NerzoApiClient
import com.nascraft.nerzo.data.repository.NerzoRepository
import com.nascraft.nerzo.data.repository.PersistentNerzoRepository
import com.nascraft.nerzo.security.AndroidKeystoreCryptoManager
import com.nascraft.nerzo.security.BiometricStepUpManager
import com.nascraft.nerzo.security.EncryptedSecureTokenStore
import com.nascraft.nerzo.security.RazorpayBillingManager
import com.nascraft.nerzo.security.TokenStorage

class AppContainer(
    context: Context,
    initialLanguage: AppLanguage = AppLanguage.ENGLISH
) {
    private val cryptoManager = AndroidKeystoreCryptoManager(context)
    private val database = NerzoDatabase.getInstance(
        context = context,
        passphrase = cryptoManager.getOrCreateDbPassphrase {
            context.applicationContext.deleteDatabase(NerzoDatabase.DB_NAME)
        }
    )
    val tokenStore: TokenStorage = EncryptedSecureTokenStore(context)
    val biometricStepUpManager = BiometricStepUpManager()
    val apiClient = NerzoApiClient(tokenStore = tokenStore)
    val razorpayBillingManager = RazorpayBillingManager(apiClient = apiClient)

    val repository: NerzoRepository = PersistentNerzoRepository(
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
