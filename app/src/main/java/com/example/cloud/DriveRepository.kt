package com.example.cloud

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

class DriveRepository(private val customBaseUrl: String? = null) {
    private val client = OkHttpClient.Builder().build()
    private val json = Json { ignoreUnknownKeys = true }
    private val baseUrl = customBaseUrl ?: "https://www.googleapis.com/"

    private suspend fun <T> executeRequest(requestBuilder: Request.Builder, parser: (String) -> T): T = withContext(Dispatchers.IO) {
        var delayMs = 50L
        var lastException: Exception? = null
        for (attempt in 1..4) {
            try {
                val request = requestBuilder.build()
                val response = client.newCall(request).execute()
                val code = response.code
                if (response.isSuccessful) {
                    val bodyString = response.body?.string() ?: ""
                    response.close()
                    return@withContext parser(bodyString)
                } else {
                    response.close()
                    if (code == 429 || code in 500..599) {
                        if (attempt == 4) throw CloudError.ServerError(code)
                        delay(delayMs)
                        delayMs *= 2
                    } else if (code == 401 || code == 403) {
                        throw CloudError.AuthenticationError()
                    } else {
                        throw CloudError.ServerError(code)
                    }
                }
            } catch (e: IOException) {
                lastException = e
                if (attempt == 4) throw CloudError.NetworkError()
                delay(delayMs)
                delayMs *= 2
            } catch (e: CloudError) {
                throw e
            } catch (e: Exception) {
                lastException = e
                if (attempt == 4) throw CloudError.UnknownError(e.message)
                delay(delayMs)
                delayMs *= 2
            }
        }
        throw lastException ?: CloudError.NetworkError()
    }

    suspend fun findVaultFile(accessToken: String): String? = withContext(Dispatchers.IO) {
        val url = "${baseUrl}drive/v3/files?q=${java.net.URLEncoder.encode("name='vault.enc' and trashed=false", "UTF-8")}&spaces=appDataFolder&fields=files(id,name,headRevisionId,modifiedTime)"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
        val resStr = executeRequest(req) { it }
        val parsed = json.decodeFromString<FileListResponse>(resStr)
        return@withContext parsed.files?.firstOrNull()?.id
    }

    suspend fun downloadVault(accessToken: String, fileId: String): ByteArray = withContext(Dispatchers.IO) {
        val url = "${baseUrl}drive/v3/files/$fileId?alt=media"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
        return@withContext withContext(Dispatchers.IO) {
            var delayMs = 50L
            var lastException: Exception? = null
            for (attempt in 1..4) {
                try {
                    val request = req.build()
                    val response = client.newCall(request).execute()
                    val code = response.code
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes() ?: byteArrayOf()
                        response.close()
                        return@withContext bytes
                    } else {
                        response.close()
                        if (code == 429 || code in 500..599) {
                            if (attempt == 4) throw CloudError.ServerError(code)
                            delay(delayMs)
                            delayMs *= 2
                        } else if (code == 401 || code == 403) {
                            throw CloudError.AuthenticationError()
                        } else {
                            throw CloudError.ServerError(code)
                        }
                    }
                } catch (e: IOException) {
                    lastException = e
                    if (attempt == 4) throw CloudError.NetworkError()
                    delay(delayMs)
                    delayMs *= 2
                } catch (e: CloudError) {
                    throw e
                } catch (e: Exception) {
                    lastException = e
                    if (attempt == 4) throw CloudError.UnknownError(e.message)
                    delay(delayMs)
                    delayMs *= 2
                }
            }
            throw lastException ?: CloudError.NetworkError()
        }
    }

    suspend fun uploadVault(accessToken: String, bytes: ByteArray, existingFileId: String? = null): FileMetadataResponse = withContext(Dispatchers.IO) {
        if (existingFileId != null) {
            val url = "${baseUrl}upload/drive/v3/files/$existingFileId?uploadType=media"
            val reqBody = bytes.toRequestBody("application/octet-stream".toMediaType())
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .patch(reqBody)
            val resStr = executeRequest(req) { it }
            return@withContext json.decodeFromString<FileMetadataResponse>(resStr)
        } else {
            val url = "${baseUrl}upload/drive/v3/files?uploadType=multipart"
            val metadataJson = "{\"name\":\"vault.enc\",\"parents\":[\"appDataFolder\"]}"
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("metadata", null, metadataJson.toRequestBody("application/json".toMediaType()))
                .addFormDataPart("file", "vault.enc", bytes.toRequestBody("application/octet-stream".toMediaType()))
                .build()
            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .post(requestBody)
            val resStr = executeRequest(req) { it }
            return@withContext json.decodeFromString<FileMetadataResponse>(resStr)
        }
    }

    suspend fun getRemoteMetadata(accessToken: String, fileId: String): FileMetadataResponse = withContext(Dispatchers.IO) {
        val url = "${baseUrl}drive/v3/files/$fileId?fields=headRevisionId,modifiedTime"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
        val resStr = executeRequest(req) { it }
        return@withContext json.decodeFromString<FileMetadataResponse>(resStr)
    }

    suspend fun deleteVault(accessToken: String, fileId: String): Unit = withContext(Dispatchers.IO) {
        val url = "${baseUrl}drive/v3/files/$fileId"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .delete()
        executeRequest(req) {}
    }
}

@kotlinx.serialization.Serializable
data class FileListResponse(val files: List<DriveFileItem>? = null)

@kotlinx.serialization.Serializable
data class DriveFileItem(
    val id: String,
    val name: String,
    val headRevisionId: String? = null,
    val modifiedTime: String? = null
)

@kotlinx.serialization.Serializable
data class FileMetadataResponse(
    val id: String? = null,
    val headRevisionId: String? = null,
    val modifiedTime: String? = null
)
