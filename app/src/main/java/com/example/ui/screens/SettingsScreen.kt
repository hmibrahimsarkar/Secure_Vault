package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.cloud.SyncResult
import com.example.data.VaultSettings
import com.example.security.BiometricHelper
import com.example.security.RecoveryManager
import com.example.security.findActivity
import com.example.security.findFragmentActivity
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.settings.*
import com.example.update.AppUpdateManager
import com.example.viewmodel.SettingsViewModel
import com.example.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vaultSettings: VaultSettings,
    vaultViewModel: VaultViewModel,
    settingsViewModel: SettingsViewModel,
    onNavigateToPinSetup: ((isChange: Boolean) -> Unit)? = null,
    onNavigateToAbout: (() -> Unit)? = null,
    onNavigateToPrivacy: (() -> Unit)? = null,
    onNavigateToTerms: (() -> Unit)? = null,
    onNavigateToFaq: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val currentLang by settingsViewModel.language.collectAsState()
    val currentTheme by settingsViewModel.theme.collectAsState()
    val isCloudConnected by vaultViewModel.isCloudConnected.collectAsState()
    val syncStatus by vaultViewModel.syncStatus.collectAsState()

    var pinRefreshTick by remember { mutableIntStateOf(0) }
    val hasPinConfigured = remember(vaultSettings, pinRefreshTick) {
        vaultViewModel.isPinConfigured()
    }

    var showAutoLockSheet by remember { mutableStateOf(false) }

    // Dialog states
    var showPasswordDialog by remember { mutableStateOf(false) }
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }

    var showPinMasterVerifyDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var isChangingPin by remember { mutableStateOf(false) }
    var pinMasterPass by remember { mutableStateOf("") }
    var pinValue by remember { mutableStateOf("") }
    var pinConfirmValue by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }

    var showDisablePinConfirmDialog by remember { mutableStateOf(false) }
    var showDisablePinMasterPassDialog by remember { mutableStateOf(false) }
    var disablePinMasterPass by remember { mutableStateOf("") }
    var disablePinError by remember { mutableStateOf<String?>(null) }

    var showRegenerateRecoveryConfirmDialog by remember { mutableStateOf(false) }
    var showRegenerateRecoveryMasterPassDialog by remember { mutableStateOf(false) }
    var regenMasterPass by remember { mutableStateOf("") }
    var regenError by remember { mutableStateOf<String?>(null) }
    var newlyGeneratedRecoveryKeyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showNewRecoveryKeyDialog by remember { mutableStateOf(false) }

    var showSignOutConfirmDialog by remember { mutableStateOf(false) }
    var showDeleteCloudConfirmDialog by remember { mutableStateOf(false) }

    val updateManager = remember { AppUpdateManager.getInstance(context) }
    val isCheckingUpdate by updateManager.isChecking.collectAsState()

    Scaffold(
        modifier = Modifier.testTag("settings_screen"),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_lazy_column"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header (Height 56dp)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("settings_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(id = R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SyncStatusChip(
                        syncStatus = syncStatus,
                        onClick = {
                            if (isCloudConnected) {
                                val token = vaultViewModel.getSavedAccessToken() ?: ""
                                vaultViewModel.triggerSync(token) { result ->
                                    scope.launch {
                                        when (result) {
                                            is SyncResult.Success -> snackbarHostState.showSnackbar(context.getString(R.string.sync_triggered_success))
                                            is SyncResult.NoChange -> snackbarHostState.showSnackbar(context.getString(R.string.sync_status_synced))
                                            is SyncResult.Error -> {
                                                val errMsg = if (currentLang == "bn") result.error.messageBn else result.error.messageEn
                                                snackbarHostState.showSnackbar(context.getString(R.string.sync_triggered_failed, errMsg))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
            }

            // 2. Section: Preferences & Appearance
            item {
                SettingsSectionHeader(title = stringResource(id = R.string.settings_section_preferences))
            }

            // 3. Card: Language (Segmented control)
            item {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Default.Language,
                        title = stringResource(id = R.string.language_setting)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    SegmentedOptionRow(
                        options = listOf(
                            stringResource(id = R.string.lang_bn_label) to "bn",
                            stringResource(id = R.string.lang_en_label) to "en"
                        ),
                        selected = currentLang,
                        onSelect = { lang ->
                            if (lang != currentLang) {
                                settingsViewModel.setLanguage(lang)
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_language_changed))
                                }
                            }
                        },
                        modifier = Modifier.testTag("language_segmented_control")
                    )
                }
            }

            // 4. Card: Theme (Segmented control)
            item {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Default.Palette,
                        title = stringResource(id = R.string.theme_setting)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    SegmentedOptionRow(
                        options = listOf(
                            stringResource(id = R.string.theme_system) to "system",
                            stringResource(id = R.string.theme_light) to "light",
                            stringResource(id = R.string.theme_dark) to "dark"
                        ),
                        selected = currentTheme,
                        onSelect = { theme ->
                            if (theme != currentTheme) {
                                settingsViewModel.setTheme(theme)
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_theme_changed))
                                }
                            }
                        },
                        modifier = Modifier.testTag("theme_segmented_control")
                    )
                }
            }

            // 5. Card: Auto-lock Timeout
            item {
                val autoLockLabelRes = when (vaultSettings.autoLockSeconds) {
                    30 -> R.string.autolock_30_sec
                    60 -> R.string.autolock_1_min
                    120 -> R.string.autolock_2_min
                    300 -> R.string.autolock_5_min
                    600 -> R.string.autolock_10_min
                    900 -> R.string.autolock_15_min
                    1800 -> R.string.autolock_30_min
                    else -> R.string.autolock_never
                }
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Default.Timer,
                        title = stringResource(id = R.string.auto_lock_duration),
                        description = stringResource(id = autoLockLabelRes),
                        trailing = {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { showAutoLockSheet = true },
                        modifier = Modifier.testTag("autolock_row")
                    )
                }
            }

            // 6. Section: Security
            item {
                SettingsSectionHeader(title = stringResource(id = R.string.settings_section_security))
            }

            // 7. Card: Security Credentials
            item {
                SettingsCard {
                    // Master password row
                    SettingsRow(
                        icon = Icons.Default.VpnKey,
                        title = stringResource(id = R.string.change_master_password),
                        description = stringResource(id = R.string.change_master_password_desc),
                        trailing = {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { showPasswordDialog = true },
                        modifier = Modifier.testTag("change_master_password_row")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // 6-digit PIN row
                    SettingsRow(
                        icon = Icons.Default.Pin,
                        title = stringResource(id = R.string.pin_section_title),
                        description = if (hasPinConfigured) {
                            stringResource(id = R.string.pin_status_enabled)
                        } else {
                            stringResource(id = R.string.pin_status_disabled)
                        },
                        trailing = {
                            if (hasPinConfigured) {
                                FilledTonalButton(
                                    onClick = {
                                        isChangingPin = true
                                        pinMasterPass = ""
                                        pinError = null
                                        showPinMasterVerifyDialog = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("change_pin_button")
                                ) {
                                    Text(stringResource(id = R.string.action_change))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        isChangingPin = false
                                        pinMasterPass = ""
                                        pinError = null
                                        showPinMasterVerifyDialog = true
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("enable_pin_button")
                                ) {
                                    Text(stringResource(id = R.string.enable_pin))
                                }
                            }
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // Biometric Unlock row
                    SettingsRow(
                        icon = Icons.Default.Fingerprint,
                        title = stringResource(id = R.string.biometric_toggle_title),
                        description = if (!hasPinConfigured) {
                            stringResource(id = R.string.biometric_requires_pin_hint)
                        } else {
                            stringResource(id = R.string.biometric_toggle_desc)
                        },
                        trailing = {
                            Switch(
                                checked = vaultSettings.biometricEnabled && hasPinConfigured,
                                onCheckedChange = { isChecked ->
                                    if (!isChecked) {
                                        vaultViewModel.setBiometricEnabled(false)
                                        scope.launch {
                                            snackbarHostState.showSnackbar(context.getString(R.string.biometric_disabled_success))
                                        }
                                    } else {
                                        val pinReady = vaultViewModel.isPinConfigured() && vaultViewModel.hasBiometricKey()
                                        if (!pinReady) {
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = context.getString(R.string.biometric_requires_pin),
                                                    actionLabel = context.getString(R.string.biometric_setup_pin_action),
                                                    duration = SnackbarDuration.Long
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    isChangingPin = false
                                                    pinMasterPass = ""
                                                    pinError = null
                                                    showPinMasterVerifyDialog = true
                                                }
                                            }
                                        } else {
                                            when (BiometricHelper.getBiometricStatus(context)) {
                                                BiometricManager.BIOMETRIC_SUCCESS -> {
                                                    val activity = context.findFragmentActivity()
                                                    if (activity != null) {
                                                        BiometricHelper.showBiometricPrompt(
                                                            activity = activity,
                                                            title = context.getString(R.string.biometric_prompt_title),
                                                            subtitle = context.getString(R.string.biometric_prompt_subtitle),
                                                            negativeButtonText = context.getString(R.string.cancel),
                                                            onSuccess = {
                                                                val ok = vaultViewModel.setBiometricEnabled(true)
                                                                scope.launch {
                                                                    if (ok) {
                                                                        snackbarHostState.showSnackbar(context.getString(R.string.biometric_enabled_success))
                                                                    } else {
                                                                        snackbarHostState.showSnackbar(context.getString(R.string.biometric_requires_pin))
                                                                    }
                                                                }
                                                            },
                                                            onErrorOrCancel = { isCancel, errString ->
                                                                scope.launch {
                                                                    val msg = if (isCancel || errString.isBlank()) {
                                                                        context.getString(R.string.biometric_auth_failed)
                                                                    } else {
                                                                        "${context.getString(R.string.biometric_auth_failed)} ($errString)"
                                                                    }
                                                                    snackbarHostState.showSnackbar(msg)
                                                                }
                                                            }
                                                        )
                                                    } else {
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar(context.getString(R.string.biometric_activity_error))
                                                        }
                                                    }
                                                }
                                                BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                                                    scope.launch {
                                                        val res = snackbarHostState.showSnackbar(
                                                            message = context.getString(R.string.biometric_not_enrolled),
                                                            actionLabel = context.getString(R.string.biometric_enroll_action),
                                                            duration = SnackbarDuration.Long
                                                        )
                                                        if (res == SnackbarResult.ActionPerformed) {
                                                            try {
                                                                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                                    Intent(Settings.ACTION_BIOMETRIC_ENROLL).apply {
                                                                        putExtra(
                                                                            Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED,
                                                                            BiometricManager.Authenticators.BIOMETRIC_STRONG
                                                                        )
                                                                    }
                                                                } else {
                                                                    Intent(Settings.ACTION_SECURITY_SETTINGS)
                                                                }
                                                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                context.startActivity(intent)
                                                            } catch (_: Exception) {
                                                                try {
                                                                    context.startActivity(
                                                                        Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                                        }
                                                                    )
                                                                } catch (_: Exception) {}
                                                            }
                                                        }
                                                    }
                                                }
                                                else -> {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar(context.getString(R.string.biometric_not_available))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("biometric_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // Recovery key row
                    SettingsRow(
                        icon = Icons.Default.Key,
                        title = stringResource(id = R.string.recovery_section_title),
                        description = stringResource(id = R.string.recovery_status_active),
                        trailing = {
                            OutlinedButton(
                                onClick = { showRegenerateRecoveryConfirmDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                modifier = Modifier.testTag("regenerate_recovery_button")
                            ) {
                                Text(stringResource(id = R.string.regenerate))
                            }
                        }
                    )
                }
            }

            // 8. Section: Cloud Sync
            item {
                SettingsSectionHeader(title = stringResource(id = R.string.settings_section_cloud_sync))
            }

            // 8. Card: Cloud Sync & Account
            item {
                SettingsCard {
                    // Google Account row
                    SettingsRow(
                        icon = if (isCloudConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                        title = stringResource(id = R.string.google_account_title),
                        description = if (isCloudConnected) {
                            stringResource(id = R.string.google_account_status_connected)
                        } else {
                            stringResource(id = R.string.google_account_status_disconnected)
                        },
                        trailing = {
                            if (!isCloudConnected) {
                                Button(
                                    onClick = {
                                        val activity = context.findActivity()
                                        if (activity != null) {
                                            vaultViewModel.signInGoogle(activity) { success, _ ->
                                                scope.launch {
                                                    if (success) {
                                                        snackbarHostState.showSnackbar(context.getString(R.string.google_sign_in_success))
                                                    } else {
                                                        snackbarHostState.showSnackbar(context.getString(R.string.google_sign_in_failed))
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("google_sign_in_button")
                                ) {
                                    Text(stringResource(id = R.string.google_sign_in))
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { showSignOutConfirmDialog = true },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    modifier = Modifier.testTag("google_sign_out_button")
                                ) {
                                    Text(stringResource(id = R.string.google_sign_out))
                                }
                            }
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // Sync on/off toggle
                    SettingsRow(
                        icon = Icons.Default.Sync,
                        title = stringResource(id = R.string.sync_enabled_title),
                        description = stringResource(id = R.string.sync_enabled_desc),
                        trailing = {
                            Switch(
                                checked = vaultSettings.syncEnabled,
                                onCheckedChange = { isChecked ->
                                    vaultViewModel.updateSettings(vaultSettings.copy(syncEnabled = isChecked))
                                    scope.launch {
                                        val msg = if (isChecked) {
                                            context.getString(R.string.sync_enabled_success)
                                        } else {
                                            context.getString(R.string.sync_disabled_success)
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                                modifier = Modifier.testTag("sync_enabled_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // Wi-Fi only toggle
                    SettingsRow(
                        icon = Icons.Default.Wifi,
                        title = stringResource(id = R.string.sync_wifi_only),
                        description = stringResource(id = R.string.sync_wifi_only_desc),
                        trailing = {
                            Switch(
                                checked = vaultSettings.syncWifiOnly,
                                onCheckedChange = { isChecked ->
                                    vaultViewModel.updateSettings(vaultSettings.copy(syncWifiOnly = isChecked))
                                    scope.launch {
                                        val msg = if (isChecked) {
                                            context.getString(R.string.snackbar_wifi_only_enabled)
                                        } else {
                                            context.getString(R.string.snackbar_wifi_only_disabled)
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                },
                                modifier = Modifier.testTag("sync_wifi_switch")
                            )
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    // Sync now row
                    SettingsRow(
                        icon = Icons.Default.CloudUpload,
                        title = stringResource(id = R.string.sync_now),
                        description = stringResource(id = R.string.sync_status_idle),
                        trailing = {
                            FilledTonalButton(
                                onClick = {
                                    if (!isCloudConnected) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(context.getString(R.string.sync_requires_signin))
                                        }
                                    } else {
                                        val token = vaultViewModel.getSavedAccessToken() ?: ""
                                        vaultViewModel.triggerSync(token) { result ->
                                            scope.launch {
                                                when (result) {
                                                    is SyncResult.Success -> {
                                                        snackbarHostState.showSnackbar(context.getString(R.string.sync_triggered_success))
                                                    }
                                                    is SyncResult.NoChange -> {
                                                        snackbarHostState.showSnackbar(context.getString(R.string.sync_status_synced))
                                                    }
                                                    is SyncResult.Error -> {
                                                        val errMsg = if (currentLang == "bn") result.error.messageBn else result.error.messageEn
                                                        snackbarHostState.showSnackbar(context.getString(R.string.sync_triggered_failed, errMsg))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.testTag("sync_now_button")
                            ) {
                                Text(stringResource(id = R.string.sync_now))
                            }
                        }
                    )
                }
            }

            // 10. Section: About & Support
            item {
                SettingsSectionHeader(title = stringResource(id = R.string.settings_section_about))
            }

            // 11. Card: About / Legal / Updates
            item {
                SettingsCard {
                    SettingsRow(
                        icon = Icons.Default.Shield,
                        title = stringResource(id = R.string.about_title),
                        description = stringResource(id = R.string.developer_name),
                        trailing = {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { onNavigateToAbout?.invoke() },
                        modifier = Modifier.testTag("about_app_row")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    SettingsRow(
                        icon = Icons.Default.PrivacyTip,
                        title = stringResource(id = R.string.privacy_policy_title),
                        description = stringResource(id = R.string.privacy_policy_subtitle),
                        trailing = {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { onNavigateToPrivacy?.invoke() },
                        modifier = Modifier.testTag("privacy_policy_row")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    SettingsRow(
                        icon = Icons.Default.Gavel,
                        title = stringResource(id = R.string.terms_title),
                        description = stringResource(id = R.string.terms_subtitle),
                        trailing = {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { onNavigateToTerms?.invoke() },
                        modifier = Modifier.testTag("terms_of_service_row")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    SettingsRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = stringResource(id = R.string.faq_title),
                        description = stringResource(id = R.string.faq_subtitle),
                        trailing = {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        onClick = { onNavigateToFaq?.invoke() },
                        modifier = Modifier.testTag("faq_row")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    SettingsRow(
                        icon = Icons.Default.SystemUpdate,
                        title = stringResource(id = R.string.update_check_button),
                        description = "v${BuildConfig.VERSION_NAME} • ${stringResource(id = R.string.app_name)}",
                        trailing = {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            } else {
                                FilledTonalButton(
                                    onClick = {
                                        updateManager.checkForUpdates(isManualCheck = true) { hasUpdate, latestVer ->
                                            scope.launch {
                                                if (hasUpdate) {
                                                    snackbarHostState.showSnackbar("v$latestVer available!")
                                                } else {
                                                    snackbarHostState.showSnackbar(context.getString(R.string.update_already_latest))
                                                }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("check_updates_button")
                                ) {
                                    Text(stringResource(id = R.string.update_check_button))
                                }
                            }
                        }
                    )
                }
            }

            // 12. Section: Danger Zone
            item {
                SettingsSectionHeader(title = stringResource(id = R.string.settings_section_danger))
            }

            // 13. Card: Danger Zone Actions
            item {
                SettingsCard {
                    if (hasPinConfigured) {
                        SettingsRow(
                            icon = Icons.Default.PinEnd,
                            title = stringResource(id = R.string.disable_pin),
                            description = stringResource(id = R.string.confirm_disable_pin_message),
                            iconTint = MaterialTheme.colorScheme.error,
                            iconContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            trailing = {
                                Button(
                                    onClick = { showDisablePinConfirmDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("disable_pin_button")
                                ) {
                                    Text(stringResource(id = R.string.disable_pin))
                                }
                            }
                        )
                        if (isCloudConnected) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        }
                    }

                    if (isCloudConnected) {
                        SettingsRow(
                            icon = Icons.Default.DeleteForever,
                            title = stringResource(id = R.string.delete_cloud_copy),
                            description = stringResource(id = R.string.confirm_delete_cloud_copy_title),
                            iconTint = MaterialTheme.colorScheme.error,
                            iconContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            trailing = {
                                Button(
                                    onClick = { showDeleteCloudConfirmDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("delete_cloud_copy_button")
                                ) {
                                    Text(stringResource(id = R.string.delete))
                                }
                            }
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        SettingsRow(
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            title = stringResource(id = R.string.google_sign_out),
                            description = stringResource(id = R.string.confirm_sign_out_title),
                            iconTint = MaterialTheme.colorScheme.error,
                            iconContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            trailing = {
                                Button(
                                    onClick = { showSignOutConfirmDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("sign_out_button")
                                ) {
                                    Text(stringResource(id = R.string.google_sign_out))
                                }
                            }
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Auto-lock Bottom Sheet
    if (showAutoLockSheet) {
        AutoLockBottomSheet(
            selectedSeconds = vaultSettings.autoLockSeconds,
            onSelect = { secs ->
                vaultViewModel.updateSettings(vaultSettings.copy(autoLockSeconds = secs))
                showAutoLockSheet = false
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.snackbar_autolock_changed))
                }
            },
            onDismiss = { showAutoLockSheet = false }
        )
    }

    // Dialog: Sign Out Google (Destructive)
    if (showSignOutConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_sign_out_title),
            message = stringResource(id = R.string.confirm_sign_out_message),
            confirmText = stringResource(id = R.string.google_sign_out),
            isDestructive = true,
            onConfirm = {
                showSignOutConfirmDialog = false
                val activity = context.findActivity()
                if (activity != null) {
                    vaultViewModel.signOutGoogle(activity) { success ->
                        scope.launch {
                            if (success) {
                                snackbarHostState.showSnackbar(context.getString(R.string.google_sign_out_success))
                            }
                        }
                    }
                }
            },
            onDismiss = { showSignOutConfirmDialog = false }
        )
    }

    // Dialog: Delete Cloud Copy (Destructive)
    if (showDeleteCloudConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_delete_cloud_copy_title),
            message = stringResource(id = R.string.confirm_delete_cloud_copy_message),
            confirmText = stringResource(id = R.string.delete),
            isDestructive = true,
            onConfirm = {
                showDeleteCloudConfirmDialog = false
                vaultViewModel.deleteCloudCopy { success, _ ->
                    scope.launch {
                        if (success) {
                            snackbarHostState.showSnackbar(context.getString(R.string.cloud_copy_deleted_success))
                        } else {
                            snackbarHostState.showSnackbar(context.getString(R.string.cloud_copy_delete_failed))
                        }
                    }
                }
            },
            onDismiss = { showDeleteCloudConfirmDialog = false }
        )
    }

    // Dialog: Disable PIN (Destructive)
    if (showDisablePinConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_disable_pin_title),
            message = stringResource(id = R.string.confirm_disable_pin_message),
            confirmText = stringResource(id = R.string.disable_pin),
            isDestructive = true,
            onConfirm = {
                showDisablePinConfirmDialog = false
                disablePinMasterPass = ""
                disablePinError = null
                showDisablePinMasterPassDialog = true
            },
            onDismiss = { showDisablePinConfirmDialog = false }
        )
    }

    // Dialog: Disable PIN Master Password Prompt
    if (showDisablePinMasterPassDialog) {
        AlertDialog(
            onDismissRequest = { showDisablePinMasterPassDialog = false },
            title = { Text(stringResource(id = R.string.disable_pin)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(id = R.string.enter_master_password_prompt),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = disablePinMasterPass,
                        onValueChange = { disablePinMasterPass = it; disablePinError = null },
                        label = { Text(stringResource(id = R.string.master_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("disable_pin_master_input")
                    )
                    if (disablePinError != null) {
                        Text(
                            text = disablePinError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vaultViewModel.disablePin(disablePinMasterPass.toCharArray()) { success, _ ->
                            if (success) {
                                showDisablePinMasterPassDialog = false
                                pinRefreshTick++
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.pin_disabled_success))
                                }
                            } else {
                                disablePinError = context.getString(R.string.error_wrong_current_password)
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.disable_pin))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDisablePinMasterPassDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Dialog: Change Master Password
    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text(stringResource(id = R.string.change_master_password)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentPass,
                        onValueChange = { currentPass = it; passwordError = null },
                        label = { Text(stringResource(id = R.string.current_master_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("current_password_input")
                    )
                    OutlinedTextField(
                        value = newPass,
                        onValueChange = { newPass = it; passwordError = null },
                        label = { Text(stringResource(id = R.string.new_master_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("new_password_input")
                    )
                    OutlinedTextField(
                        value = confirmPass,
                        onValueChange = { confirmPass = it; passwordError = null },
                        label = { Text(stringResource(id = R.string.confirm_new_master_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("confirm_password_input")
                    )
                    if (passwordError != null) {
                        Text(
                            text = passwordError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newPass.length < 10) {
                            passwordError = context.getString(R.string.error_password_too_short)
                        } else if (newPass != confirmPass) {
                            passwordError = context.getString(R.string.error_passwords_dont_match)
                        } else {
                            vaultViewModel.changeMasterPassword(currentPass.toCharArray(), newPass.toCharArray()) { success, _ ->
                                if (success) {
                                    showPasswordDialog = false
                                    currentPass = ""
                                    newPass = ""
                                    confirmPass = ""
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.success_password_changed))
                                    }
                                } else {
                                    passwordError = context.getString(R.string.error_wrong_current_password)
                                }
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPasswordDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Dialog: Verify Master Password for PIN Setup
    if (showPinMasterVerifyDialog) {
        AlertDialog(
            onDismissRequest = { showPinMasterVerifyDialog = false },
            title = { Text(stringResource(id = R.string.enter_master_password_prompt)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinMasterPass,
                        onValueChange = { pinMasterPass = it; pinError = null },
                        label = { Text(stringResource(id = R.string.master_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("pin_verify_master_password_input")
                    )
                    if (pinError != null) {
                        Text(
                            text = pinError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("pin_verify_master_error")
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vaultViewModel.unlockVault(pinMasterPass.toCharArray()) { success, _ ->
                            if (success) {
                                showPinMasterVerifyDialog = false
                                pinMasterPass = ""
                                pinError = null
                                if (onNavigateToPinSetup != null) {
                                    onNavigateToPinSetup(isChangingPin)
                                } else {
                                    showPinSetupDialog = true
                                }
                            } else {
                                pinError = context.getString(R.string.error_wrong_current_password)
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.action_change))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPinMasterVerifyDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Dialog: PIN Setup dialog fallback
    if (showPinSetupDialog) {
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = {
                Text(
                    if (isChangingPin) {
                        stringResource(id = R.string.change_pin)
                    } else {
                        stringResource(id = R.string.enable_pin)
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pinMasterPass,
                        onValueChange = { pinMasterPass = it; pinError = null },
                        label = { Text(stringResource(id = R.string.enter_master_password_prompt)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                    )
                    OutlinedTextField(
                        value = pinValue,
                        onValueChange = {
                            if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                                pinValue = it
                                pinError = null
                            }
                        },
                        label = { Text(stringResource(id = R.string.new_pin_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                    )
                    OutlinedTextField(
                        value = pinConfirmValue,
                        onValueChange = {
                            if (it.length <= 6 && it.all { ch -> ch.isDigit() }) {
                                pinConfirmValue = it
                                pinError = null
                            }
                        },
                        label = { Text(stringResource(id = R.string.confirm_new_pin_label)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                    )
                    if (pinError != null) {
                        Text(
                            text = pinError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (pinValue.length != 6 || !pinValue.all { it.isDigit() }) {
                            pinError = context.getString(R.string.error_pin_must_be_6_digits)
                        } else if (pinValue != pinConfirmValue) {
                            pinError = context.getString(R.string.error_pins_do_not_match)
                        } else {
                            vaultViewModel.enablePin(pinMasterPass.toCharArray(), pinValue) { success, _ ->
                                if (success) {
                                    showPinSetupDialog = false
                                    pinRefreshTick++
                                    val msg = if (isChangingPin) {
                                        context.getString(R.string.pin_changed_success)
                                    } else {
                                        context.getString(R.string.pin_enabled_success)
                                    }
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                } else {
                                    pinError = context.getString(R.string.error_wrong_current_password)
                                }
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPinSetupDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Dialog: Regenerate Recovery Key Confirm (Destructive)
    if (showRegenerateRecoveryConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_regenerate_recovery_title),
            message = stringResource(id = R.string.confirm_regenerate_recovery_message),
            confirmText = stringResource(id = R.string.regenerate),
            isDestructive = true,
            onConfirm = {
                showRegenerateRecoveryConfirmDialog = false
                regenMasterPass = ""
                regenError = null
                showRegenerateRecoveryMasterPassDialog = true
            },
            onDismiss = { showRegenerateRecoveryConfirmDialog = false }
        )
    }

    // Dialog: Regenerate Recovery Key Master Password Prompt
    if (showRegenerateRecoveryMasterPassDialog) {
        AlertDialog(
            onDismissRequest = { showRegenerateRecoveryMasterPassDialog = false },
            title = { Text(stringResource(id = R.string.regenerate_recovery_key)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(id = R.string.regenerate_recovery_subtitle),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = regenMasterPass,
                        onValueChange = { regenMasterPass = it; regenError = null },
                        label = { Text(stringResource(id = R.string.master_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("regen_master_input")
                    )
                    if (regenError != null) {
                        Text(
                            text = regenError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vaultViewModel.regenerateRecoveryKey(regenMasterPass.toCharArray()) { success, newKeyBytes ->
                            if (success && newKeyBytes != null) {
                                showRegenerateRecoveryMasterPassDialog = false
                                newlyGeneratedRecoveryKeyBytes = newKeyBytes
                                showNewRecoveryKeyDialog = true
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.recovery_regenerated_success))
                                }
                            } else {
                                regenError = context.getString(R.string.error_wrong_current_password)
                            }
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.regenerate))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showRegenerateRecoveryMasterPassDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Dialog: Show Newly Generated Recovery Key
    if (showNewRecoveryKeyDialog && newlyGeneratedRecoveryKeyBytes != null) {
        val keyBytes = newlyGeneratedRecoveryKeyBytes!!
        val formattedKey = remember(keyBytes) {
            RecoveryManager.bytesToBase32Formatted(keyBytes)
        }
        AlertDialog(
            onDismissRequest = {
                showNewRecoveryKeyDialog = false
                newlyGeneratedRecoveryKeyBytes = null
            },
            title = { Text(stringResource(id = R.string.recovery_regenerate_dialog_title)) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(id = R.string.recovery_key_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = formattedKey,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(formattedKey))
                            scope.launch {
                                snackbarHostState.showSnackbar(context.getString(R.string.recovery_key_copied))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = stringResource(id = R.string.copy_recovery_key)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(id = R.string.copy_recovery_key))
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNewRecoveryKeyDialog = false
                        newlyGeneratedRecoveryKeyBytes = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.action_close))
                }
            }
        )
    }
}
