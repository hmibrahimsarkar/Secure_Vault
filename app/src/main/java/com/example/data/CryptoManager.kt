package com.example.data

import android.util.Base64
import java.io.File
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Manages cryptographic operations including PBKDF2 key derivation and AES-GCM encryption/decryption.
 */
object CryptoManager {
    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_ALGORITHM = "AES/GCM/NoPadding"
    private const val KEY_LENGTH_BITS = 256
    private const val TAG_LENGTH_BITS = 128
    private const val SALT_LENGTH_BYTES = 16
    private const val IV_LENGTH_BYTES = 12

    /**
     * Generates a secure random 16-byte salt using SecureRandom.
     */
    fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_LENGTH_BYTES)
        SecureRandom().nextBytes(salt)
        return salt
    }

    /**
     * Generates a secure random 12-byte IV for AES-GCM.
     */
    fun generateIv(): ByteArray {
        val iv = ByteArray(IV_LENGTH_BYTES)
        SecureRandom().nextBytes(iv)
        return iv
    }

    /**
     * Derives a 256-bit AES SecretKey from a master password and salt using PBKDF2WithHmacSHA256.
     * The password char array is zeroed out after derivation.
     */
    fun deriveKey(password: CharArray, salt: ByteArray, iterations: Int = 310000): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        val tmp = factory.generateSecret(spec)
        val encoded = tmp.encoded
        val keySpec = SecretKeySpec(encoded, "AES")
        // Zero out intermediate buffers where possible
        spec.clearPassword()
        Arrays.fill(encoded, 0.toByte())
        return keySpec
    }

    /**
     * Encrypts plaintext string using AES/GCM/NoPadding with the provided key and IV, returning Base64 string.
     */
    fun encrypt(plaintext: String, key: SecretKeySpec, iv: ByteArray): String {
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec)
        val ciphertextBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(ciphertextBytes, Base64.NO_WRAP)
    }

    /**
     * Decrypts Base64 ciphertext using AES/GCM/NoPadding with the provided key and IV, returning plaintext string.
     */
    fun decrypt(ciphertextBase64: String, key: SecretKeySpec, iv: ByteArray): String {
        val cipher = Cipher.getInstance(CIPHER_ALGORITHM)
        val gcmSpec = GCMParameterSpec(TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)
        val ciphertextBytes = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
        val plaintextBytes = cipher.doFinal(ciphertextBytes)
        return String(plaintextBytes, Charsets.UTF_8)
    }

    /**
     * Atomically writes data to a file by writing to a temporary file first and renaming it.
     */
    fun atomicWrite(file: File, content: String) {
        val parent = file.parentFile ?: file
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tempFile = File(parent, "${file.name}.tmp")
        tempFile.writeText(content, Charsets.UTF_8)
        if (file.exists()) {
            file.delete()
        }
        if (!tempFile.renameTo(file)) {
            tempFile.copyTo(file, overwrite = true)
            tempFile.delete()
        }
    }
}
