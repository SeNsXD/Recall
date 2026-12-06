package com.recall.app.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

object AuthHelper {
    /**
     * Prompts the user with biometrics or device PIN/pattern/password.
     * If no device lock is set up, passes through true immediately.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "Unlock Recall",
        subtitle: String = "Confirm your identity to continue",
        callback: (Boolean) -> Unit
    ) {
        val manager = BiometricManager.from(activity)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val availability = manager.canAuthenticate(authenticators)
        if (availability != BiometricManager.BIOMETRIC_SUCCESS) {
            val keyguard = activity.getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
            if (keyguard?.isDeviceSecure != true) {
                android.widget.Toast.makeText(
                    activity,
                    "Set up a screen lock (PIN, pattern, or fingerprint) in Android Settings to unlock protected items.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else {
                android.widget.Toast.makeText(
                    activity,
                    "Device authentication is currently unavailable. Please try again.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            callback(false)
            return
        }

        val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                callback(true)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                callback(false)
            }

            override fun onAuthenticationFailed() {
                // Biometric mismatch; prompt handles retry
            }
        })

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(authenticators)
            .build()

        try {
            prompt.authenticate(info)
        } catch (_: Exception) {
            callback(false)
        }
    }
}
