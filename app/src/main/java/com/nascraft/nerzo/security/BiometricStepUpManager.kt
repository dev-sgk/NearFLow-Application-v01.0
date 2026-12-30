package com.nascraft.nerzo.security

import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed class BiometricStepUpResult {
    data object Authenticated : BiometricStepUpResult()
    data object Unavailable : BiometricStepUpResult()
    data class CancelledOrFailed(val reason: String) : BiometricStepUpResult()
}

class BiometricStepUpManager {

    private fun supportedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BIOMETRIC_STRONG or DEVICE_CREDENTIAL
        } else {
            BIOMETRIC_STRONG
        }

    fun canAuthenticate(context: Context): Boolean {
        val status = BiometricManager.from(context)
            .canAuthenticate(supportedAuthenticators())
        return status == BiometricManager.BIOMETRIC_SUCCESS
    }

    suspend fun promptStepUp(
        activity: FragmentActivity,
        title: String,
        subtitle: String
    ): BiometricStepUpResult {
        if (!canAuthenticate(activity)) return BiometricStepUpResult.Unavailable

        return suspendCancellableCoroutine { cont ->
            val executor = ContextCompat.getMainExecutor(activity)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (cont.isActive) cont.resume(BiometricStepUpResult.Authenticated)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (cont.isActive) {
                        cont.resume(BiometricStepUpResult.CancelledOrFailed(errString.toString()))
                    }
                }
            }

            val prompt = BiometricPrompt(activity, executor, callback)
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
                    } else {
                        setAllowedAuthenticators(BIOMETRIC_STRONG)
                        setNegativeButtonText("Cancel")
                    }
                }
                .build()

            prompt.authenticate(promptInfo)
        }
    }
}
