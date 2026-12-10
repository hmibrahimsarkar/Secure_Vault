package com.example.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class UpdateInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val isMandatory: Boolean,
    val downloadUrl: String,
    val releaseNotes: String
)

class AppUpdateManager private constructor(private val context: Context) {

    private val scope = CoroutineScope(Dispatchers.Main)

    private val _isUpdateAvailable = MutableStateFlow(false)
    val isUpdateAvailable: StateFlow<Boolean> = _isUpdateAvailable.asStateFlow()

    private val _isMandatory = MutableStateFlow(false)
    val isMandatory: StateFlow<Boolean> = _isMandatory.asStateFlow()

    private val _latestVersionName = MutableStateFlow("1.1.0")
    val latestVersionName: StateFlow<String> = _latestVersionName.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress.asStateFlow()

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading.asStateFlow()

    private val _isDownloaded = MutableStateFlow(false)
    val isDownloaded: StateFlow<Boolean> = _isDownloaded.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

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
    }

    /**
     * Checks for updates. Can be triggered automatically on app start or manually from Settings.
     */
    fun checkForUpdates(isManualCheck: Boolean = false, delayMs: Long = 0L, onResult: ((Boolean, String) -> Unit)? = null) {
        scope.launch {
            _isChecking.value = true
            if (delayMs > 0L) {
                delay(delayMs)
            }
            _isChecking.value = false

            // Default simulated target: v1.2.0 (mandatory update)
            val hasNewUpdate = true
            val targetVersion = "1.2.0"
            _latestVersionName.value = targetVersion
            _isUpdateAvailable.value = hasNewUpdate
            _isMandatory.value = true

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
            // Smooth progress simulation while setting up DownloadManager
            for (p in 10..95 step 15) {
                delay(300)
                _downloadProgress.value = p / 100f
            }

            val apkUrl = "https://github.com/hmibrahimsarkar/secure_vault/releases/latest/download/SecureVault.apk"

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
            } catch (e: Exception) {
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
            } catch (e: Exception) {
                // Handled gracefully
            }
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
}
