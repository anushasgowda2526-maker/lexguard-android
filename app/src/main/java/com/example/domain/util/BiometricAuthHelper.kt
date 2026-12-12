package com.example.domain.util

import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

object BiometricAuthHelper {

    fun isBiometricOrDeviceLockAvailable(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val bm = context.getSystemService(BiometricManager::class.java)
                val status = bm?.canAuthenticate(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                status == BiometricManager.BIOMETRIC_SUCCESS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val bm = context.getSystemService(BiometricManager::class.java)
                val status = bm?.canAuthenticate()
                status == BiometricManager.BIOMETRIC_SUCCESS
            } else {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                km?.isDeviceSecure == true
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun authenticate(
        context: Context,
        title: String = "Unlock LexGuard",
        subtitle: String = "Confirm your identity to access your private legal vault",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isDeviceSecure != true) {
                onError("Biometric or screen lock is not configured on this device.")
            } else {
                onSuccess()
            }
            return
        }

        try {
            val executor = ContextCompat.getMainExecutor(context)
            val builder = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setAllowedAuthenticators(
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                builder.setDeviceCredentialAllowed(true)
            } else {
                builder.setNegativeButton("Cancel", executor) { _, _ ->
                    onError("Authentication cancelled.")
                }
            }

            val prompt = builder.build()
            val signal = CancellationSignal()
            prompt.authenticate(
                signal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onError(errString?.toString() ?: "Biometric authentication failed.")
                    }

                    override fun onAuthenticationFailed() {
                        onError("Biometric not recognized. Please try again.")
                    }
                }
            )
        } catch (e: Throwable) {
            onError(e.localizedMessage ?: "Biometric prompt is unavailable on this device.")
        }
    }
}
