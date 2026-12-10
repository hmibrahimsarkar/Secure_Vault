package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.lifecycle.AndroidViewModel
import com.example.data.VaultSettings
import com.example.security.PinManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class UnlockMode {
    MASTER_ONLY,
    PIN,
    BIOMETRIC
}

enum class LockReason {
    NONE,
    AUTO_LOCK,
    MANUAL
}

/**
 * Pure decision engine for determining the active unlock mode based on security policies.
 * Enables exhaustive unit testing without Android runtime dependencies.
 */
object UnlockModeDecider {
    fun computeAvailableModes(
        pinBlobExists: Boolean,
        pinEnabledInSettings: Boolean,
        pinDisabledByFailure: Boolean,
        biometricEnabledInSettings: Boolean,
        biometricStrongAvailable: Boolean
    ): Set<UnlockMode> {
        val modes = mutableSetOf(UnlockMode.MASTER_ONLY)
        val pinAvailable = pinBlobExists && pinEnabledInSettings && !pinDisabledByFailure
        if (pinAvailable) {
            modes.add(UnlockMode.PIN)
            if (biometricEnabledInSettings && biometricStrongAvailable) {
                modes.add(UnlockMode.BIOMETRIC)
            }
        }
        return modes
    }

    fun decideUnlockMode(
        availableModes: Set<UnlockMode>,
        isColdStart: Boolean,
        isSevenDaysSinceMaster: Boolean,
        isNewDevice: Boolean,
        isMasterPasswordChanged: Boolean
    ): UnlockMode {
        val forceMaster = isColdStart || isSevenDaysSinceMaster || isNewDevice || isMasterPasswordChanged
        val chosenMode = if (forceMaster) {
            UnlockMode.MASTER_ONLY
        } else when {
            UnlockMode.BIOMETRIC in availableModes -> UnlockMode.BIOMETRIC
            UnlockMode.PIN in availableModes -> UnlockMode.PIN
            else -> UnlockMode.MASTER_ONLY
        }
        // Log chosen mode with zero sensitive values
        Log.i("UnlockMode", "Computed unlock mode: $chosenMode (forceMaster=$forceMaster)")
        return chosenMode
    }
}

class UnlockViewModel(application: Application) : AndroidViewModel(application) {
    private val pinManager = PinManager(application)

    private val _currentMode = MutableStateFlow(UnlockMode.MASTER_ONLY)
    val currentMode: StateFlow<UnlockMode> = _currentMode.asStateFlow()

    private val _availableModes = MutableStateFlow<Set<UnlockMode>>(setOf(UnlockMode.MASTER_ONLY))
    val availableModes: StateFlow<Set<UnlockMode>> = _availableModes.asStateFlow()

    fun evaluateUnlockMode(
        context: Context,
        settings: VaultSettings?,
        isColdStart: Boolean,
        lockReason: LockReason,
        isMasterPasswordChanged: Boolean = false
    ): UnlockMode {
        val pinBlobExists = pinManager.hasPin()
        val pinEnabled = settings?.pinEnabled ?: pinManager.isPinConfigured()
        val pinState = pinManager.getState()
        val pinDisabled = pinState.pinDisabled

        val biometricEnabled = settings?.biometricEnabled ?: false
        val biometricStrongAvailable = try {
            val bm = BiometricManager.from(context)
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (e: Exception) {
            false
        }

        val available = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = pinBlobExists,
            pinEnabledInSettings = pinEnabled,
            pinDisabledByFailure = pinDisabled,
            biometricEnabledInSettings = biometricEnabled,
            biometricStrongAvailable = biometricStrongAvailable
        )
        _availableModes.value = available

        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        val isSevenDays = pinState.lastMasterUnlockTimestamp == 0L ||
                (System.currentTimeMillis() - pinState.lastMasterUnlockTimestamp > sevenDaysMs)
        val isNewDevice = pinState.deviceUuid.isEmpty()

        val decided = UnlockModeDecider.decideUnlockMode(
            availableModes = available,
            isColdStart = isColdStart,
            isSevenDaysSinceMaster = isSevenDays,
            isNewDevice = isNewDevice,
            isMasterPasswordChanged = isMasterPasswordChanged
        )

        _currentMode.value = decided
        return decided
    }

    fun setModeOverride(mode: UnlockMode) {
        _currentMode.value = mode
    }
}
