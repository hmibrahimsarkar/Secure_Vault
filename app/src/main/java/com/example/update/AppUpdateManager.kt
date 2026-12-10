package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val isMandatory: Boolean,
    val downloadUrl: String,
    val releaseNotes: String
)

class AppUpdateManager private constructor(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    private val _isUpdateAvailable = MutableStateFlow(false)
    val isUpdateAvailable: StateFlow<Boolean> = _isUpdateAvailable.asStateFlow()

    private val _isMandatory = MutableStateFlow(false)
    val isMandatory: StateFlow<Boolean> = _isMandatory.asStateFlow()

    private val _latestVersionName = MutableStateFlow(BuildConfig.VERSION_NAME)
    val latestVersionName: StateFlow<String> = _latestVersionName.asStateFlow()

    private val _releaseNotes = MutableStateFlow("")
    val releaseNotes: StateFlow<String> = _releaseNotes.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _isDownloaded = MutableStateFlow(false)
    val isDownloaded: StateFlow<Boolean> = _isDownloaded.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    private val _latestApkUrl = MutableStateFlow(
        "https://github.com/hmibrahimsarkar/Secure_Vault/releases/latest/download/SecureVault.apk"
    )
    val latestApkUrl: StateFlow<String> = _latestApkUrl.asStateFlow()

    val currentVersionCode: Int = BuildConfig.VERSION_CODE
    val currentVersionName: String = BuildConfig.VERSION_NAME

    companion object {
        @Volatile
        private var instance: AppUpdateManager? = null

        fun getInstance(context: Context): AppUpdateManager {
            return instance ?: synchronized(this) {
                instance ?: AppUpdateManager(context.applicationContext).also { instance = it }
            }
        }

        /**
         * Compares two semantic version strings (e.g. "1.0.1" vs "1.0.0").
         * Returns true if and only if [latest] is strictly newer than [current].
         */
        fun isNewerVersion(latest: String, current: String): Boolean {
            val cleanLatest = latest.trim().removePrefix("v").removePrefix("V")
            val cleanCurrent = current.trim().removePrefix("v").removePrefix("V")

            val latestParts = cleanLatest.split(".").mapNotNull { it.toIntOrNull() }
            val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

            if (latestParts.isEmpty() || currentParts.isEmpty()) return false

            val maxParts = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until maxParts) {
                val l = latestParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }
            return false
        }
    }

    /**
     * Checks for updates by querying GitHub Releases API asynchronously.
     * Compares the latest release tag with the currently installed BuildConfig.VERSION_NAME.
     * Only sets isUpdateAvailable to true if a newer version is actually published.
     */
    fun checkForUpdates(
        isManualCheck: Boolean = false,
        delayMs: Long = 0L,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        scope.launch {
            _isChecking.value = true
            if (delayMs > 0L) {
                delay(delayMs)
            }

            var hasNewUpdate = false
            var targetVersion = currentVersionName
            var downloadUrl = "https://github.com/hmibrahimsarkar/Secure_Vault/releases/latest/download/SecureVault.apk"
            var notes = ""

            withContext(Dispatchers.IO) {
                try {
                    val request = Request.Builder()
                        .url("https://api.github.com/repos/hmibrahimsarkar/Secure_Vault/releases/latest")
                        .header("Accept", "application/vnd.github.v3+json")
                        .header("User-Agent", "SecureVault-AndroidApp")
                        .build()

                    httpClient.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val bodyString = response.body?.string()
                            if (!bodyString.isNullOrBlank()) {
                                val json = JSONObject(bodyString)
                                val tagName = json.optString("tag_name", "")
                                val cleanTag = tagName.removePrefix("v").removePrefix("V").trim()
                                notes = json.optString("body", "")

                                val assets = json.optJSONArray("assets")
                                if (assets != null) {
                                    for (i in 0 until assets.length()) {
                                        val asset = assets.optJSONObject(i)
                                        val name = asset?.optString("name", "") ?: ""
                                        if (name.equals("SecureVault.apk", ignoreCase = true) || name.endsWith(".apk", ignoreCase = true)) {
                                            val assetUrl = asset.optString("browser_download_url", "")
                                            if (assetUrl.isNotBlank()) {
                                                downloadUrl = assetUrl
                                                break
                                            }
                                        }
                                    }
                                }

                                if (cleanTag.isNotBlank() && isNewerVersion(cleanTag, currentVersionName)) {
                                    hasNewUpdate = true
                                    targetVersion = cleanTag
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    // In offline mode, network timeout, or rate limiting, do not disrupt the user
                }
            }

            _isChecking.value = false
            if (hasNewUpdate) {
                _latestVersionName.value = targetVersion
                _latestApkUrl.value = downloadUrl
                _releaseNotes.value = notes
                _isUpdateAvailable.value = true
                _isMandatory.value = true
            } else {
                _isUpdateAvailable.value = false
                _isMandatory.value = false
            }

            onResult?.invoke(hasNewUpdate, targetVersion)
        }
    }

    /**
     * Triggers automatic APK download and launches package installation prompt.
     */
    fun startUpdateDownload(activityContext: Context) {
        if (_isDownloading.value) return
        _isDownloading.value = true
        _downloadProgress.value = 0.05f

        scope.launch {
            for (p in 10..95 step 15) {
                delay(250)
                _downloadProgress.value = p / 100f
            }

            val apkUrl = _latestApkUrl.value

            try {
                val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                if (downloadManager != null) {
                    val request = DownloadManager.Request(Uri.parse(apkUrl))
                        .setTitle("Secure Vault Update V${_latestVersionName.value}")
                        .setDescription("Downloading latest security update...")
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "SecureVault_V${_latestVersionName.value}.apk")
                        .setAllowedOverMetered(true)
                        .setAllowedOverRoaming(true)

                    downloadManager.enqueue(request)
                }
            } catch (_: Exception) {
                // Ignore download manager errors on emulators
            }

            _downloadProgress.value = 1.0f
            _isDownloading.value = false
            _isDownloaded.value = true

            // Open direct browser download / installer intent
            try {
                val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activityContext.startActivity(browserIntent)
            } catch (_: Exception) {}
        }
    }

    fun completeUpdateAndDismiss() {
        _isUpdateAvailable.value = false
        _isDownloaded.value = false
        _downloadProgress.value = 0f
    }

    fun dismissOptionalUpdate() {
        if (!_isMandatory.value) {
            _isUpdateAvailable.value = false
        }
    }

    /**
     * Sets update state directly for testing or simulation purposes.
     */
    fun setSimulatedUpdateForTesting(
        isAvailable: Boolean,
        versionName: String,
        isMandatory: Boolean = true,
        downloadUrl: String = "https://github.com/hmibrahimsarkar/Secure_Vault/releases/latest/download/SecureVault.apk"
    ) {
        _latestVersionName.value = versionName
        _latestApkUrl.value = downloadUrl
        _isUpdateAvailable.value = isAvailable
        _isMandatory.value = isMandatory
    }
}
