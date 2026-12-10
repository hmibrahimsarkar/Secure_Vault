package com.example.crypto

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom
import java.util.Arrays

class VaultKeyManagerTest {

    @Test
    fun testRoundTripEncryptDecrypt() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val recoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val vaultJson = "{\"entries\":[{\"title\":\"My Bank\",\"password\":\"secret123\"}],\"settings\":{}}"

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey, vaultJson)
        assertNotNull(envelopeJson)

        // 1. Unlock with Master
        val vkMaster = VaultKeyManager.unlockWithMaster(envelopeJson, masterPassword)
        assertNotNull(vkMaster)
        assertEquals(32, vkMaster.size)

        // Decrypt vault
        val envelope = kotlinx.serialization.json.Json.decodeFromString<VaultEnvelope>(envelopeJson)
        val decryptedJson = VaultKeyManager.decryptVault(envelope.vault, vkMaster)
        assertEquals(vaultJson, decryptedJson)
        Arrays.fill(vkMaster, 0.toByte())

        // 2. Unlock with Recovery
        val vkRecovery = VaultKeyManager.unlockWithRecovery(envelopeJson, recoveryKey)
        assertNotNull(vkRecovery)
        assertEquals(32, vkRecovery.size)
        val decryptedRecoveryJson = VaultKeyManager.decryptVault(envelope.vault, vkRecovery)
        assertEquals(vaultJson, decryptedRecoveryJson)
        Arrays.fill(vkRecovery, 0.toByte())
    }

    @Test(expected = javax.crypto.BadPaddingException::class)
    fun testWrongMasterPasswordFails() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val wrongPassword = "WrongMasterPassword999".toCharArray()
        val recoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey)
        VaultKeyManager.unlockWithMaster(envelopeJson, wrongPassword)
    }

    @Test(expected = javax.crypto.BadPaddingException::class)
    fun testWrongRecoveryKeyFails() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val recoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrongRecoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey)
        VaultKeyManager.unlockWithRecovery(envelopeJson, wrongRecoveryKey)
    }

    @Test(expected = Exception::class)
    fun testTamperedCiphertextFails() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val recoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey)
        val envelope = kotlinx.serialization.json.Json.decodeFromString<VaultEnvelope>(envelopeJson)
        val ctBytes = java.util.Base64.getDecoder().decode(envelope.wrappedVaultKeys.master.ct)
        ctBytes[0] = (ctBytes[0].toInt() xor 0xFF).toByte()
        val tamperedMaster = envelope.wrappedVaultKeys.master.copy(ct = java.util.Base64.getEncoder().encodeToString(ctBytes))
        val tamperedEnvelope = envelope.copy(wrappedVaultKeys = envelope.wrappedVaultKeys.copy(master = tamperedMaster))
        val tamperedJson = kotlinx.serialization.json.Json.encodeToString(VaultEnvelope.serializer(), tamperedEnvelope)

        VaultKeyManager.unlockWithMaster(tamperedJson, masterPassword)
    }

    @Test
    fun testRewrapKeepsVaultDecryptable() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val newMasterPassword = "NewBrandNewMasterPassword456".toCharArray()
        val recoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val vaultJson = "{\"entries\":[{\"title\":\"Email Account\",\"password\":\"pass456\"}],\"settings\":{}}"

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey, vaultJson)
        val rewrappedEnvelopeJson = VaultKeyManager.rewrapWithNewMaster(envelopeJson, masterPassword, newMasterPassword)

        // Old master should fail
        try {
            VaultKeyManager.unlockWithMaster(rewrappedEnvelopeJson, masterPassword)
            fail("Old master password should fail after rewrap")
        } catch (e: Exception) {
            // expected
        }

        // New master should succeed
        val vkNew = VaultKeyManager.unlockWithMaster(rewrappedEnvelopeJson, newMasterPassword)
        assertNotNull(vkNew)
        val envelope = kotlinx.serialization.json.Json.decodeFromString<VaultEnvelope>(rewrappedEnvelopeJson)
        val decrypted = VaultKeyManager.decryptVault(envelope.vault, vkNew)
        assertEquals(vaultJson, decrypted)
        Arrays.fill(vkNew, 0.toByte())
    }

    @Test
    fun testEnvelopeJsonContainsNoPlaintextEntryTitles() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val recoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val secretTitle = "SuperSecretBankLoginTitleXYZ"
        val vaultJson = "{\"entries\":[{\"title\":\"$secretTitle\",\"password\":\"secret\"}],\"settings\":{}}"

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey, vaultJson)
        assertFalse("Envelope JSON should not contain plaintext entry title", envelopeJson.contains(secretTitle))
    }

    @Test
    fun testRewrapWithNewRecoveryKey() {
        val masterPassword = "MySecureMasterPassword123".toCharArray()
        val oldRecoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val newRecoveryKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val vaultJson = "{\"entries\":[],\"settings\":{}}"

        val envelopeJson = VaultKeyManager.createNewVault(masterPassword, oldRecoveryKey, vaultJson)
        val rewrappedJson = VaultKeyManager.rewrapWithNewRecoveryKey(envelopeJson, masterPassword, newRecoveryKey)

        // Old recovery key fails
        try {
            VaultKeyManager.unlockWithRecovery(rewrappedJson, oldRecoveryKey)
            fail("Old recovery key should fail after regeneration")
        } catch (e: Exception) {
            // expected
        }

        // New recovery key succeeds
        val vk = VaultKeyManager.unlockWithRecovery(rewrappedJson, newRecoveryKey)
        assertNotNull(vk)
        Arrays.fill(vk, 0.toByte())
    }
}
