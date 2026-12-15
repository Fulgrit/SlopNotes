package com.slopnotes.app.domain.security

import android.content.Context
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.slopnotes.app.data.prefs.AppLockTimeout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Handles biometric / device credential capability checks, `BiometricPrompt` invocations,
 * and background auto-lock timeout tracking across the process lifetime.
 */
class AppLockManager {

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private var initialized = false
    private var backgroundedAtElapsed: Long? = null

    fun canAuthenticate(context: Context): Boolean =
        BiometricManager.from(context).canAuthenticate(ALLOWED_AUTHENTICATORS) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onErrorOrCancel: () -> Unit = {},
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onErrorOrCancel()
            }
        }
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(ALLOWED_AUTHENTICATORS)
            .build()
        BiometricPrompt(activity, executor, callback).authenticate(promptInfo)
    }

    fun initializeOnLaunch(appLockEnabled: Boolean) {
        if (!initialized) {
            initialized = true
            _isLocked.value = appLockEnabled
        }
    }

    fun onAppBackgrounded() {
        backgroundedAtElapsed = SystemClock.elapsedRealtime()
    }

    fun onAppForegrounded(appLockEnabled: Boolean, timeout: AppLockTimeout) {
        if (!appLockEnabled) {
            _isLocked.value = false
            backgroundedAtElapsed = null
            return
        }
        val bgAt = backgroundedAtElapsed ?: return
        backgroundedAtElapsed = null
        val elapsed = (SystemClock.elapsedRealtime() - bgAt).coerceAtLeast(0L)
        if (elapsed >= timeout.millis) {
            _isLocked.value = true
        }
    }

    fun onUnlocked() {
        _isLocked.value = false
        backgroundedAtElapsed = null
    }

    fun onLockEnabledChanged(enabled: Boolean) {
        if (!enabled) {
            _isLocked.value = false
        }
        backgroundedAtElapsed = null
    }

    companion object {
        const val ALLOWED_AUTHENTICATORS: Int =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
    }
}
