package com.example.domain

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object EmergencyAuthHelper {

    private fun supportedAuthenticators(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
    }

    fun canAuthenticate(context: Context): Boolean {
        val biometricManager = BiometricManager.from(context)
        val result = runCatching {
            biometricManager.canAuthenticate(supportedAuthenticators())
        }.getOrNull()
        if (result == BiometricManager.BIOMETRIC_SUCCESS) return true

        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return runCatching { km?.isDeviceSecure == true }.getOrDefault(false)
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String = "Identity Verification",
        subtitle: String = "Confirm your fingerprint or device PIN to continue",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode == BiometricPrompt.ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError("Authentication cancelled.")
                    } else {
                        onError(errString.toString())
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    // Still listening on single failed finger attempt
                }
            }
        )

        // Note: Do NOT set negativeButtonText when DEVICE_CREDENTIAL is included
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(supportedAuthenticators())
            .build()

        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure { ex ->
            val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isDeviceSecure != true) {
                onError("Please set up a screen lock (PIN, pattern, or fingerprint) in your phone settings first.")
            } else {
                onError("Authentication failed to launch: ${ex.message}")
            }
        }
    }
}
