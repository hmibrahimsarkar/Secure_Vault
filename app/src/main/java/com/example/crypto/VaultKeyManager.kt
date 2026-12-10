package com.example.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class WrappedKey(
    val salt: String,
    val iv: String,
    val ct: String
)

@Serializable
data class WrappedKeysContainer(
    val master: WrappedKey,
    val recovery: WrappedKey
)

@Serializable
data class VaultCipherPayload(
    val iv: String,
    val ct: String
)

@Serializable
data class VaultEnvelope(
    val version: Int = 2,
    val iterations: Int = 310000,
    val wrappedVaultKeys: WrappedKeysContainer,
    val vault: VaultCipherPayload
)

/**
 * Manages version 2 envelope cryptography including Vault Key generation, KEK derivation via PBKDF2,
 * AES-GCM wrapping/unwrapping, and vault payload encryption/decryption.
 */
object VaultKeyManager {
    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGO = "AES/GCM/NoPadding"
    private const val KEY_LEN_BITS = 256
    private const val TAG_LEN_BITS = 128
    private const val SALT_LEN_BYTES = 16
    private const val IV_LEN_BYTES = 12
    private const val VK_LEN_BYTES = 32 // 256 bits

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Generates a random 256-bit Vault Key (VK) using SecureRandom.
     */
    private fun generateVaultKey(): ByteArray {
        val vk = ByteArray(VK_LEN_BYTES)
        SecureRandom().nextBytes(vk)
        return vk
    }

    /**
     * Derives a KEK (Key Encryption Key) from a password (or recovery key) using PBKDF2WithHmacSHA256.
     */
    private fun deriveKek(secret: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(secret, salt, iterations, KEY_LEN_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val tmp = factory.generateSecret(spec)
        val encoded = tmp.encoded
        val keySpec = SecretKeySpec(encoded, "AES")
        spec.clearPassword()
        Arrays.fill(encoded, 0.toByte())
        return keySpec
    }

    /**
     * Derives a KEK from raw byte array secret (recovery key).
     */
    private fun deriveKekFromBytes(secretBytes: ByteArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val charSecret = secretBytes.joinToString("") { "%02x".format(it) }.toCharArray()
        val spec = PBEKeySpec(charSecret, salt, iterations, KEY_LEN_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val tmp = factory.generateSecret(spec)
        val encoded = tmp.encoded
        val keySpec = SecretKeySpec(encoded, "AES")
        spec.clearPassword()
        Arrays.fill(charSecret, '0')
        Arrays.fill(encoded, 0.toByte())
        return keySpec
    }

    /**
     * Encrypts plaintext bytes using AES/GCM/NoPadding with the given key and IV.
     */
    private fun aesEncrypt(plaintext: ByteArray, key: SecretKeySpec, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LEN_BITS, iv))
        return cipher.doFinal(plaintext)
    }

    /**
     * Decrypts ciphertext bytes using AES/GCM/NoPadding with the given key and IV.
     */
    private fun aesDecrypt(ciphertext: ByteArray, key: SecretKeySpec, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(CIPHER_ALGO)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LEN_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    /**
     * Creates a new vault envelope containing a fresh Vault Key wrapped by Master KEK and Recovery KEK,
     * along with an initially encrypted empty or provided vault payload.
     */
    fun createNewVault(masterPassword: CharArray, recoveryKey: ByteArray, initialVaultJson: String = "{\"entries\":[],\"settings\":{}}"): String {
        val vk = generateVaultKey()
        try {
            val saltMaster = ByteArray(SALT_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val ivMaster = ByteArray(IV_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val masterKek = deriveKek(masterPassword, saltMaster, 310000)
            val wrappedVkMaster = aesEncrypt(vk, masterKek, ivMaster)

            val saltRecovery = ByteArray(SALT_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val ivRecovery = ByteArray(IV_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val recoveryKek = deriveKekFromBytes(recoveryKey, saltRecovery, 310000)
            val wrappedVkRecovery = aesEncrypt(vk, recoveryKek, ivRecovery)

            val vaultIv = ByteArray(IV_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val vkSpec = SecretKeySpec(vk, "AES")
            val vaultCt = aesEncrypt(initialVaultJson.toByteArray(Charsets.UTF_8), vkSpec, vaultIv)

            val envelope = VaultEnvelope(
                version = 2,
                iterations = 310000,
                wrappedVaultKeys = WrappedKeysContainer(
                    master = WrappedKey(
                        salt = Base64.getEncoder().encodeToString(saltMaster),
                        iv = Base64.getEncoder().encodeToString(ivMaster),
                        ct = Base64.getEncoder().encodeToString(wrappedVkMaster)
                    ),
                    recovery = WrappedKey(
                        salt = Base64.getEncoder().encodeToString(saltRecovery),
                        iv = Base64.getEncoder().encodeToString(ivRecovery),
                        ct = Base64.getEncoder().encodeToString(wrappedVkRecovery)
                    )
                ),
                vault = VaultCipherPayload(
                    iv = Base64.getEncoder().encodeToString(vaultIv),
                    ct = Base64.getEncoder().encodeToString(vaultCt)
                )
            )

            Arrays.fill(vk, 0.toByte())
            Arrays.fill(saltMaster, 0.toByte())
            Arrays.fill(ivMaster, 0.toByte())
            Arrays.fill(saltRecovery, 0.toByte())
            Arrays.fill(ivRecovery, 0.toByte())
            Arrays.fill(vaultIv, 0.toByte())

            return json.encodeToString(envelope)
        } finally {
            Arrays.fill(vk, 0.toByte())
        }
    }

    /**
     * Unlocks the envelope using the master password, decrypting and returning the 256-bit Vault Key (VK).
     */
    fun unlockWithMaster(envelopeJson: String, masterPassword: CharArray): ByteArray {
        val envelope = json.decodeFromString<VaultEnvelope>(envelopeJson)
        val masterWrapped = envelope.wrappedVaultKeys.master
        val salt = Base64.getDecoder().decode(masterWrapped.salt)
        val iv = Base64.getDecoder().decode(masterWrapped.iv)
        val ct = Base64.getDecoder().decode(masterWrapped.ct)

        val kek = deriveKek(masterPassword, salt, envelope.iterations)
        val vk = aesDecrypt(ct, kek, iv)
        Arrays.fill(salt, 0.toByte())
        Arrays.fill(iv, 0.toByte())
        return vk
    }

    /**
     * Unlocks the envelope using the recovery key, decrypting and returning the 256-bit Vault Key (VK).
     */
    fun unlockWithRecovery(envelopeJson: String, recoveryKey: ByteArray): ByteArray {
        val envelope = json.decodeFromString<VaultEnvelope>(envelopeJson)
        val recoveryWrapped = envelope.wrappedVaultKeys.recovery
        val salt = Base64.getDecoder().decode(recoveryWrapped.salt)
        val iv = Base64.getDecoder().decode(recoveryWrapped.iv)
        val ct = Base64.getDecoder().decode(recoveryWrapped.ct)

        val kek = deriveKekFromBytes(recoveryKey, salt, envelope.iterations)
        val vk = aesDecrypt(ct, kek, iv)
        Arrays.fill(salt, 0.toByte())
        Arrays.fill(iv, 0.toByte())
        return vk
    }

    /**
     * Re-wraps the Vault Key with a new master password, keeping the underlying Vault Key and vault payload intact.
     */
    fun rewrapWithNewMaster(envelopeJson: String, currentMasterPassword: CharArray, newMasterPassword: CharArray): String {
        val vk = unlockWithMaster(envelopeJson, currentMasterPassword)
        try {
            val envelope = json.decodeFromString<VaultEnvelope>(envelopeJson)
            val saltMaster = ByteArray(SALT_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val ivMaster = ByteArray(IV_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val newMasterKek = deriveKek(newMasterPassword, saltMaster, envelope.iterations)
            val wrappedVkMaster = aesEncrypt(vk, newMasterKek, ivMaster)

            val updatedEnvelope = envelope.copy(
                wrappedVaultKeys = envelope.wrappedVaultKeys.copy(
                    master = WrappedKey(
                        salt = Base64.getEncoder().encodeToString(saltMaster),
                        iv = Base64.getEncoder().encodeToString(ivMaster),
                        ct = Base64.getEncoder().encodeToString(wrappedVkMaster)
                    )
                )
            )

            Arrays.fill(saltMaster, 0.toByte())
            Arrays.fill(ivMaster, 0.toByte())
            return json.encodeToString(updatedEnvelope)
        } finally {
            Arrays.fill(vk, 0.toByte())
        }
    }

    /**
     * Re-wraps the Vault Key with a fresh recovery key, invalidating the previous recovery key.
     */
    fun rewrapWithNewRecoveryKey(envelopeJson: String, masterPassword: CharArray, newRecoveryKey: ByteArray): String {
        val vk = unlockWithMaster(envelopeJson, masterPassword)
        try {
            val envelope = json.decodeFromString<VaultEnvelope>(envelopeJson)
            val saltRecovery = ByteArray(SALT_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val ivRecovery = ByteArray(IV_LEN_BYTES).also { SecureRandom().nextBytes(it) }
            val recoveryKek = deriveKekFromBytes(newRecoveryKey, saltRecovery, envelope.iterations)
            val wrappedVkRecovery = aesEncrypt(vk, recoveryKek, ivRecovery)

            val updatedEnvelope = envelope.copy(
                wrappedVaultKeys = envelope.wrappedVaultKeys.copy(
                    recovery = WrappedKey(
                        salt = Base64.getEncoder().encodeToString(saltRecovery),
                        iv = Base64.getEncoder().encodeToString(ivRecovery),
                        ct = Base64.getEncoder().encodeToString(wrappedVkRecovery)
                    )
                )
            )

            Arrays.fill(saltRecovery, 0.toByte())
            Arrays.fill(ivRecovery, 0.toByte())
            return json.encodeToString(updatedEnvelope)
        } finally {
            Arrays.fill(vk, 0.toByte())
        }
    }

    /**
     * Encrypts the vault JSON string using the Vault Key, returning a new VaultCipherPayload.
     */
    fun encryptVault(vaultJson: String, vaultKey: ByteArray): VaultCipherPayload {
        val vaultIv = ByteArray(IV_LEN_BYTES).also { SecureRandom().nextBytes(it) }
        val vkSpec = SecretKeySpec(vaultKey, "AES")
        val vaultCt = aesEncrypt(vaultJson.toByteArray(Charsets.UTF_8), vkSpec, vaultIv)
        val payload = VaultCipherPayload(
            iv = Base64.getEncoder().encodeToString(vaultIv),
            ct = Base64.getEncoder().encodeToString(vaultCt)
        )
        Arrays.fill(vaultIv, 0.toByte())
        return payload
    }

    /**
     * Decrypts the VaultCipherPayload using the Vault Key, returning the plaintext vault JSON string.
     */
    fun decryptVault(vaultPayload: VaultCipherPayload, vaultKey: ByteArray): String {
        val iv = Base64.getDecoder().decode(vaultPayload.iv)
        val ct = Base64.getDecoder().decode(vaultPayload.ct)
        val vkSpec = SecretKeySpec(vaultKey, "AES")
        val plaintextBytes = aesDecrypt(ct, vkSpec, iv)
        Arrays.fill(iv, 0.toByte())
        return String(plaintextBytes, Charsets.UTF_8)
    }
}
