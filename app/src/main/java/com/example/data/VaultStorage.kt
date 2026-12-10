package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

private val Context.dataStore by preferencesDataStore(name = "vault_preferences")

@Serializable
data class SyncLocalState(
    val revision: Long = 0L,
    val lastSyncedRevision: Long = 0L,
    val remoteFileId: String? = null,
    val lastSyncedHeadRevisionId: String? = null,
    val isDirty: Boolean = false,
    val lastSyncTime: Long = 0L
)

class VaultStorage(private val context: Context) {
    private val vaultFile = File(context.filesDir, "vault_v2.json")
    private val legacyVaultFile = File(context.filesDir, "vault_v1.json")
    private val syncStateFile = File(context.filesDir, "sync_state.json")
    private val tokenFile = File(context.filesDir, "drive_token.dat")
    private val cachedSettingsFile = File(context.filesDir, "cached_settings.json")
    private val json = Json { ignoreUnknownKeys = true }

    fun hasVault(): Boolean = (vaultFile.exists() && vaultFile.length() > 0) || (legacyVaultFile.exists() && legacyVaultFile.length() > 0)

    fun saveCachedSettings(settings: VaultSettings) {
        CryptoManager.atomicWrite(cachedSettingsFile, json.encodeToString(settings))
    }

    fun readCachedSettings(): VaultSettings {
        if (!cachedSettingsFile.exists()) return VaultSettings()
        return try {
            json.decodeFromString<VaultSettings>(cachedSettingsFile.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            VaultSettings()
        }
    }

    fun readVaultEnvelopeJson(): String? {
        val file = if (vaultFile.exists() && vaultFile.length() > 0) {
            vaultFile
        } else if (legacyVaultFile.exists() && legacyVaultFile.length() > 0) {
            legacyVaultFile
        } else {
            return null
        }
        return try {
            file.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun saveVaultEnvelopeJson(jsonString: String) {
        CryptoManager.atomicWrite(vaultFile, jsonString)
    }

    fun deleteVault() {
        if (vaultFile.exists()) vaultFile.delete()
        if (legacyVaultFile.exists()) legacyVaultFile.delete()
        if (syncStateFile.exists()) syncStateFile.delete()
        if (tokenFile.exists()) tokenFile.delete()
    }

    fun readSyncState(): SyncLocalState {
        if (!syncStateFile.exists()) return SyncLocalState()
        return try {
            json.decodeFromString<SyncLocalState>(syncStateFile.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            SyncLocalState()
        }
    }

    fun saveSyncState(state: SyncLocalState) {
        CryptoManager.atomicWrite(syncStateFile, json.encodeToString(state))
    }

    fun recordLocalSave() {
        val current = readSyncState()
        saveSyncState(current.copy(revision = current.revision + 1, isDirty = true))
    }

    fun saveSavedAccessToken(token: String?) {
        if (token == null) {
            if (tokenFile.exists()) tokenFile.delete()
        } else {
            CryptoManager.atomicWrite(tokenFile, token)
        }
    }

    fun getSavedAccessToken(): String? {
        if (!tokenFile.exists()) return null
        return try {
            tokenFile.readText(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    // Preferences DataStore keys
    private object PreferencesKeys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME = stringPreferencesKey("app_theme")
        val AUTO_LOCK = stringPreferencesKey("auto_lock_minutes")
    }

    val languageFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PreferencesKeys.LANGUAGE] ?: "bn"
    }

    suspend fun setLanguage(lang: String) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.LANGUAGE] = lang
        }
    }

    val themeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[PreferencesKeys.THEME] ?: "system"
    }

    suspend fun setTheme(theme: String) {
        context.dataStore.edit { prefs ->
            prefs[PreferencesKeys.THEME] = theme
        }
    }
}
