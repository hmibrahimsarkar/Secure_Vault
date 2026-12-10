package com.example.viewmodel

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnlockModeDeciderTest {

    @Test
    fun testComputeAvailableModes_pinBlobMissing_onlyMaster() {
        val modes = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = false,
            pinEnabledInSettings = true,
            pinDisabledByFailure = false,
            biometricEnabledInSettings = true,
            biometricStrongAvailable = true
        )
        assertEquals(setOf(UnlockMode.MASTER_ONLY), modes)
    }

    @Test
    fun testComputeAvailableModes_pinDisabledInSettings_onlyMaster() {
        val modes = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = true,
            pinEnabledInSettings = false,
            pinDisabledByFailure = false,
            biometricEnabledInSettings = true,
            biometricStrongAvailable = true
        )
        assertEquals(setOf(UnlockMode.MASTER_ONLY), modes)
    }

    @Test
    fun testComputeAvailableModes_pinDisabledByTenFailures_onlyMaster() {
        val modes = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = true,
            pinEnabledInSettings = true,
            pinDisabledByFailure = true,
            biometricEnabledInSettings = true,
            biometricStrongAvailable = true
        )
        assertEquals(setOf(UnlockMode.MASTER_ONLY), modes)
    }

    @Test
    fun testComputeAvailableModes_pinValid_biometricDisabledInSettings_includesPin() {
        val modes = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = true,
            pinEnabledInSettings = true,
            pinDisabledByFailure = false,
            biometricEnabledInSettings = false,
            biometricStrongAvailable = true
        )
        assertEquals(setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN), modes)
    }

    @Test
    fun testComputeAvailableModes_pinValid_biometricUnavailable_includesPinOnly() {
        val modes = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = true,
            pinEnabledInSettings = true,
            pinDisabledByFailure = false,
            biometricEnabledInSettings = true,
            biometricStrongAvailable = false
        )
        assertEquals(setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN), modes)
    }

    @Test
    fun testComputeAvailableModes_pinValid_biometricEnabledAndAvailable_includesBiometric() {
        val modes = UnlockModeDecider.computeAvailableModes(
            pinBlobExists = true,
            pinEnabledInSettings = true,
            pinDisabledByFailure = false,
            biometricEnabledInSettings = true,
            biometricStrongAvailable = true
        )
        assertEquals(setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN, UnlockMode.BIOMETRIC), modes)
    }

    @Test
    fun testDecideUnlockMode_coldStartForcesMaster() {
        val allModes = setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN, UnlockMode.BIOMETRIC)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = allModes,
            isColdStart = true,
            isSevenDaysSinceMaster = false,
            isNewDevice = false,
            isMasterPasswordChanged = false
        )
        assertEquals(UnlockMode.MASTER_ONLY, mode)
    }

    @Test
    fun testDecideUnlockMode_sevenDaysSinceMasterForcesMaster() {
        val allModes = setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN, UnlockMode.BIOMETRIC)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = allModes,
            isColdStart = false,
            isSevenDaysSinceMaster = true,
            isNewDevice = false,
            isMasterPasswordChanged = false
        )
        assertEquals(UnlockMode.MASTER_ONLY, mode)
    }

    @Test
    fun testDecideUnlockMode_newDeviceForcesMaster() {
        val allModes = setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN, UnlockMode.BIOMETRIC)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = allModes,
            isColdStart = false,
            isSevenDaysSinceMaster = false,
            isNewDevice = true,
            isMasterPasswordChanged = false
        )
        assertEquals(UnlockMode.MASTER_ONLY, mode)
    }

    @Test
    fun testDecideUnlockMode_masterPasswordChangedForcesMaster() {
        val allModes = setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN, UnlockMode.BIOMETRIC)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = allModes,
            isColdStart = false,
            isSevenDaysSinceMaster = false,
            isNewDevice = false,
            isMasterPasswordChanged = true
        )
        assertEquals(UnlockMode.MASTER_ONLY, mode)
    }

    @Test
    fun testDecideUnlockMode_warmStart_biometricPreferredWhenAvailable() {
        val allModes = setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN, UnlockMode.BIOMETRIC)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = allModes,
            isColdStart = false,
            isSevenDaysSinceMaster = false,
            isNewDevice = false,
            isMasterPasswordChanged = false
        )
        assertEquals(UnlockMode.BIOMETRIC, mode)
    }

    @Test
    fun testDecideUnlockMode_warmStart_pinChosenWhenBiometricUnavailable() {
        val pinModes = setOf(UnlockMode.MASTER_ONLY, UnlockMode.PIN)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = pinModes,
            isColdStart = false,
            isSevenDaysSinceMaster = false,
            isNewDevice = false,
            isMasterPasswordChanged = false
        )
        assertEquals(UnlockMode.PIN, mode)
    }

    @Test
    fun testDecideUnlockMode_warmStart_masterWhenOnlyMasterAvailable() {
        val masterModes = setOf(UnlockMode.MASTER_ONLY)
        val mode = UnlockModeDecider.decideUnlockMode(
            availableModes = masterModes,
            isColdStart = false,
            isSevenDaysSinceMaster = false,
            isNewDevice = false,
            isMasterPasswordChanged = false
        )
        assertEquals(UnlockMode.MASTER_ONLY, mode)
    }

    @Test
    fun testExhaustiveDecisionTableCombinations() {
        val booleans = listOf(false, true)
        for (blob in booleans) {
            for (pinSet in booleans) {
                for (disabled in booleans) {
                    for (bioSet in booleans) {
                        for (bioAvail in booleans) {
                            val modes = UnlockModeDecider.computeAvailableModes(
                                pinBlobExists = blob,
                                pinEnabledInSettings = pinSet,
                                pinDisabledByFailure = disabled,
                                biometricEnabledInSettings = bioSet,
                                biometricStrongAvailable = bioAvail
                            )
                            assertTrue(modes.contains(UnlockMode.MASTER_ONLY))
                            if (!blob || !pinSet || disabled) {
                                assertFalse(modes.contains(UnlockMode.PIN))
                                assertFalse(modes.contains(UnlockMode.BIOMETRIC))
                            }
                            if (blob && pinSet && !disabled && bioSet && bioAvail) {
                                assertTrue(modes.contains(UnlockMode.BIOMETRIC))
                            }
                        }
                    }
                }
            }
        }
    }
}
