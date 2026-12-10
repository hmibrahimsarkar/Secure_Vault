package com.example.security

import android.content.ContextWrapper
import com.example.crypto.IKeystoreWrapper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class FakeKeystoreWrapper : IKeystoreWrapper {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    override fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return Pair(cipher.iv, cipher.doFinal(plaintext))
    }

    override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }
}

class PinManagerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var context: ContextWrapper
    private lateinit var pinManager: PinManager

    @Before
    fun setUp() {
        val filesDir = temporaryFolder.newFolder("files")
        context = object : ContextWrapper(null) {
            override fun getFilesDir(): File = filesDir
            override fun getApplicationContext() = this
        }
        pinManager = PinManager(context, FakeKeystoreWrapper())
    }

    @Test
    fun testPinUnlockSuccess() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "123456"
        assertTrue(pinManager.setPin(pin, vk))

        val unlockedVk = pinManager.unlockWithPin(pin)
        assertNotNull(unlockedVk)
        assertArrayEquals(vk, unlockedVk)
    }

    @Test
    fun testWrongPinCountingAndLockout() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "123456"
        pinManager.setPin(pin, vk)

        val clock = 1000L
        for (i in 1..4) {
            val result = pinManager.unlockWithPin("000000", clock)
            assertNull(result)
        }
        assertEquals(4, pinManager.getState().failedAttempts)

        val result5 = pinManager.unlockWithPin("000000", clock)
        assertNull(result5)
        assertEquals(5, pinManager.getState().failedAttempts)
        assertTrue(pinManager.getState().lockUntilTimestamp > clock)

        val resultDuringLock = pinManager.unlockWithPin(pin, clock + 10000L)
        assertNull(resultDuringLock)

        val resultAfterLock = pinManager.unlockWithPin(pin, clock + 31000L)
        assertNotNull(resultAfterLock)
    }

    @Test
    fun testDisableAfterTenFailures() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "123456"
        pinManager.setPin(pin, vk)

        var clock = 1000L
        for (i in 1..10) {
            pinManager.unlockWithPin("000000", clock)
            clock += 2000000L // advance past exponential lockout window on each attempt
        }

        val state = pinManager.getState()
        assertTrue(state.pinDisabled)

        val result = pinManager.unlockWithPin(pin, clock)
        assertNull(result)
    }

    @Test
    fun testStoredBlobDoesNotContainPin() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "654321"
        pinManager.setPin(pin, vk)

        val pinFile = File(context.filesDir, "pin_vault_v1.json")
        assertTrue(pinFile.exists())
        val content = pinFile.readText(Charsets.UTF_8)
        assertFalse("Stored blob must not contain the plaintext PIN", content.contains(pin))
    }

    @Test
    fun testDisablePinRemovesPinConfiguration() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "654321"
        assertFalse(pinManager.isPinConfigured())
        assertTrue(pinManager.setPin(pin, vk))
        assertTrue(pinManager.isPinConfigured())

        pinManager.disablePin()
        assertFalse(pinManager.isPinConfigured())
        assertNull(pinManager.unlockWithPin(pin))
    }

    @Test
    fun testBiometricUnlockSuccess() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "123456"
        assertTrue(pinManager.setPin(pin, vk))
        assertTrue(pinManager.hasBiometricKey())

        val unlockedVk = pinManager.unlockWithBiometric()
        assertNotNull(unlockedVk)
        assertArrayEquals(vk, unlockedVk)
    }

    @Test
    fun testBiometricFailureDoesNotIncrementFailedAttempts() {
        val vk = ByteArray(32) { 0x42 }
        val pin = "123456"
        pinManager.setPin(pin, vk)
        assertEquals(0, pinManager.getState().failedAttempts)

        // Clear bioFile to simulate decryption failure
        pinManager.clearBiometricKey()
        val unlockedVk = pinManager.unlockWithBiometric()
        assertNull(unlockedVk)
        // Must have zero penalty
        assertEquals(0, pinManager.getState().failedAttempts)
    }
}
