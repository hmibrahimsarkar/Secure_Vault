package com.example.cloud

import android.content.ContextWrapper
import com.example.crypto.VaultKeyManager
import com.example.data.*
import com.example.security.RecoveryManager
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

class SyncEngineTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var mockWebServer: MockWebServer
    private lateinit var context: ContextWrapper
    private lateinit var storage: VaultStorage
    private lateinit var driveRepository: DriveRepository
    private lateinit var syncEngine: SyncEngine
    private val json = Json { ignoreUnknownKeys = true }

    private val masterPassword = "TestMasterPassword123!".toCharArray()
    private lateinit var recoveryKey: ByteArray
    private lateinit var vaultKey: ByteArray

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
        val baseUrl = mockWebServer.url("/").toString()

        val filesDir = temporaryFolder.newFolder("files")
        context = object : ContextWrapper(null) {
            override fun getFilesDir(): File = filesDir
            override fun getApplicationContext() = this
        }

        storage = VaultStorage(context)
        driveRepository = DriveRepository(baseUrl)
        syncEngine = SyncEngine(storage, driveRepository)

        recoveryKey = RecoveryManager.generateRecoveryKeyBytes()
        val initialPayload = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "e1",
                    title = "Initial Title",
                    username = "user1",
                    password = "pass1",
                    createdAt = "2026-12-07T00:00:00Z",
                    updatedAt = "2026-12-07T00:00:00Z",
                    passwordUpdatedAt = "2026-12-07T00:00:00Z"
                )
            ),
            settings = VaultSettings()
        )
        val envJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey, json.encodeToString(initialPayload))
        storage.saveVaultEnvelopeJson(envJson)
        vaultKey = VaultKeyManager.unlockWithMaster(envJson, masterPassword)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
        java.util.Arrays.fill(masterPassword, '0')
        java.util.Arrays.fill(recoveryKey, 0.toByte())
        java.util.Arrays.fill(vaultKey, 0.toByte())
    }

    @Test
    fun testNoChange() = runBlocking {
        // Local is clean and head revision matches
        val syncState = SyncLocalState(
            revision = 1L,
            lastSyncedRevision = 1L,
            remoteFileId = "file123",
            lastSyncedHeadRevisionId = "rev1",
            isDirty = false,
            lastSyncTime = 1000L
        )
        storage.saveSyncState(syncState)

        // Remote returns matching head revision
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev1\",\"modifiedTime\":\"2026-12-07T00:00:00Z\"}")
        )

        val result = syncEngine.performSync("fake_token", vaultKey)
        assertTrue("Expected NoChange result", result is SyncResult.NoChange)
        assertEquals(1, mockWebServer.requestCount)
        assertFalse(storage.readSyncState().isDirty)
    }

    @Test
    fun testLocalOnlyChange() = runBlocking {
        // Local is dirty
        val syncState = SyncLocalState(
            revision = 2L,
            lastSyncedRevision = 1L,
            remoteFileId = "file123",
            lastSyncedHeadRevisionId = "rev1",
            isDirty = true,
            lastSyncTime = 1000L
        )
        storage.saveSyncState(syncState)

        // 1. Remote metadata: still rev1
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev1\",\"modifiedTime\":\"2026-12-07T00:00:00Z\"}")
        )
        // 2. Upload response: returns rev2
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev2\",\"modifiedTime\":\"2026-12-07T00:01:00Z\"}")
        )

        val result = syncEngine.performSync("fake_token", vaultKey)
        assertTrue("Expected Success result", result is SyncResult.Success)

        val updatedState = storage.readSyncState()
        assertFalse("Dirty flag should be cleared after successful upload", updatedState.isDirty)
        assertEquals("rev2", updatedState.lastSyncedHeadRevisionId)
        assertEquals(2L, updatedState.lastSyncedRevision)
        assertEquals(2, mockWebServer.requestCount)
    }

    @Test
    fun testRemoteOnlyChange() = runBlocking {
        // Local is clean
        val syncState = SyncLocalState(
            revision = 1L,
            lastSyncedRevision = 1L,
            remoteFileId = "file123",
            lastSyncedHeadRevisionId = "rev1",
            isDirty = false,
            lastSyncTime = 1000L
        )
        storage.saveSyncState(syncState)

        // Remote payload with a new remote entry
        val remotePayload = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "e_remote",
                    title = "Remote Bank",
                    username = "remoteUser",
                    password = "remotePassword",
                    createdAt = "2026-12-07T00:05:00Z",
                    updatedAt = "2026-12-07T00:05:00Z",
                    passwordUpdatedAt = "2026-12-07T00:05:00Z"
                )
            ),
            settings = VaultSettings()
        )
        val remoteVaultCipher = VaultKeyManager.encryptVault(json.encodeToString(remotePayload), vaultKey)
        val initialEnv = json.decodeFromString<com.example.crypto.VaultEnvelope>(storage.readVaultEnvelopeJson()!!)
        val remoteEnvJson = json.encodeToString(initialEnv.copy(vault = remoteVaultCipher))

        // 1. Remote metadata: rev2 (changed!)
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev2\",\"modifiedTime\":\"2026-12-07T00:05:00Z\"}")
        )
        // 2. Remote download: returns remoteEnvJson
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(remoteEnvJson)
        )

        val result = syncEngine.performSync("fake_token", vaultKey)
        assertTrue("Expected Success result", result is SyncResult.Success)

        val updatedState = storage.readSyncState()
        assertFalse(updatedState.isDirty)
        assertEquals("rev2", updatedState.lastSyncedHeadRevisionId)

        // Verify local vault now has the downloaded remote entry
        val currentEnv = json.decodeFromString<com.example.crypto.VaultEnvelope>(storage.readVaultEnvelopeJson()!!)
        val decrypted = VaultKeyManager.decryptVault(currentEnv.vault, vaultKey)
        val currentPayload = json.decodeFromString<VaultPayload>(decrypted)
        assertEquals(1, currentPayload.entries.size)
        assertEquals("Remote Bank", currentPayload.entries[0].title)
    }

    @Test
    fun testBothChangedMerge() = runBlocking {
        // Local has LocalOnly and Shared (older)
        val localPayload = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "e_local",
                    title = "Local Only",
                    username = "userLocal",
                    password = "passLocal",
                    createdAt = "2026-12-07T00:00:00Z",
                    updatedAt = "2026-12-07T00:00:00Z",
                    passwordUpdatedAt = "2026-12-07T00:00:00Z"
                ),
                PasswordEntry(
                    id = "e_shared",
                    title = "Shared Item",
                    username = "sharedUser",
                    password = "oldSharedPassword",
                    createdAt = "2026-12-07T00:00:00Z",
                    updatedAt = "2026-12-07T00:10:00Z",
                    passwordUpdatedAt = "2026-12-07T00:10:00Z"
                )
            ),
            settings = VaultSettings()
        )
        val localVaultCipher = VaultKeyManager.encryptVault(json.encodeToString(localPayload), vaultKey)
        val baseEnv = json.decodeFromString<com.example.crypto.VaultEnvelope>(storage.readVaultEnvelopeJson()!!)
        val localEnv = json.encodeToString(baseEnv.copy(vault = localVaultCipher))
        storage.saveVaultEnvelopeJson(localEnv)

        val syncState = SyncLocalState(
            revision = 2L,
            lastSyncedRevision = 1L,
            remoteFileId = "file123",
            lastSyncedHeadRevisionId = "rev1",
            isDirty = true,
            lastSyncTime = 1000L
        )
        storage.saveSyncState(syncState)

        // Remote has RemoteOnly and Shared (newer)
        val remotePayload = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "e_remote",
                    title = "Remote Only",
                    username = "userRemote",
                    password = "passRemote",
                    createdAt = "2026-12-07T00:00:00Z",
                    updatedAt = "2026-12-07T00:00:00Z",
                    passwordUpdatedAt = "2026-12-07T00:00:00Z"
                ),
                PasswordEntry(
                    id = "e_shared",
                    title = "Shared Item",
                    username = "sharedUser",
                    password = "newSharedPasswordFromRemote",
                    createdAt = "2026-12-07T00:00:00Z",
                    updatedAt = "2026-12-07T00:20:00Z", // Newer!
                    passwordUpdatedAt = "2026-12-07T00:20:00Z"
                )
            ),
            settings = VaultSettings()
        )
        val remoteVaultCipher2 = VaultKeyManager.encryptVault(json.encodeToString(remotePayload), vaultKey)
        val initialEnv2 = json.decodeFromString<com.example.crypto.VaultEnvelope>(storage.readVaultEnvelopeJson()!!)
        val remoteEnv = json.encodeToString(initialEnv2.copy(vault = remoteVaultCipher2))

        // 1. Remote metadata: rev2
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev2\",\"modifiedTime\":\"2026-12-07T00:20:00Z\"}")
        )
        // 2. Remote download: remoteEnv
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(remoteEnv)
        )
        // 3. Upload merged result: returns rev3
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev3\",\"modifiedTime\":\"2026-12-07T00:25:00Z\"}")
        )

        val result = syncEngine.performSync("fake_token", vaultKey)
        assertTrue(result is SyncResult.Success)

        val updatedEnv = json.decodeFromString<com.example.crypto.VaultEnvelope>(storage.readVaultEnvelopeJson()!!)
        val decrypted = VaultKeyManager.decryptVault(updatedEnv.vault, vaultKey)
        val merged = json.decodeFromString<VaultPayload>(decrypted)

        assertEquals(3, merged.entries.size)
        val sharedEntry = merged.entries.find { it.id == "e_shared" }
        assertNotNull(sharedEntry)
        assertEquals("newSharedPasswordFromRemote", sharedEntry?.password)

        val localEntry = merged.entries.find { it.id == "e_local" }
        assertNotNull(localEntry)
        val remoteEntry = merged.entries.find { it.id == "e_remote" }
        assertNotNull(remoteEntry)

        val finalState = storage.readSyncState()
        assertFalse(finalState.isDirty)
        assertEquals("rev3", finalState.lastSyncedHeadRevisionId)
    }

    @Test
    fun testDeleteVersusEditConflict() {
        val now = Instant.parse("2026-12-07T12:00:00Z")

        // Case 1: Entry was deleted locally at 10:00, but edited remotely at 11:00 (Edit is newer -> Edit wins!)
        val localPayloadEditWins = VaultPayload(
            entries = emptyList(),
            settings = VaultSettings(),
            tombstones = listOf(Tombstone(id = "e_conflict", deletedAt = "2026-12-07T10:00:00Z"))
        )
        val remotePayloadEditWins = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "e_conflict",
                    title = "Edited After Delete",
                    username = "user",
                    password = "pwd",
                    createdAt = "2026-12-07T09:00:00Z",
                    updatedAt = "2026-12-07T11:00:00Z",
                    passwordUpdatedAt = "2026-12-07T11:00:00Z"
                )
            ),
            settings = VaultSettings(),
            tombstones = emptyList()
        )
        val (merged1, summary1) = SyncEngine.mergeVaultPayloads(localPayloadEditWins, remotePayloadEditWins, now)
        assertEquals(1, merged1.entries.size)
        assertEquals("Edited After Delete", merged1.entries[0].title)
        assertTrue(summary1.conflictsResolvedCount >= 1)

        // Case 2: Entry was edited locally at 10:00, but deleted remotely at 11:00 (Deletion is newer -> Deletion wins!)
        val localPayloadDelWins = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "e_del_wins",
                    title = "Old Edit",
                    username = "user",
                    password = "pwd",
                    createdAt = "2026-12-07T09:00:00Z",
                    updatedAt = "2026-12-07T10:00:00Z",
                    passwordUpdatedAt = "2026-12-07T10:00:00Z"
                )
            ),
            settings = VaultSettings(),
            tombstones = emptyList()
        )
        val remotePayloadDelWins = VaultPayload(
            entries = emptyList(),
            settings = VaultSettings(),
            tombstones = listOf(Tombstone(id = "e_del_wins", deletedAt = "2026-12-07T11:00:00Z"))
        )
        val (merged2, summary2) = SyncEngine.mergeVaultPayloads(localPayloadDelWins, remotePayloadDelWins, now)
        assertEquals(0, merged2.entries.size)
        assertEquals(1, merged2.tombstones.size)
        assertEquals("e_del_wins", merged2.tombstones[0].id)
        assertTrue(summary2.deletedCount >= 1)

        // Case 3: Tombstones older than 90 days are pruned
        val oldTombstonePayload = VaultPayload(
            entries = emptyList(),
            settings = VaultSettings(),
            tombstones = listOf(
                Tombstone(id = "ancient_del", deletedAt = "2026-08-01T00:00:00Z") // >90 days before Dec 7
            )
        )
        val emptyPayload = VaultPayload(emptyList(), VaultSettings())
        val (merged3, _) = SyncEngine.mergeVaultPayloads(oldTombstonePayload, emptyPayload, now)
        assertEquals("Tombstone older than 90 days must be pruned", 0, merged3.tombstones.size)
    }

    @Test
    fun testOfflineQueueKeepsDirtyFlag() = runBlocking {
        val syncState = SyncLocalState(
            revision = 5L,
            lastSyncedRevision = 4L,
            remoteFileId = "file123",
            lastSyncedHeadRevisionId = "rev1",
            isDirty = true,
            lastSyncTime = 1000L
        )
        storage.saveSyncState(syncState)

        // Simulate network failure / 500 error from remote
        mockWebServer.enqueue(MockResponse().setResponseCode(500))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))

        val result = syncEngine.performSync("fake_token", vaultKey)
        assertTrue("Expected error result on network failure", result is SyncResult.Error)

        val stateAfterFailure = storage.readSyncState()
        assertTrue("Dirty flag must remain true when sync fails so changes stay queued", stateAfterFailure.isDirty)
        assertEquals(5L, stateAfterFailure.revision)
    }

    @Test
    fun testUploadedBytesContainNoPlaintextTitleOrPassword() = runBlocking {
        val secretTitle = "TopSecretBankOfZurich"
        val secretPassword = "SuperConfidentialP@ssword999!"

        val payload = VaultPayload(
            entries = listOf(
                PasswordEntry(
                    id = "secret_id",
                    title = secretTitle,
                    username = "zurich_user",
                    password = secretPassword,
                    createdAt = "2026-12-07T00:00:00Z",
                    updatedAt = "2026-12-07T00:00:00Z",
                    passwordUpdatedAt = "2026-12-07T00:00:00Z"
                )
            ),
            settings = VaultSettings()
        )
        val envJson = VaultKeyManager.createNewVault(masterPassword, recoveryKey, json.encodeToString(payload))
        storage.saveVaultEnvelopeJson(envJson)

        val syncState = SyncLocalState(
            revision = 2L,
            lastSyncedRevision = 1L,
            remoteFileId = "file123",
            lastSyncedHeadRevisionId = "rev1",
            isDirty = true
        )
        storage.saveSyncState(syncState)

        // 1. Remote metadata: rev1
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev1\",\"modifiedTime\":\"2026-12-07T00:00:00Z\"}")
        )
        // 2. Upload response: rev2
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"id\":\"file123\",\"headRevisionId\":\"rev2\",\"modifiedTime\":\"2026-12-07T00:01:00Z\"}")
        )

        val result = syncEngine.performSync("fake_token", vaultKey)
        assertTrue(result is SyncResult.Success)

        // Take the requests
        mockWebServer.takeRequest() // GET metadata
        val uploadRequest = mockWebServer.takeRequest() // Upload request

        val uploadedBody = uploadRequest.body.readUtf8()
        assertFalse("Uploaded body must NEVER contain plaintext entry title", uploadedBody.contains(secretTitle))
        assertFalse("Uploaded body must NEVER contain plaintext password", uploadedBody.contains(secretPassword))
    }
}
