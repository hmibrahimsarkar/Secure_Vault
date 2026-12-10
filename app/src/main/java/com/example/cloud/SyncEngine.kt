package com.example.cloud

import android.content.Context
import com.example.crypto.VaultEnvelope
import com.example.crypto.VaultKeyManager
import com.example.data.PasswordEntry
import com.example.data.SyncLocalState
import com.example.data.Tombstone
import com.example.data.VaultPayload
import com.example.data.VaultStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Arrays

@Serializable
data class SyncMergeSummary(
    val addedCount: Int = 0,
    val updatedCount: Int = 0,
    val deletedCount: Int = 0,
    val conflictsResolvedCount: Int = 0,
    val messageEn: String = "",
    val messageBn: String = ""
)

sealed interface SyncStatus {
    data object Idle : SyncStatus
    data object Syncing : SyncStatus
    data class Synced(val timeMillis: Long, val summary: SyncMergeSummary? = null) : SyncStatus
    data class Error(val messageEn: String, val messageBn: String) : SyncStatus
}

sealed class SyncResult {
    data class Success(val summary: SyncMergeSummary) : SyncResult()
    data object NoChange : SyncResult()
    data class Error(val error: CloudError) : SyncResult()
}

class SyncEngine(
    private val storage: VaultStorage,
    private val driveRepository: DriveRepository,
    private val nowProvider: () -> Instant = { Instant.now() }
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()

    private val _syncStatus = MutableStateFlow<SyncStatus>(
        storage.readSyncState().let { state ->
            if (state.lastSyncTime > 0) SyncStatus.Synced(state.lastSyncTime) else SyncStatus.Idle
        }
    )
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    @Volatile
    private var activeVaultKey: ByteArray? = null

    fun setActiveVaultKey(key: ByteArray) {
        activeVaultKey = key.copyOf()
    }

    fun getActiveVaultKey(): ByteArray? = activeVaultKey?.copyOf()

    fun clearActiveVaultKey() {
        activeVaultKey?.let { Arrays.fill(it, 0.toByte()) }
        activeVaultKey = null
    }

    fun saveAccessToken(token: String?) {
        storage.saveSavedAccessToken(token)
    }

    fun getSavedAccessToken(): String? = storage.getSavedAccessToken()

    /**
     * Core synchronization algorithm between local vault and Google Drive appDataFolder.
     */
    suspend fun performSync(accessToken: String, vaultKey: ByteArray): SyncResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            _syncStatus.value = SyncStatus.Syncing
            try {
                var syncState = storage.readSyncState()
                val localEnvelopeJson = storage.readVaultEnvelopeJson()
                    ?: throw CloudError.UnknownError("Local vault not initialized")

                // Step 1: Fetch remote metadata. If none exists, upload and store remoteFileId.
                var remoteFileId = syncState.remoteFileId
                if (remoteFileId == null) {
                    remoteFileId = driveRepository.findVaultFile(accessToken)
                    if (remoteFileId != null) {
                        syncState = syncState.copy(remoteFileId = remoteFileId)
                        storage.saveSyncState(syncState)
                    }
                }

                if (remoteFileId == null) {
                    // None exists remotely: upload local vault as new remote file
                    val uploadResult = driveRepository.uploadVault(
                        accessToken = accessToken,
                        bytes = localEnvelopeJson.toByteArray(Charsets.UTF_8)
                    )
                    val newHeadRev = uploadResult.headRevisionId ?: "rev_initial"
                    val newFileId = uploadResult.id ?: "vault.enc"
                    val syncTime = nowProvider().toEpochMilli()

                    syncState = syncState.copy(
                        remoteFileId = newFileId,
                        lastSyncedHeadRevisionId = newHeadRev,
                        lastSyncedRevision = syncState.revision,
                        isDirty = false,
                        lastSyncTime = syncTime
                    )
                    storage.saveSyncState(syncState)

                    val summary = SyncMergeSummary(
                        messageEn = "Vault initialized on Google Drive.",
                        messageBn = "গুগল ড্রাইভে ভল্ট আপলোড করা হয়েছে।"
                    )
                    _syncStatus.value = SyncStatus.Synced(syncTime, summary)
                    return@withContext SyncResult.Success(summary)
                }

                // Remote file exists: fetch remote metadata (headRevisionId and modifiedTime)
                val remoteMeta = driveRepository.getRemoteMetadata(accessToken, remoteFileId)
                val remoteHeadRev = remoteMeta.headRevisionId
                val remoteChanged = (remoteHeadRev != null && remoteHeadRev != syncState.lastSyncedHeadRevisionId)
                val localDirty = syncState.isDirty

                // Step 2: If remote headRevisionId equals the last one we synced and local is not dirty, do nothing.
                if (!remoteChanged && !localDirty) {
                    val syncTime = if (syncState.lastSyncTime > 0) syncState.lastSyncTime else nowProvider().toEpochMilli()
                    _syncStatus.value = SyncStatus.Synced(syncTime, null)
                    return@withContext SyncResult.NoChange
                }

                // Step 3: If remote changed and local is not dirty, download, verify it decrypts, replace local.
                if (remoteChanged && !localDirty) {
                    val remoteBytes = driveRepository.downloadVault(accessToken, remoteFileId)
                    val remoteEnvelopeJson = String(remoteBytes, Charsets.UTF_8)

                    // Verify it decrypts
                    val remoteEnvelope = json.decodeFromString<VaultEnvelope>(remoteEnvelopeJson)
                    val decrypted = VaultKeyManager.decryptVault(remoteEnvelope.vault, vaultKey)
                    val remotePayload = json.decodeFromString<VaultPayload>(decrypted)
                    if (remotePayload.verificationToken != "PASSWORD_VAULT_VERIFIED") {
                        throw CloudError.UnknownError("Decryption verification failed")
                    }

                    // Replace local
                    storage.saveVaultEnvelopeJson(remoteEnvelopeJson)
                    val syncTime = nowProvider().toEpochMilli()
                    syncState = syncState.copy(
                        lastSyncedHeadRevisionId = remoteHeadRev,
                        lastSyncedRevision = syncState.revision,
                        isDirty = false,
                        lastSyncTime = syncTime
                    )
                    storage.saveSyncState(syncState)

                    val summary = SyncMergeSummary(
                        messageEn = "Remote changes downloaded and applied.",
                        messageBn = "রিমোট পরিবর্তন ডাউনলোড করে প্রয়োগ করা হয়েছে।"
                    )
                    _syncStatus.value = SyncStatus.Synced(syncTime, summary)
                    return@withContext SyncResult.Success(summary)
                }

                // Step 4: If both changed, download remote, decrypt, merge entries by id keeping the newer updatedAt,
                // add entries that exist on only one side, save locally, then upload the merged result.
                if (remoteChanged && localDirty) {
                    val remoteBytes = driveRepository.downloadVault(accessToken, remoteFileId)
                    val remoteEnvelopeJson = String(remoteBytes, Charsets.UTF_8)
                    val remoteEnvelope = json.decodeFromString<VaultEnvelope>(remoteEnvelopeJson)
                    val decryptedRemote = VaultKeyManager.decryptVault(remoteEnvelope.vault, vaultKey)
                    val remotePayload = json.decodeFromString<VaultPayload>(decryptedRemote)

                    val localEnvelope = json.decodeFromString<VaultEnvelope>(localEnvelopeJson)
                    val decryptedLocal = VaultKeyManager.decryptVault(localEnvelope.vault, vaultKey)
                    val localPayload = json.decodeFromString<VaultPayload>(decryptedLocal)

                    val (mergedPayload, summary) = mergeVaultPayloads(localPayload, remotePayload, nowProvider())
                    val mergedPayloadJson = json.encodeToString(mergedPayload)

                    // Re-encrypt merged payload with vaultKey
                    val newVaultCipher = VaultKeyManager.encryptVault(mergedPayloadJson, vaultKey)
                    val mergedEnvelope = localEnvelope.copy(vault = newVaultCipher)
                    val mergedEnvelopeJson = json.encodeToString(mergedEnvelope)

                    // Save locally
                    storage.saveVaultEnvelopeJson(mergedEnvelopeJson)
                    val newRevision = syncState.revision + 1

                    // Upload merged result
                    val uploadResult = driveRepository.uploadVault(
                        accessToken = accessToken,
                        bytes = mergedEnvelopeJson.toByteArray(Charsets.UTF_8),
                        existingFileId = remoteFileId
                    )

                    // Step 6: Store the new headRevisionId and clear dirty
                    val finalHeadRev = uploadResult.headRevisionId ?: remoteHeadRev ?: "rev_merged"
                    val syncTime = nowProvider().toEpochMilli()
                    syncState = syncState.copy(
                        revision = newRevision,
                        lastSyncedRevision = newRevision,
                        lastSyncedHeadRevisionId = finalHeadRev,
                        isDirty = false,
                        lastSyncTime = syncTime
                    )
                    storage.saveSyncState(syncState)

                    _syncStatus.value = SyncStatus.Synced(syncTime, summary)
                    return@withContext SyncResult.Success(summary)
                }

                // Step 5: If only local changed, upload.
                if (!remoteChanged && localDirty) {
                    val uploadResult = driveRepository.uploadVault(
                        accessToken = accessToken,
                        bytes = localEnvelopeJson.toByteArray(Charsets.UTF_8),
                        existingFileId = remoteFileId
                    )

                    // Step 6: Store the new headRevisionId and clear dirty
                    val finalHeadRev = uploadResult.headRevisionId ?: remoteHeadRev ?: "rev_local"
                    val syncTime = nowProvider().toEpochMilli()
                    syncState = syncState.copy(
                        lastSyncedRevision = syncState.revision,
                        lastSyncedHeadRevisionId = finalHeadRev,
                        isDirty = false,
                        lastSyncTime = syncTime
                    )
                    storage.saveSyncState(syncState)

                    val summary = SyncMergeSummary(
                        messageEn = "Local changes synced to Google Drive.",
                        messageBn = "লোকাল পরিবর্তন গুগল ড্রাইভে সিঙ্ক করা হয়েছে।"
                    )
                    _syncStatus.value = SyncStatus.Synced(syncTime, summary)
                    return@withContext SyncResult.Success(summary)
                }

                return@withContext SyncResult.NoChange
            } catch (e: CloudError) {
                _syncStatus.value = SyncStatus.Error(e.messageEn, e.messageBn)
                return@withContext SyncResult.Error(e)
            } catch (e: Exception) {
                val err = CloudError.UnknownError(e.message)
                _syncStatus.value = SyncStatus.Error(err.messageEn, err.messageBn)
                return@withContext SyncResult.Error(err)
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: SyncEngine? = null

        fun getInstance(context: Context): SyncEngine {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SyncEngine(
                    storage = VaultStorage(context.applicationContext),
                    driveRepository = DriveRepository()
                ).also { INSTANCE = it }
            }
        }

        fun mergeVaultPayloads(
            localPayload: VaultPayload,
            remotePayload: VaultPayload,
            now: Instant
        ): Pair<VaultPayload, SyncMergeSummary> {
            val ninetyDaysAgo = now.minus(90, ChronoUnit.DAYS)

            // Prune tombstones older than 90 days
            val validLocalTombstones = localPayload.tombstones.filter {
                try { Instant.parse(it.deletedAt).isAfter(ninetyDaysAgo) } catch (e: Exception) { false }
            }
            val validRemoteTombstones = remotePayload.tombstones.filter {
                try { Instant.parse(it.deletedAt).isAfter(ninetyDaysAgo) } catch (e: Exception) { false }
            }

            val localTombstoneMap = validLocalTombstones.associateBy { it.id }
            val remoteTombstoneMap = validRemoteTombstones.associateBy { it.id }

            val localEntryMap = localPayload.entries.associateBy { it.id }
            val remoteEntryMap = remotePayload.entries.associateBy { it.id }

            val allIds = (localEntryMap.keys + remoteEntryMap.keys + localTombstoneMap.keys + remoteTombstoneMap.keys).toSet()

            val mergedEntries = mutableListOf<PasswordEntry>()
            val mergedTombstones = mutableMapOf<String, Tombstone>()

            var addedCount = 0
            var updatedCount = 0
            var deletedCount = 0
            var conflictsResolvedCount = 0

            for (id in allIds) {
                val localEntry = localEntryMap[id]
                val remoteEntry = remoteEntryMap[id]
                val localDel = localTombstoneMap[id]
                val remoteDel = remoteTombstoneMap[id]

                val localUpdatedTime = localEntry?.let { try { Instant.parse(it.updatedAt) } catch (e: Exception) { Instant.EPOCH } }
                val remoteUpdatedTime = remoteEntry?.let { try { Instant.parse(it.updatedAt) } catch (e: Exception) { Instant.EPOCH } }
                val localDelTime = localDel?.let { try { Instant.parse(it.deletedAt) } catch (e: Exception) { Instant.EPOCH } }
                val remoteDelTime = remoteDel?.let { try { Instant.parse(it.deletedAt) } catch (e: Exception) { Instant.EPOCH } }

                val latestDelTime = when {
                    localDelTime != null && remoteDelTime != null -> maxOf(localDelTime, remoteDelTime)
                    localDelTime != null -> localDelTime
                    else -> remoteDelTime
                }
                val latestTombstone = when {
                    localDelTime != null && remoteDelTime != null -> if (localDelTime >= remoteDelTime) localDel else remoteDel
                    localDel != null -> localDel
                    else -> remoteDel
                }

                if (latestDelTime != null) {
                    val bestEntry = when {
                        localUpdatedTime != null && remoteUpdatedTime != null -> {
                            if (remoteUpdatedTime > localUpdatedTime) remoteEntry else localEntry
                        }
                        localEntry != null -> localEntry
                        else -> remoteEntry
                    }
                    val bestUpdatedTime = bestEntry?.let { try { Instant.parse(it.updatedAt) } catch (e: Exception) { Instant.EPOCH } }

                    if (bestEntry != null && bestUpdatedTime != null && bestUpdatedTime.isAfter(latestDelTime)) {
                        // Conflict resolution: Edit is newer than deletion! Edit wins.
                        mergedEntries.add(bestEntry)
                        conflictsResolvedCount++
                        if (localEntry == null || remoteUpdatedTime?.isAfter(localUpdatedTime ?: Instant.EPOCH) == true) {
                            updatedCount++
                        }
                    } else {
                        // Deletion is newer or equal: Deletion wins!
                        latestTombstone?.let { mergedTombstones[id] = it }
                        if (localEntry != null || remoteEntry != null) {
                            deletedCount++
                            if ((localEntry != null && remoteDel != null) || (remoteEntry != null && localDel != null)) {
                                conflictsResolvedCount++
                            }
                        }
                    }
                } else {
                    // No deletions for this entry
                    if (localEntry != null && remoteEntry != null) {
                        if (remoteUpdatedTime != null && localUpdatedTime != null && remoteUpdatedTime.isAfter(localUpdatedTime)) {
                            mergedEntries.add(remoteEntry)
                            updatedCount++
                        } else {
                            mergedEntries.add(localEntry)
                        }
                    } else if (remoteEntry != null) {
                        mergedEntries.add(remoteEntry)
                        addedCount++
                    } else if (localEntry != null) {
                        mergedEntries.add(localEntry)
                    }
                }
            }

            val mergedPayload = VaultPayload(
                entries = mergedEntries,
                settings = localPayload.settings,
                verificationToken = "PASSWORD_VAULT_VERIFIED",
                tombstones = mergedTombstones.values.toList()
            )

            val summaryEn = buildString {
                append("Sync completed.")
                if (addedCount > 0 || updatedCount > 0 || deletedCount > 0 || conflictsResolvedCount > 0) {
                    append(" Details: ")
                    val parts = mutableListOf<String>()
                    if (addedCount > 0) parts.add("$addedCount added")
                    if (updatedCount > 0) parts.add("$updatedCount updated")
                    if (deletedCount > 0) parts.add("$deletedCount deleted")
                    if (conflictsResolvedCount > 0) parts.add("$conflictsResolvedCount conflict(s) resolved")
                    append(parts.joinToString(", "))
                } else {
                    append(" All entries were already up to date.")
                }
            }

            val summaryBn = buildString {
                append("সিঙ্ক সম্পন্ন হয়েছে।")
                if (addedCount > 0 || updatedCount > 0 || deletedCount > 0 || conflictsResolvedCount > 0) {
                    append(" বিবরণ: ")
                    val parts = mutableListOf<String>()
                    if (addedCount > 0) parts.add("$addedCount টি যোগ করা হয়েছে")
                    if (updatedCount > 0) parts.add("$updatedCount টি আপডেট হয়েছে")
                    if (deletedCount > 0) parts.add("$deletedCount টি মুছে ফেলা হয়েছে")
                    if (conflictsResolvedCount > 0) parts.add("$conflictsResolvedCount টি দ্বন্দ্ব সমাধান হয়েছে")
                    append(parts.joinToString(", "))
                } else {
                    append(" সকল এন্ট্রি আপ-টু-ডেট রয়েছে।")
                }
            }

            val summary = SyncMergeSummary(
                addedCount = addedCount,
                updatedCount = updatedCount,
                deletedCount = deletedCount,
                conflictsResolvedCount = conflictsResolvedCount,
                messageEn = summaryEn,
                messageBn = summaryBn
            )

            return Pair(mergedPayload, summary)
        }
    }
}
