package com.example.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class PasswordEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val username: String,
    val password: String,
    val url: String = "",
    val category: String = "other", // bank, email, social, work, shopping, other
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val createdAt: String,
    val updatedAt: String,
    val passwordUpdatedAt: String
)

@Serializable
data class Tombstone(
    val id: String,
    val deletedAt: String
)

@Serializable
data class VaultSettings(
    val autoLockSeconds: Int = 300, // 30s, 1m, 2m, 5m, 10m, 15m, 30m, 0 (never)
    val defaultGeneratorLength: Int = 16,
    val theme: String = "system", // light, dark, system
    val language: String = "bn", // bn, en
    val syncWifiOnly: Boolean = false,
    val syncEnabled: Boolean = true,
    val biometricEnabled: Boolean = false,
    val pinEnabled: Boolean = false
)

@Serializable
data class VaultContainer(
    val version: Int = 1,
    val salt: String, // Base64 encoded
    val iv: String, // Base64 encoded
    val ciphertext: String, // Base64 encoded encrypted payload
    val iterations: Int = 310000
)

@Serializable
data class VaultPayload(
    val entries: List<PasswordEntry>,
    val settings: VaultSettings,
    val verificationToken: String = "PASSWORD_VAULT_VERIFIED",
    val tombstones: List<Tombstone> = emptyList()
)
