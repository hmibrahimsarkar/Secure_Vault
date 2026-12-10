package com.example.cloud

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class DriveRepositoryTest {
    private lateinit var mockWebServer: MockWebServer
    private lateinit var repository: DriveRepository

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()
        val baseUrl = mockWebServer.url("/").toString()
        repository = DriveRepository(baseUrl)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun testFindVaultFileFound() = runBlocking {
        val jsonResponse = "{\"files\":[{\"id\":\"file123\",\"name\":\"vault.enc\"}]}"
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val fileId = repository.findVaultFile("fake_token")
        assertEquals("file123", fileId)
    }

    @Test
    fun testFindVaultFileNotFound() = runBlocking {
        val jsonResponse = "{\"files\":[]}"
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val fileId = repository.findVaultFile("fake_token")
        assertNull(fileId)
    }

    @Test
    fun testDownloadVault() = runBlocking {
        val content = "encrypted_vault_bytes"
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(content))

        val bytes = repository.downloadVault("fake_token", "file123")
        assertArrayEquals(content.toByteArray(Charsets.UTF_8), bytes)
    }

    @Test
    fun testGetRemoteMetadata() = runBlocking {
        val jsonResponse = "{\"headRevisionId\":\"rev1\",\"modifiedTime\":\"2026-12-06T00:00:00Z\"}"
        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val meta = repository.getRemoteMetadata("fake_token", "file123")
        assertEquals("rev1", meta.headRevisionId)
        assertEquals("2026-12-06T00:00:00Z", meta.modifiedTime)
    }

    @Test
    fun testServerErrorRetryAndFail() = runBlocking {
        mockWebServer.enqueue(MockResponse().setResponseCode(500))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))
        mockWebServer.enqueue(MockResponse().setResponseCode(500))

        try {
            repository.findVaultFile("fake_token")
            fail("Expected CloudError.ServerError")
        } catch (e: CloudError.ServerError) {
            assertNotNull(e)
        }
    }
}
