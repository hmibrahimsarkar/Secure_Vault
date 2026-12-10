package com.example.data

import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object BackupManager {
    private val json = Json { ignoreUnknownKeys = true }

    fun exportBackup(entries: List<PasswordEntry>, settings: VaultSettings, backupPassword: CharArray): String {
        val payload = VaultPayload(entries = entries, settings = settings, verificationToken = "BACKUP_VERIFIED")
        val payloadJson = json.encodeToString(payload)

        val salt = CryptoManager.generateSalt()
        val iv = CryptoManager.generateIv()
        val key = CryptoManager.deriveKey(backupPassword, salt, 310000)
        val ciphertext = CryptoManager.encrypt(payloadJson, key, iv)

        val container = VaultContainer(
            version = 1,
            salt = Base64.encodeToString(salt, Base64.NO_WRAP),
            iv = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertext = ciphertext,
            iterations = 310000
        )
        return json.encodeToString(container)
    }

    fun importBackup(containerJson: String, backupPassword: CharArray): VaultPayload {
        val container = json.decodeFromString<VaultContainer>(containerJson)
        val salt = Base64.decode(container.salt, Base64.NO_WRAP)
        val iv = Base64.decode(container.iv, Base64.NO_WRAP)
        val key = CryptoManager.deriveKey(backupPassword, salt, container.iterations)
        val decryptedJson = CryptoManager.decrypt(container.ciphertext, key, iv)
        val payload = json.decodeFromString<VaultPayload>(decryptedJson)
        if (payload.verificationToken != "BACKUP_VERIFIED" && payload.verificationToken != "PASSWORD_VAULT_VERIFIED") {
            throw IllegalArgumentException("Invalid backup verification token")
        }
        return payload
    }
}
