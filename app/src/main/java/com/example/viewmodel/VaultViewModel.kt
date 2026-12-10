package com.example.viewmodel

import android.app.Application
import android.os.CountDownTimer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.GoogleAuthManager
import com.example.cloud.DriveRepository
import com.example.cloud.SyncEngine
import com.example.cloud.SyncResult
import com.example.cloud.SyncStatus
import com.example.cloud.SyncWorker
import com.example.crypto.VaultKeyManager
import com.example.data.*
import com.example.security.PinManager
import com.example.security.RecoveryManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

sealed interface VaultState {
    data object Loading : VaultState
    data object SetupRequired : VaultState
    data object Locked : VaultState
    data class ShowRecoveryKey(val recoveryKeyBytes: ByteArray) : VaultState
    data class Unlocked(
        val entries: List<PasswordEntry>,
        val settings: VaultSettings
    ) : VaultState
}

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = VaultStorage(application)
    private val json = Json { ignoreUnknownKeys = true }

    private val _vaultState = MutableStateFlow<VaultState>(VaultState.Loading)
    val vaultState: StateFlow<VaultState> = _vaultState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _failedAttempts = MutableStateFlow(0)
    val failedAttempts: StateFlow<Int> = _failedAttempts.asStateFlow()

    private val _lockoutSecondsRemaining = MutableStateFlow(0)
    val lockoutSecondsRemaining: StateFlow<Int> = _lockoutSecondsRemaining.asStateFlow()

    private val _lockReason = MutableStateFlow(LockReason.NONE)
    val lockReason: StateFlow<LockReason> = _lockReason.asStateFlow()

    var isColdStart: Boolean = true
        private set

    var isMasterPasswordChanged: Boolean = false
        private set

    private var currentVk: ByteArray? = null
    private var currentPayload: VaultPayload? = null
    private var lockoutTimer: CountDownTimer? = null
    private var tempRecoveryKeyBytes: ByteArray? = null

    init {
        checkVaultStatus()
    }

    fun checkVaultStatus() {
        viewModelScope.launch {
            if (!storage.hasVault()) {
                _vaultState.value = VaultState.SetupRequired
            } else {
                _vaultState.value = VaultState.Locked
            }
        }
    }

    fun setupVault(password: CharArray) {
        viewModelScope.launch {
            _isBusy.value = true
            withContext(Dispatchers.Default) {
                val recoveryKeyBytes = RecoveryManager.generateRecoveryKeyBytes()
                tempRecoveryKeyBytes = recoveryKeyBytes
                val payload = VaultPayload(
                    entries = emptyList(),
                    settings = VaultSettings()
                )
                currentPayload = payload
                val payloadJson = json.encodeToString(payload)
                
                val envelopeJson = VaultKeyManager.createNewVault(password, recoveryKeyBytes, payloadJson)
                storage.saveVaultEnvelopeJson(envelopeJson)
                storage.recordLocalSave()
            }
            _isBusy.value = false
            _vaultState.value = VaultState.ShowRecoveryKey(tempRecoveryKeyBytes!!)
        }
    }

    val syncStatus: StateFlow<SyncStatus> = SyncEngine.getInstance(application).syncStatus

    fun finishSetupAfterRecoveryConfirmation() {
        val payload = currentPayload ?: VaultPayload(emptyList(), VaultSettings())
        _vaultState.value = VaultState.Unlocked(payload.entries, payload.settings)
        tempRecoveryKeyBytes = null
    }

    fun unlockVault(password: CharArray, onResult: (Boolean, String?) -> Unit) {
        if (_lockoutSecondsRemaining.value > 0) {
            onResult(false, "Locked out")
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext null
                    val vk = VaultKeyManager.unlockWithMaster(envelopeJson, password)
                    val envelope = json.decodeFromString<com.example.crypto.VaultEnvelope>(envelopeJson)
                    val decryptedVault = VaultKeyManager.decryptVault(envelope.vault, vk)
                    val payload = json.decodeFromString<VaultPayload>(decryptedVault)
                    Pair(vk, payload)
                } catch (e: Exception) {
                    null
                }
            }

            _isBusy.value = false
            if (result != null) {
                _failedAttempts.value = 0
                currentVk = result.first
                currentPayload = result.second
                pinManager.recordMasterUnlock()
                isColdStart = false
                isMasterPasswordChanged = false
                _lockReason.value = LockReason.NONE
                storage.saveCachedSettings(result.second.settings)
                SyncEngine.getInstance(getApplication()).setActiveVaultKey(result.first)
                _vaultState.value = VaultState.Unlocked(result.second.entries, result.second.settings)
                onResult(true, null)
            } else {
                val attempts = _failedAttempts.value + 1
                _failedAttempts.value = attempts
                if (attempts >= 3) {
                    val delaySecs = minOf(60, (1 shl (attempts - 3)) * 2)
                    startLockoutTimer(delaySecs)
                }
                onResult(false, "error_wrong_password")
            }
        }
    }

    fun unlockVaultWithPin(pin: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                try {
                    val vk = pinManager.unlockWithPin(pin) ?: return@withContext null
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext null
                    val envelope = json.decodeFromString<com.example.crypto.VaultEnvelope>(envelopeJson)
                    val decryptedVault = VaultKeyManager.decryptVault(envelope.vault, vk)
                    val payload = json.decodeFromString<VaultPayload>(decryptedVault)
                    Pair(vk, payload)
                } catch (e: Exception) {
                    null
                }
            }
            _isBusy.value = false
            if (result != null) {
                _failedAttempts.value = 0
                currentVk = result.first
                currentPayload = result.second
                isColdStart = false
                _lockReason.value = LockReason.NONE
                storage.saveCachedSettings(result.second.settings)
                SyncEngine.getInstance(getApplication()).setActiveVaultKey(result.first)
                _vaultState.value = VaultState.Unlocked(result.second.entries, result.second.settings)
                onResult(true, null)
            } else {
                onResult(false, "error_wrong_pin")
            }
        }
    }

    fun unlockVaultWithBiometric(onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = withContext(Dispatchers.Default) {
                try {
                    val vk = pinManager.unlockWithBiometric() ?: return@withContext null
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext null
                    val envelope = json.decodeFromString<com.example.crypto.VaultEnvelope>(envelopeJson)
                    val decryptedVault = VaultKeyManager.decryptVault(envelope.vault, vk)
                    val payload = json.decodeFromString<VaultPayload>(decryptedVault)
                    Pair(vk, payload)
                } catch (e: Exception) {
                    null
                }
            }
            _isBusy.value = false
            if (result != null) {
                _failedAttempts.value = 0
                currentVk = result.first
                currentPayload = result.second
                isColdStart = false
                _lockReason.value = LockReason.NONE
                storage.saveCachedSettings(result.second.settings)
                SyncEngine.getInstance(getApplication()).setActiveVaultKey(result.first)
                _vaultState.value = VaultState.Unlocked(result.second.entries, result.second.settings)
                onResult(true, null)
            } else {
                onResult(false, "biometric_auth_failed")
            }
        }
    }

    fun unlockVaultWithRecoveryKey(recoveryKeyBytes: ByteArray, onResult: (Boolean, ByteArray?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val vk = withContext(Dispatchers.Default) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext null
                    VaultKeyManager.unlockWithRecovery(envelopeJson, recoveryKeyBytes)
                } catch (e: Exception) {
                    null
                }
            }
            _isBusy.value = false
            if (vk != null) {
                onResult(true, vk)
            } else {
                onResult(false, null)
            }
        }
    }

    fun resetMasterPasswordWithRecoveredVk(newMaster: CharArray, vk: ByteArray, onNewRecoveryGenerated: (ByteArray) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val newRecoveryBytes = withContext(Dispatchers.Default) {
                val recoveryBytes = RecoveryManager.generateRecoveryKeyBytes()
                val payload = currentPayload ?: VaultPayload(emptyList(), VaultSettings())
                val payloadJson = json.encodeToString(payload)
                val envelopeJson = VaultKeyManager.createNewVault(newMaster, recoveryBytes, payloadJson)
                storage.saveVaultEnvelopeJson(envelopeJson)
                currentVk = vk
                currentPayload = payload
                recoveryBytes
            }
            _isBusy.value = false
            _vaultState.value = VaultState.Unlocked(currentPayload!!.entries, currentPayload!!.settings)
            onNewRecoveryGenerated(newRecoveryBytes)
        }
    }

    private fun startLockoutTimer(seconds: Int) {
        lockoutTimer?.cancel()
        _lockoutSecondsRemaining.value = seconds
        lockoutTimer = object : CountDownTimer((seconds * 1000).toLong(), 1000) {
            override fun onTick(millisUntilFinished: Long) {
                _lockoutSecondsRemaining.value = (millisUntilFinished / 1000).toInt()
            }
            override fun onFinish() {
                _lockoutSecondsRemaining.value = 0
            }
        }.start()
    }

    fun lockVault(reason: LockReason = LockReason.MANUAL) {
        currentVk?.let { java.util.Arrays.fill(it, 0.toByte()) }
        currentVk = null
        currentPayload = null
        _lockReason.value = reason
        SyncEngine.getInstance(getApplication()).clearActiveVaultKey()
        _vaultState.value = VaultState.Locked
    }

    private var lastInteractionTime = System.currentTimeMillis()

    fun recordInteraction() {
        lastInteractionTime = System.currentTimeMillis()
    }

    fun getEffectiveSettings(): VaultSettings {
        return currentPayload?.settings ?: storage.readCachedSettings()
    }

    fun checkAutoLockOnResume() {
        val timeoutSecs = getEffectiveSettings().autoLockSeconds
        if (timeoutSecs > 0) {
            val elapsedSecs = (System.currentTimeMillis() - lastInteractionTime) / 1000
            if (elapsedSecs >= timeoutSecs) {
                lockVault(LockReason.AUTO_LOCK)
            }
        }
        lastInteractionTime = System.currentTimeMillis()
    }

    private fun saveVaultState() {
        val vk = currentVk ?: return
        val payload = currentPayload ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val envelopeJson = storage.readVaultEnvelopeJson() ?: return@launch
            val envelope = json.decodeFromString<com.example.crypto.VaultEnvelope>(envelopeJson)
            val payloadJson = json.encodeToString(payload)
            val newVaultCipher = VaultKeyManager.encryptVault(payloadJson, vk)
            val updatedEnvelope = envelope.copy(vault = newVaultCipher)
            storage.saveVaultEnvelopeJson(json.encodeToString(updatedEnvelope))
            storage.recordLocalSave()
            SyncWorker.enqueueOneTimeSync(getApplication(), payload.settings.syncWifiOnly)
        }
    }

    fun addEntry(
        title: String,
        username: String,
        password: String,
        url: String,
        category: String,
        notes: String,
        tags: List<String>
    ) {
        val payload = currentPayload ?: return
        val now = Instant.now().toString()
        val newEntry = PasswordEntry(
            title = title,
            username = username,
            password = password,
            url = url,
            category = category,
            notes = notes,
            tags = tags,
            createdAt = now,
            updatedAt = now,
            passwordUpdatedAt = now
        )
        val updatedEntries = payload.entries + newEntry
        currentPayload = payload.copy(entries = updatedEntries)
        saveVaultState()
        _vaultState.value = VaultState.Unlocked(updatedEntries, payload.settings)
    }

    fun updateEntry(
        id: String,
        title: String,
        username: String,
        password: String,
        url: String,
        category: String,
        notes: String,
        tags: List<String>
    ) {
        val payload = currentPayload ?: return
        val now = Instant.now().toString()
        val existing = payload.entries.find { it.id == id }
        val passwordChanged = existing?.password != password

        val updatedEntries = payload.entries.map { entry ->
            if (entry.id == id) {
                entry.copy(
                    title = title,
                    username = username,
                    password = password,
                    url = url,
                    category = category,
                    notes = notes,
                    tags = tags,
                    updatedAt = now,
                    passwordUpdatedAt = if (passwordChanged) now else entry.passwordUpdatedAt
                )
            } else {
                entry
            }
        }
        currentPayload = payload.copy(entries = updatedEntries)
        saveVaultState()
        _vaultState.value = VaultState.Unlocked(updatedEntries, payload.settings)
    }

    fun deleteEntry(id: String) {
        val payload = currentPayload ?: return
        val now = Instant.now().toString()
        val updatedEntries = payload.entries.filter { it.id != id }
        val newTombstone = Tombstone(id = id, deletedAt = now)
        val updatedTombstones = payload.tombstones.filter { it.id != id } + newTombstone
        currentPayload = payload.copy(entries = updatedEntries, tombstones = updatedTombstones)
        saveVaultState()
        _vaultState.value = VaultState.Unlocked(updatedEntries, payload.settings)
    }

    fun duplicateEntry(entry: PasswordEntry) {
        val payload = currentPayload ?: return
        val now = Instant.now().toString()
        val duplicated = entry.copy(
            id = java.util.UUID.randomUUID().toString(),
            title = "${entry.title} (copy)",
            createdAt = now,
            updatedAt = now,
            passwordUpdatedAt = now
        )
        val updatedEntries = payload.entries + duplicated
        currentPayload = payload.copy(entries = updatedEntries)
        saveVaultState()
        _vaultState.value = VaultState.Unlocked(updatedEntries, payload.settings)
    }

    fun updateSettings(settings: VaultSettings) {
        val payload = currentPayload ?: return
        currentPayload = payload.copy(settings = settings)
        storage.saveCachedSettings(settings)
        saveVaultState()
        _vaultState.value = VaultState.Unlocked(payload.entries, settings)
    }

    fun setBiometricEnabled(enabled: Boolean): Boolean {
        val payload = currentPayload ?: return false
        if (enabled && (!pinManager.isPinConfigured() || !pinManager.hasBiometricKey())) {
            return false
        }
        updateSettings(payload.settings.copy(biometricEnabled = enabled))
        return true
    }

    fun changeMasterPassword(currentPass: CharArray, newPass: CharArray, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val success = withContext(Dispatchers.Default) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext false
                    val newEnvelopeJson = VaultKeyManager.rewrapWithNewMaster(envelopeJson, currentPass, newPass)
                    storage.saveVaultEnvelopeJson(newEnvelopeJson)
                    true
                } catch (e: Exception) {
                    false
                }
            }
            _isBusy.value = false
            if (success) {
                isMasterPasswordChanged = true
                onResult(true, null)
            } else {
                onResult(false, "error_wrong_current_password")
            }
        }
    }

    fun exportVaultBackup(backupPass: CharArray): String? {
        val payload = currentPayload ?: return null
        return BackupManager.exportBackup(payload.entries, payload.settings, backupPass)
    }

    fun importVaultBackup(backupJson: String, backupPass: CharArray, replace: Boolean, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val success = withContext(Dispatchers.Default) {
                try {
                    val importedPayload = BackupManager.importBackup(backupJson, backupPass)
                    val payload = currentPayload ?: return@withContext false

                    val mergedEntries = if (replace) {
                        importedPayload.entries
                    } else {
                        val existingMap = payload.entries.associateBy { it.id }.toMutableMap()
                        for (imp in importedPayload.entries) {
                            val existing = existingMap[imp.id]
                            if (existing == null) {
                                existingMap[imp.id] = imp
                            } else {
                                val impTime = Instant.parse(imp.updatedAt)
                                val extTime = Instant.parse(existing.updatedAt)
                                if (impTime.isAfter(extTime)) {
                                    existingMap[imp.id] = imp
                                }
                            }
                        }
                        existingMap.values.toList()
                    }

                    val updatedPayload = payload.copy(entries = mergedEntries)
                    currentPayload = updatedPayload
                    saveVaultState()
                    _vaultState.value = VaultState.Unlocked(updatedPayload.entries, updatedPayload.settings)
                    true
                } catch (e: Exception) {
                    false
                }
            }
            if (success) {
                onResult(true, null)
            } else {
                onResult(false, "error_invalid_backup")
            }
        }
    }

    fun triggerSync(accessToken: String, onComplete: ((SyncResult) -> Unit)? = null) {
        val vk = currentVk ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val result = SyncEngine.getInstance(getApplication()).performSync(accessToken, vk)
            _isBusy.value = false
            if (result is SyncResult.Success) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson()
                    if (envelopeJson != null) {
                        val envelope = json.decodeFromString<com.example.crypto.VaultEnvelope>(envelopeJson)
                        val decrypted = VaultKeyManager.decryptVault(envelope.vault, vk)
                        val payload = json.decodeFromString<VaultPayload>(decrypted)
                        currentPayload = payload
                        _vaultState.value = VaultState.Unlocked(payload.entries, payload.settings)
                    }
                } catch (e: Exception) {}
            }
            onComplete?.invoke(result)
        }
    }

    val pinManager = PinManager(application)
    val googleAuthManager = GoogleAuthManager(application)

    fun isPinConfigured(): Boolean = pinManager.isPinConfigured()

    fun hasBiometricKey(): Boolean = pinManager.hasBiometricKey()

    fun enablePinWithUnlockedVk(newPin: String): Boolean {
        val vk = currentVk ?: return false
        val success = pinManager.setPin(newPin, vk)
        if (success) {
            val payload = currentPayload
            if (payload != null) {
                val updatedSettings = payload.settings.copy(pinEnabled = true)
                updateSettings(updatedSettings)
            } else {
                val cached = storage.readCachedSettings()
                storage.saveCachedSettings(cached.copy(pinEnabled = true))
            }
        }
        return success
    }

    fun enablePin(masterPassword: CharArray, newPin: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext false
                    val vk = VaultKeyManager.unlockWithMaster(envelopeJson, masterPassword)
                    val success = pinManager.setPin(newPin, vk)
                    java.util.Arrays.fill(vk, 0.toByte())
                    success
                } catch (e: Exception) {
                    false
                }
            }
            if (result) {
                val payload = currentPayload
                if (payload != null) {
                    val updatedSettings = payload.settings.copy(pinEnabled = true)
                    updateSettings(updatedSettings)
                } else {
                    val cached = storage.readCachedSettings()
                    storage.saveCachedSettings(cached.copy(pinEnabled = true))
                }
                onResult(true, null)
            } else {
                onResult(false, "error_wrong_current_password")
            }
        }
    }

    fun disablePin(masterPassword: CharArray, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.Default) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext false
                    val vk = VaultKeyManager.unlockWithMaster(envelopeJson, masterPassword)
                    java.util.Arrays.fill(vk, 0.toByte())
                    pinManager.disablePin()
                } catch (e: Exception) {
                    false
                }
            }
            if (result) {
                val payload = currentPayload
                if (payload != null) {
                    val updatedSettings = payload.settings.copy(pinEnabled = false, biometricEnabled = false)
                    updateSettings(updatedSettings)
                } else {
                    val cached = storage.readCachedSettings()
                    storage.saveCachedSettings(cached.copy(pinEnabled = false, biometricEnabled = false))
                }
                onResult(true, null)
            } else {
                onResult(false, "error_wrong_current_password")
            }
        }
    }

    fun regenerateRecoveryKey(masterPassword: CharArray, onResult: (Boolean, ByteArray?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val (success, newKey) = withContext(Dispatchers.Default) {
                try {
                    val envelopeJson = storage.readVaultEnvelopeJson() ?: return@withContext Pair(false, null)
                    val newRecoveryKey = RecoveryManager.generateRecoveryKeyBytes()
                    val newEnvelopeJson = VaultKeyManager.rewrapWithNewRecoveryKey(envelopeJson, masterPassword, newRecoveryKey)
                    storage.saveVaultEnvelopeJson(newEnvelopeJson)
                    storage.recordLocalSave()
                    Pair(true, newRecoveryKey)
                } catch (e: Exception) {
                    Pair(false, null)
                }
            }
            _isBusy.value = false
            onResult(success, newKey)
        }
    }

    private val _isCloudConnected = MutableStateFlow(storage.getSavedAccessToken() != null)
    val isCloudConnected: StateFlow<Boolean> = _isCloudConnected.asStateFlow()

    fun getSavedAccessToken(): String? = storage.getSavedAccessToken()

    fun saveAccessToken(token: String?) {
        storage.saveSavedAccessToken(token)
        _isCloudConnected.value = token != null
    }

    fun signInGoogle(activity: android.app.Activity, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val driveRes = googleAuthManager.requestDriveScope(activity)
            _isBusy.value = false
            if (driveRes.isSuccess) {
                val token = driveRes.getOrNull()
                saveAccessToken(token)
                onResult(true, null)
            } else {
                val err = driveRes.exceptionOrNull()
                onResult(false, err?.message)
            }
        }
    }

    fun deleteCloudCopy(onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val token = storage.getSavedAccessToken()
            if (token == null) {
                _isBusy.value = false
                onResult(false, "No active cloud session")
                return@launch
            }
            val result = googleAuthManager.deleteCloudCopy(DriveRepository(), token)
            _isBusy.value = false
            if (result.isSuccess) {
                val syncState = storage.readSyncState()
                storage.saveSyncState(syncState.copy(remoteFileId = null, lastSyncedHeadRevisionId = null))
                onResult(true, null)
            } else {
                onResult(false, result.exceptionOrNull()?.message)
            }
        }
    }

    fun signOutGoogle(activity: android.app.Activity, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = googleAuthManager.signOut(activity)
            saveAccessToken(null)
            onResult(result.isSuccess)
        }
    }
}
