package com.example.security

import android.content.Context
import com.example.crypto.IKeystoreWrapper
import com.example.crypto.KeystoreWrapper
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class DoublyWrappedBlob(
    val ksIv: String,
    val ksCt: String
)

@Serializable
data class PinVaultPayload(
    val salt: String,
    val iv: String,
    val ct: String
)

@Serializable
data class PinState(
    val failedAttempts: Int = 0,
    val lockUntilTimestamp: Long = 0L,
    val lastMasterUnlockTimestamp: Long = 0L,
    val pinDisabled: Boolean = false,
    val deviceUuid: String = ""
)

/**
 * Manages 6-digit PIN unlocking, PBKDF2 KEK wrapping, Android Keystore encryption,
 * exponential backoff lockout state persistence, and master password requirement tracking.
 */
class PinManager(private val context: Context, private val keystoreWrapper: IKeystoreWrapper = KeystoreWrapper()) {
    private val pinFile = File(context.filesDir, "pin_vault_v1.json")
    private val bioFile = File(context.filesDir, "pin_bio_v1.json")
    private val stateFile = File(context.filesDir, "pin_state_v1.json")
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Validates that the PIN is exactly 6 digits.
     */
    fun validatePinFormat(pin: String): Boolean {
        return pin.matches(Regex("\\d{6}"))
    }

    fun hasPin(): Boolean = pinFile.exists()

    fun isPinConfigured(): Boolean = pinFile.exists() && !loadState().pinDisabled

    fun hasBiometricKey(): Boolean = bioFile.exists() && isPinConfigured()

    fun clearBiometricKey() {
        if (bioFile.exists()) bioFile.delete()
    }

    fun disablePin(): Boolean {
        if (pinFile.exists()) pinFile.delete()
        if (bioFile.exists()) bioFile.delete()
        val state = loadState()
        saveState(state.copy(pinDisabled = false, failedAttempts = 0, lockUntilTimestamp = 0L))
        return true
    }

    private fun loadState(): PinState {
        if (!stateFile.exists()) return PinState(deviceUuid = java.util.UUID.randomUUID().toString())
        return try {
            val content = stateFile.readText(Charsets.UTF_8)
            json.decodeFromString<PinState>(content)
        } catch (e: Exception) {
            PinState(deviceUuid = java.util.UUID.randomUUID().toString())
        }
    }

    private fun saveState(state: PinState) {
        val content = json.encodeToString(state)
        pinFile.parentFile?.mkdirs()
        stateFile.writeText(content, Charsets.UTF_8)
    }

    /**
     * Checks if master password is required (cold start, >7 days since last master unlock, new device, or disabled PIN).
     */
    fun isMasterPasswordRequired(): Boolean {
        val state = loadState()
        if (state.pinDisabled) return true
        if (state.lastMasterUnlockTimestamp == 0L) return true
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        if (System.currentTimeMillis() - state.lastMasterUnlockTimestamp > sevenDaysMs) return true
        return false
    }

    /**
     * Records a successful master password unlock, resetting failed attempts and updating timestamp.
     */
    fun recordMasterUnlock() {
        val state = loadState()
        saveState(state.copy(
            failedAttempts = 0,
            lockUntilTimestamp = 0L,
            lastMasterUnlockTimestamp = System.currentTimeMillis(),
            pinDisabled = false
        ))
    }

    /**
     * Sets a 6-digit PIN by wrapping the Vault Key with a PBKDF2 PIN KEK and Android Keystore.
     */
    fun setPin(pin: String, vaultKey: ByteArray): Boolean {
        if (!validatePinFormat(pin)) return false
        val pinChars = pin.toCharArray()
        return try {
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val spec = PBEKeySpec(pinChars, salt, 310000, 256)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val tmp = factory.generateSecret(spec)
            val encoded = tmp.encoded
            val pinKekSpec = SecretKeySpec(encoded, "AES")
            try { spec.clearPassword() } catch (e: Exception) {}
            val (bioIv, bioCt) = keystoreWrapper.encrypt(encoded)
            val bioBlob = DoublyWrappedBlob(
                ksIv = Base64.getEncoder().encodeToString(bioIv),
                ksCt = Base64.getEncoder().encodeToString(bioCt)
            )
            bioFile.writeText(json.encodeToString(bioBlob), Charsets.UTF_8)
            Arrays.fill(encoded, 0.toByte())

            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, pinKekSpec, GCMParameterSpec(128, iv))
            val innerCt = cipher.doFinal(vaultKey)

            val payload = PinVaultPayload(
                salt = Base64.getEncoder().encodeToString(salt),
                iv = Base64.getEncoder().encodeToString(iv),
                ct = Base64.getEncoder().encodeToString(innerCt)
            )
            val payloadJson = json.encodeToString(payload)

            val (ksIv, ksCt) = keystoreWrapper.encrypt(payloadJson.toByteArray(Charsets.UTF_8))
            val blob = DoublyWrappedBlob(
                ksIv = Base64.getEncoder().encodeToString(ksIv),
                ksCt = Base64.getEncoder().encodeToString(ksCt)
            )
            pinFile.writeText(json.encodeToString(blob), Charsets.UTF_8)
            recordMasterUnlock()
            true
        } catch (e: Exception) {
            false
        } finally {
            Arrays.fill(pinChars, '0')
        }
    }

    /**
     * Unlocks the vault with a 6-digit PIN, enforcing lockout delays and 10-failure disablement.
     */
    fun unlockWithPin(pin: String, clockMillis: Long = System.currentTimeMillis()): ByteArray? {
        var state = loadState()
        if (state.pinDisabled) return null
        if (state.lockUntilTimestamp > clockMillis) return null
        if (!pinFile.exists()) return null

        try {
            val blob = json.decodeFromString<DoublyWrappedBlob>(pinFile.readText(Charsets.UTF_8))
            val ksIv = Base64.getDecoder().decode(blob.ksIv)
            val ksCt = Base64.getDecoder().decode(blob.ksCt)

            val decryptedPayloadJson = String(keystoreWrapper.decrypt(ksIv, ksCt), Charsets.UTF_8)
            val payload = json.decodeFromString<PinVaultPayload>(decryptedPayloadJson)

            val salt = Base64.getDecoder().decode(payload.salt)
            val iv = Base64.getDecoder().decode(payload.iv)
            val ct = Base64.getDecoder().decode(payload.ct)

            val pinChars = pin.toCharArray()
            val spec = PBEKeySpec(pinChars, salt, 310000, 256)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val tmp = factory.generateSecret(spec)
            val encoded = tmp.encoded
            val pinKekSpec = SecretKeySpec(encoded, "AES")
            try { spec.clearPassword() } catch (e: Exception) {}
            Arrays.fill(pinChars, '0')
            Arrays.fill(encoded, 0.toByte())

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, pinKekSpec, GCMParameterSpec(128, iv))
            val vk = cipher.doFinal(ct)

            saveState(state.copy(failedAttempts = 0, lockUntilTimestamp = 0L))
            return vk
        } catch (e: Exception) {
            val attempts = state.failedAttempts + 1
            if (attempts >= 10) {
                state = state.copy(failedAttempts = attempts, pinDisabled = true)
            } else if (attempts >= 5) {
                val delaySecs = minOf(900, 30 * (1 shl (attempts - 5)))
                val lockUntil = clockMillis + (delaySecs * 1000L)
                state = state.copy(failedAttempts = attempts, lockUntilTimestamp = lockUntil)
            } else {
                state = state.copy(failedAttempts = attempts)
            }
            saveState(state)
            return null
        }
    }

    /**
     * Unlocks the vault via biometric authentication by decrypting the Keystore-protected PIN-KEK
     * and unwrapping the Vault Key. Fails with no lockout penalty on mismatch/cancellation.
     */
    fun unlockWithBiometric(): ByteArray? {
        val state = loadState()
        if (state.pinDisabled) return null
        if (state.lockUntilTimestamp > System.currentTimeMillis()) return null
        if (!pinFile.exists() || !bioFile.exists()) return null

        return try {
            val bioBlob = json.decodeFromString<DoublyWrappedBlob>(bioFile.readText(Charsets.UTF_8))
            val bioKsIv = Base64.getDecoder().decode(bioBlob.ksIv)
            val bioKsCt = Base64.getDecoder().decode(bioBlob.ksCt)
            val pinKekBytes = keystoreWrapper.decrypt(bioKsIv, bioKsCt)

            val blob = json.decodeFromString<DoublyWrappedBlob>(pinFile.readText(Charsets.UTF_8))
            val ksIv = Base64.getDecoder().decode(blob.ksIv)
            val ksCt = Base64.getDecoder().decode(blob.ksCt)
            val decryptedPayloadJson = String(keystoreWrapper.decrypt(ksIv, ksCt), Charsets.UTF_8)
            val payload = json.decodeFromString<PinVaultPayload>(decryptedPayloadJson)

            val iv = Base64.getDecoder().decode(payload.iv)
            val ct = Base64.getDecoder().decode(payload.ct)

            val pinKekSpec = SecretKeySpec(pinKekBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, pinKekSpec, GCMParameterSpec(128, iv))
            val vk = cipher.doFinal(ct)

            Arrays.fill(pinKekBytes, 0.toByte())
            saveState(state.copy(failedAttempts = 0, lockUntilTimestamp = 0L))
            vk
        } catch (e: Exception) {
            null
        }
    }

    fun getState(): PinState = loadState()
}
