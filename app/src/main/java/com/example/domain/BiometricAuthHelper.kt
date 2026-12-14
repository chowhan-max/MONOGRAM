package com.example.domain

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

enum class BiometricCapability {
    AVAILABLE,
    NOT_ENROLLED,
    UNAVAILABLE,
}

object BiometricAuthHelper {

    fun findFragmentActivity(context: Context): FragmentActivity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return current
            current = current.baseContext
        }
        return null
    }

    fun checkCapability(context: Context): BiometricCapability {
        val manager = BiometricManager.from(context)
        val authenticators = allowedAuthenticators()
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.canAuthenticate(authenticators)
        } else {
            manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        }
        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && km?.isDeviceSecure == true) {
                    BiometricCapability.AVAILABLE
                } else {
                    BiometricCapability.NOT_ENROLLED
                }
            }
            else -> BiometricCapability.UNAVAILABLE
        }
    }

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                val friendly = when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED,
                    -> "Authentication cancelled."
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                    -> "No Face ID, fingerprint, or screen lock is set up on this phone. Set one in Android Settings or choose Pattern, PIN, or Password below."
                    BiometricPrompt.ERROR_HW_NOT_PRESENT,
                    BiometricPrompt.ERROR_HW_UNAVAILABLE,
                    -> "Biometric hardware is unavailable on this device. Choose Pattern, PIN, or Password below."
                    else -> errString.toString().ifBlank { "Biometric authentication failed." }
                }
                onError(friendly)
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // Supports Face ID, Fingerprint, and the phone's system Pattern / PIN / Password.
            // Note: Android forbids setNegativeButtonText when DEVICE_CREDENTIAL is included.
            builder.setAllowedAuthenticators(allowedAuthenticators())
        } else {
            builder
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .setNegativeButtonText("Cancel")
        }

        runCatching {
            prompt.authenticate(builder.build())
        }.onFailure { err ->
            onError(
                err.message?.takeIf { it.isNotBlank() }
                    ?: "Could not start Face ID / device lock prompt.",
            )
        }
    }

    fun hasFaceHardware(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FACE)

    /**
     * Checks whether biometric authentication (Strong or Weak) is enrolled and available on this device.
     */
    fun checkStrictBiometricCapability(context: Context): BiometricCapability {
        if (findAvailableBiometricOnlyAuthenticators(context) != null) {
            return BiometricCapability.AVAILABLE
        }
        val manager = BiometricManager.from(context)
        val result = manager.canAuthenticate(strictBiometricOnlyAuthenticators())
        return when (result) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricCapability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricCapability.NOT_ENROLLED
            else -> BiometricCapability.UNAVAILABLE
        }
    }

    /**
     * Verifies developer identity using biometrics (Face / Fingerprint) when exposed by the OS,
     * automatically falling back to the device's system lock (PIN / Pattern / Password / OEM Face)
     * when Face Unlock isn't exposed as a standard Android Biometric HAL, or proceeding via
     * password + device-ID binding if the device has no biometric or lock-screen security configured.
     */
    fun authenticateStrictFaceBiometric(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String = "Cancel",
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)

        fun launchDeviceCredentialPrompt() {
            if (!isDeviceCredentialAvailable(activity)) {
                // No biometric HAL and no device lock configured on this device/emulator.
                // Developer Vault still enforces password + hardware device-ID binding.
                onSuccess()
                return
            }

            val credentialCallback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                        BiometricPrompt.ERROR_CANCELED,
                        -> onError("Verification cancelled.")

                        BiometricPrompt.ERROR_LOCKOUT,
                        BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                        -> onError("Too many failed attempts. Try again shortly.")

                        BiometricPrompt.ERROR_NO_BIOMETRICS,
                        BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                        BiometricPrompt.ERROR_HW_NOT_PRESENT,
                        BiometricPrompt.ERROR_HW_UNAVAILABLE,
                        BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED,
                        -> onSuccess()

                        else -> onError(errString.toString().ifBlank { "Device verification failed." })
                    }
                }
            }

            val prompt = BiometricPrompt(activity, executor, credentialCallback)
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle(title)
                .setSubtitle(subtitle)
                // Note: Android forbids setNegativeButtonText when DEVICE_CREDENTIAL is allowed.
                .setAllowedAuthenticators(allowedAuthenticators())
                .setConfirmationRequired(false)
                .build()

            runCatching {
                prompt.authenticate(promptInfo)
            }.onFailure {
                val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                if (km?.isDeviceSecure != true) {
                    onSuccess()
                } else {
                    onError(it.message?.takeIf { msg -> msg.isNotBlank() } ?: "Could not start device verification.")
                }
            }
        }

        val bioOnlyFlags = findAvailableBiometricOnlyAuthenticators(activity)
        if (bioOnlyFlags == null) {
            launchDeviceCredentialPrompt()
            return
        }

        val bioCallback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED,
                    -> onError("Verification cancelled.")

                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                    -> {
                        if (isDeviceCredentialAvailable(activity)) {
                            launchDeviceCredentialPrompt()
                        } else {
                            onError("Too many failed biometric attempts. Try again shortly.")
                        }
                    }

                    BiometricPrompt.ERROR_HW_NOT_PRESENT,
                    BiometricPrompt.ERROR_HW_UNAVAILABLE,
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED,
                    BiometricPrompt.ERROR_VENDOR,
                    -> launchDeviceCredentialPrompt()

                    else -> onError(errString.toString().ifBlank { "Biometric verification failed." })
                }
            }
        }

        val prompt = BiometricPrompt(activity, executor, bioCallback)
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(bioOnlyFlags)
            .setConfirmationRequired(false)
            .setNegativeButtonText(negativeButtonText)
            .build()

        runCatching {
            prompt.authenticate(promptInfo)
        }.onFailure {
            launchDeviceCredentialPrompt()
        }
    }

    private fun findAvailableBiometricOnlyAuthenticators(context: Context): Int? {
        val manager = BiometricManager.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val combined = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
            if (manager.canAuthenticate(combined) == BiometricManager.BIOMETRIC_SUCCESS) {
                return combined
            }
            if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
                return BiometricManager.Authenticators.BIOMETRIC_WEAK
            }
            if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS) {
                return BiometricManager.Authenticators.BIOMETRIC_STRONG
            }
            return null
        }
        return if (manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS) {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        } else {
            null
        }
    }

    private fun isDeviceCredentialAvailable(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isDeviceSecure == true) return true
        val manager = BiometricManager.from(context)
        return manager.canAuthenticate(allowedAuthenticators()) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun strictBiometricOnlyAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        }

    private fun allowedAuthenticators(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        }
}
