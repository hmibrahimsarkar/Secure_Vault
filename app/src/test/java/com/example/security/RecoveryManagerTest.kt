package com.example.security

import com.example.crypto.VaultKeyManager
import org.junit.Assert.*
import org.junit.Test
import java.util.Arrays

class RecoveryManagerTest {

    @Test
    fun testRecoveryKeyRoundTrip() {
        val bytes = RecoveryManager.generateRecoveryKeyBytes()
        assertEquals(32, bytes.size)
        val formatted = RecoveryManager.bytesToBase32Formatted(bytes)
        assertTrue(formatted.contains("-"))

        val parsedBytes = RecoveryManager.parseBase32ToBytes(formatted)
        assertArrayEquals(bytes, parsedBytes)
        Arrays.fill(bytes, 0.toByte())
        Arrays.fill(parsedBytes, 0.toByte())
    }

    @Test
    fun testConfirmationChallenge() {
        val bytes = RecoveryManager.generateRecoveryKeyBytes()
        val formatted = RecoveryManager.bytesToBase32Formatted(bytes)
        val challenge = RecoveryManager.generateConfirmationChallenge(formatted)
        assertEquals(4, challenge.size)
        val clean = formatted.replace("-", "")
        for ((pos, char) in challenge) {
            assertEquals(clean[pos - 1], char)
        }
        Arrays.fill(bytes, 0.toByte())
    }

    @Test
    fun testVaultRecoveryFlowAndRegeneration() {
        val master = "MasterPassword123!".toCharArray()
        val recoveryBytes1 = RecoveryManager.generateRecoveryKeyBytes()
        val envelopeJson1 = VaultKeyManager.createNewVault(master, recoveryBytes1)

        // 1. Recovery unwrap succeeds
        val vk1 = VaultKeyManager.unlockWithRecovery(envelopeJson1, recoveryBytes1)
        assertNotNull(vk1)
        assertEquals(32, vk1.size)

        // 2. Wrong key fails
        val wrongBytes = RecoveryManager.generateRecoveryKeyBytes()
        assertThrows(Exception::class.java) {
            VaultKeyManager.unlockWithRecovery(envelopeJson1, wrongBytes)
        }

        // 3. New master after recovery: unwrap VK with recovery, then create new vault with new master & new recovery key
        val newMaster = "NewMasterPassword987!".toCharArray()
        val recoveryBytes2 = RecoveryManager.generateRecoveryKeyBytes()
        val envelopeJson2 = VaultKeyManager.createNewVault(newMaster, recoveryBytes2)

        // New master unlocks successfully
        val vkNewMaster = VaultKeyManager.unlockWithMaster(envelopeJson2, newMaster)
        assertNotNull(vkNewMaster)

        // 4. Old recovery key rejected on new envelope or after regeneration
        assertThrows(Exception::class.java) {
            VaultKeyManager.unlockWithRecovery(envelopeJson2, recoveryBytes1)
        }

        Arrays.fill(master, '0')
        Arrays.fill(newMaster, '0')
        Arrays.fill(recoveryBytes1, 0.toByte())
        Arrays.fill(recoveryBytes2, 0.toByte())
        Arrays.fill(wrongBytes, 0.toByte())
        Arrays.fill(vk1, 0.toByte())
    }
}
