package com.example.ui.screens

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cloud.SyncResult
import com.example.data.VaultSettings
import com.example.security.BiometricHelper
import com.example.security.RecoveryManager
import com.example.security.findActivity
import com.example.security.findFragmentActivity
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.SyncStatusBadge
import com.example.viewmodel.SettingsViewModel
import com.example.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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

    // Always read live PIN configuration status synced with vaultSettings
    var pinRefreshTick by remember { mutableIntStateOf(0) }
    val hasPinConfigured = remember(vaultSettings, pinRefreshTick) {
        vaultViewModel.isPinConfigured()
    }

    // Dialog states
    var showPasswordDialog by remember { mutableStateOf(false) }
    var currentPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var confirmPass by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }

    // PIN dialog states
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

    // Recovery key dialog states
    var showRegenerateRecoveryConfirmDialog by remember { mutableStateOf(false) }
    var showRegenerateRecoveryMasterPassDialog by remember { mutableStateOf(false) }
    var regenMasterPass by remember { mutableStateOf("") }
    var regenError by remember { mutableStateOf<String?>(null) }
    var newlyGeneratedRecoveryKeyBytes by remember { mutableStateOf<ByteArray?>(null) }
    var showNewRecoveryKeyDialog by remember { mutableStateOf(false) }

    // Cloud dialog states
    var showDeleteCloudConfirmDialog by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.testTag("settings_screen"),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(id = R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    SyncStatusBadge(
                        syncStatus = syncStatus,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // ==========================================
                // Section 1: Google Account & Cloud Sync
                // ==========================================
                SettingsSectionHeader(
                    icon = Icons.Default.CloudSync,
                    title = stringResource(id = R.string.google_account_section_title)
                )

                SettingsCardContainer {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SettingsIconBadge(
                                icon = if (isCloudConnected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                tint = if (isCloudConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.sync_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isCloudConnected) {
                                        stringResource(id = R.string.google_account_status_connected)
                                    } else {
                                        stringResource(id = R.string.google_account_status_disconnected)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCloudConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }
                        }

                        // Account Action Buttons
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("google_sign_in_button")
                            ) {
                                Icon(
                                    Icons.Default.AccountCircle,
                                    contentDescription = stringResource(id = R.string.google_sign_in)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(id = R.string.google_sign_in))
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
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
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("google_sign_out_button")
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.google_sign_out),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = { showDeleteCloudConfirmDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("delete_cloud_copy_button")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteForever,
                                        contentDescription = stringResource(id = R.string.delete_cloud_copy),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(id = R.string.delete_cloud_copy),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Sync on/off toggle
                        SettingsToggleRow(
                            title = stringResource(id = R.string.sync_enabled_title),
                            subtitle = stringResource(id = R.string.sync_enabled_desc),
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
                            testTag = "sync_enabled_switch"
                        )

                        // Wi-Fi only toggle
                        SettingsToggleRow(
                            title = stringResource(id = R.string.sync_wifi_only),
                            subtitle = stringResource(id = R.string.sync_wifi_only_desc),
                            checked = vaultSettings.syncWifiOnly,
                            onCheckedChange = { isChecked ->
                                vaultViewModel.updateSettings(vaultSettings.copy(syncWifiOnly = isChecked))
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (isChecked) "Wi-Fi only sync enabled" else "Mobile data sync allowed"
                                    )
                                }
                            },
                            testTag = "sync_wifi_switch"
                        )

                        // Sync Now Button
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
                                                    snackbarHostState.showSnackbar(
                                                        context.getString(R.string.sync_triggered_failed, errMsg)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("sync_now_button")
                        ) {
                            Icon(
                                Icons.Default.Sync,
                                contentDescription = stringResource(id = R.string.sync_now)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(id = R.string.sync_now))
                        }
                    }
                }

                // ==========================================
                // Section 2: Security & Credentials
                // ==========================================
                Spacer(modifier = Modifier.height(2.dp))
                SettingsSectionHeader(
                    icon = Icons.Default.Shield,
                    title = stringResource(id = R.string.security_section_title)
                )

                // Master Password Card
                SettingsCardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(icon = Icons.Default.VpnKey)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.change_master_password),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(id = R.string.change_master_password_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                        FilledTonalButton(
                            onClick = { showPasswordDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("change_password_button")
                        ) {
                            Text(stringResource(id = R.string.action_change))
                        }
                    }
                }

                // 6-Digit PIN Card
                SettingsCardContainer {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SettingsIconBadge(icon = Icons.Default.Pin)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(id = R.string.pin_section_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (hasPinConfigured) {
                                        stringResource(id = R.string.pin_status_enabled)
                                    } else {
                                        stringResource(id = R.string.pin_status_disabled)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (hasPinConfigured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                )
                            }
                            StatusPillBadge(active = hasPinConfigured)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (!hasPinConfigured) {
                                Button(
                                    onClick = {
                                        isChangingPin = false
                                        pinMasterPass = ""
                                        pinError = null
                                        showPinMasterVerifyDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("enable_pin_button")
                                ) {
                                    Text(stringResource(id = R.string.enable_pin))
                                }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        isChangingPin = true
                                        pinMasterPass = ""
                                        pinError = null
                                        showPinMasterVerifyDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("change_pin_button")
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.change_pin),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Button(
                                    onClick = { showDisablePinConfirmDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("disable_pin_button")
                                ) {
                                    Text(
                                        text = stringResource(id = R.string.disable_pin),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Biometric Unlock Card
                SettingsCardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(icon = Icons.Default.Fingerprint)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.biometric_toggle_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (!hasPinConfigured) {
                                    stringResource(id = R.string.biometric_requires_pin_hint)
                                } else {
                                    stringResource(id = R.string.biometric_toggle_desc)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!hasPinConfigured) {
                                    MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                }
                            )
                        }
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("biometric_switch")
                        )
                    }
                }

                // Emergency Recovery Key Card
                SettingsCardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(icon = Icons.Default.Key)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.recovery_section_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(id = R.string.recovery_status_active),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                        Button(
                            onClick = { showRegenerateRecoveryConfirmDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("regenerate_recovery_button")
                        ) {
                            Text(stringResource(id = R.string.regenerate))
                        }
                    }
                }

                // ==========================================
                // Section 3: Preferences & Appearance
                // ==========================================
                Spacer(modifier = Modifier.height(2.dp))
                SettingsSectionHeader(
                    icon = Icons.Default.Tune,
                    title = stringResource(id = R.string.preferences_section_title)
                )

                // Language Card
                SettingsCardContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIconBadge(icon = Icons.Default.Language)
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = stringResource(id = R.string.language_setting),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = currentLang == "bn",
                                onClick = {
                                    settingsViewModel.setLanguage("bn")
                                    scope.launch { snackbarHostState.showSnackbar("ভাষা পরিবর্তন করা হয়েছে") }
                                },
                                label = { Text("বাংলা") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("lang_bn_chip")
                            )
                            FilterChip(
                                selected = currentLang == "en",
                                onClick = {
                                    settingsViewModel.setLanguage("en")
                                    scope.launch { snackbarHostState.showSnackbar("Language changed to English") }
                                },
                                label = { Text("English") },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("lang_en_chip")
                            )
                        }
                    }
                }

                // Theme Card
                SettingsCardContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIconBadge(icon = Icons.Default.Palette)
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = stringResource(id = R.string.theme_setting),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = currentTheme == "system",
                                onClick = {
                                    settingsViewModel.setTheme("system")
                                    scope.launch { snackbarHostState.showSnackbar("System theme set") }
                                },
                                label = { Text(stringResource(id = R.string.theme_system)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("theme_system_chip")
                            )
                            FilterChip(
                                selected = currentTheme == "light",
                                onClick = {
                                    settingsViewModel.setTheme("light")
                                    scope.launch { snackbarHostState.showSnackbar("Light theme set") }
                                },
                                label = { Text(stringResource(id = R.string.theme_light)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("theme_light_chip")
                            )
                            FilterChip(
                                selected = currentTheme == "dark",
                                onClick = {
                                    settingsViewModel.setTheme("dark")
                                    scope.launch { snackbarHostState.showSnackbar("Dark theme set") }
                                },
                                label = { Text(stringResource(id = R.string.theme_dark)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("theme_dark_chip")
                            )
                        }
                    }
                }

                // Auto-lock Duration Card
                SettingsCardContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SettingsIconBadge(icon = Icons.Default.Timer)
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = stringResource(id = R.string.auto_lock_duration),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val timeouts = listOf(30, 60, 120, 300, 600, 900, 1800, 0)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            timeouts.forEach { secs ->
                                val labelRes = when (secs) {
                                    30 -> R.string.autolock_30_sec
                                    60 -> R.string.autolock_1_min
                                    120 -> R.string.autolock_2_min
                                    300 -> R.string.autolock_5_min
                                    600 -> R.string.autolock_10_min
                                    900 -> R.string.autolock_15_min
                                    1800 -> R.string.autolock_30_min
                                    else -> R.string.autolock_never
                                }
                                FilterChip(
                                    selected = vaultSettings.autoLockSeconds == secs,
                                    onClick = {
                                        vaultViewModel.updateSettings(vaultSettings.copy(autoLockSeconds = secs))
                                        scope.launch { snackbarHostState.showSnackbar("Auto-lock updated") }
                                    },
                                    label = { Text(stringResource(id = labelRes)) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("autolock_${secs}_chip")
                                )
                            }
                        }
                    }
                }

                // Default Generator Length Card
                SettingsCardContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                SettingsIconBadge(icon = Icons.Default.Password)
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = stringResource(id = R.string.default_generator_length),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${vaultSettings.defaultGeneratorLength}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Slider(
                            value = vaultSettings.defaultGeneratorLength.toFloat(),
                            onValueChange = { newVal ->
                                vaultViewModel.updateSettings(vaultSettings.copy(defaultGeneratorLength = newVal.toInt()))
                            },
                            valueRange = 8f..32f,
                            steps = 23,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("default_generator_slider")
                        )
                    }
                }

                // ==========================================
                // Section 4: Information, Legal & Support
                // ==========================================
                Spacer(modifier = Modifier.height(2.dp))
                SettingsSectionHeader(
                    icon = Icons.Default.Info,
                    title = stringResource(id = R.string.legal_support_section_title)
                )

                // App Update Card
                val updateManager = remember { com.example.update.AppUpdateManager.getInstance(context) }
                val isCheckingUpdate by updateManager.isChecking.collectAsState()

                SettingsCardContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsIconBadge(icon = Icons.Default.SystemUpdate)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(id = R.string.update_check_button),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "v${com.example.BuildConfig.VERSION_NAME} • ${stringResource(id = R.string.app_name)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }

                        if (isCheckingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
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
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("check_updates_button")
                            ) {
                                Text(stringResource(id = R.string.update_check_button))
                            }
                        }
                    }
                }

                // About Secure Vault Card
                SettingsNavigationCard(
                    icon = Icons.Default.Shield,
                    title = stringResource(id = R.string.about_title),
                    subtitle = stringResource(id = R.string.developer_name),
                    testTag = "about_app_card",
                    onClick = { onNavigateToAbout?.invoke() }
                )

                // Privacy Policy Card
                SettingsNavigationCard(
                    icon = Icons.Default.PrivacyTip,
                    title = stringResource(id = R.string.privacy_policy_title),
                    subtitle = stringResource(id = R.string.privacy_policy_subtitle),
                    testTag = "privacy_policy_card",
                    onClick = { onNavigateToPrivacy?.invoke() }
                )

                // Terms of Service Card
                SettingsNavigationCard(
                    icon = Icons.Default.Gavel,
                    title = stringResource(id = R.string.terms_title),
                    subtitle = stringResource(id = R.string.terms_subtitle),
                    testTag = "terms_of_service_card",
                    onClick = { onNavigateToTerms?.invoke() }
                )

                // Help & FAQ Card
                SettingsNavigationCard(
                    icon = Icons.Default.HelpOutline,
                    title = stringResource(id = R.string.faq_title),
                    subtitle = stringResource(id = R.string.faq_subtitle),
                    testTag = "faq_card",
                    onClick = { onNavigateToFaq?.invoke() }
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // ==========================================
    // Dialog: Delete Cloud Copy Confirm
    // ==========================================
    if (showDeleteCloudConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_delete_cloud_copy_title),
            message = stringResource(id = R.string.confirm_delete_cloud_copy_message),
            confirmText = stringResource(id = R.string.delete),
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

    // ==========================================
    // Dialog: Change Master Password
    // ==========================================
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_change_password")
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

    // ==========================================
    // Dialog: Verify Master Password for PIN Setup
    // ==========================================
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pin_verify_master_confirm_button")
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

    // ==========================================
    // Dialog: Set Up / Change PIN Dialog
    // ==========================================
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
                            .testTag("pin_master_password_input")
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
                            .testTag("pin_new_input")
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
                            .testTag("pin_confirm_input")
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pin_submit_button")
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

    // ==========================================
    // Dialog: Disable PIN ConfirmDialog
    // ==========================================
    if (showDisablePinConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_disable_pin_title),
            message = stringResource(id = R.string.confirm_disable_pin_message),
            confirmText = stringResource(id = R.string.disable_pin),
            onConfirm = {
                showDisablePinConfirmDialog = false
                disablePinMasterPass = ""
                disablePinError = null
                showDisablePinMasterPassDialog = true
            },
            onDismiss = { showDisablePinConfirmDialog = false }
        )
    }

    // ==========================================
    // Dialog: Disable PIN Master Password Prompt
    // ==========================================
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_disable_pin_button")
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

    // ==========================================
    // Dialog: Regenerate Recovery Key ConfirmDialog
    // ==========================================
    if (showRegenerateRecoveryConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.confirm_regenerate_recovery_title),
            message = stringResource(id = R.string.confirm_regenerate_recovery_message),
            confirmText = stringResource(id = R.string.regenerate),
            onConfirm = {
                showRegenerateRecoveryConfirmDialog = false
                regenMasterPass = ""
                regenError = null
                showRegenerateRecoveryMasterPassDialog = true
            },
            onDismiss = { showRegenerateRecoveryConfirmDialog = false }
        )
    }

    // ==========================================
    // Dialog: Regenerate Recovery Key Master Password Prompt
    // ==========================================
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_regen_recovery_button")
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

    // ==========================================
    // Dialog: Show Newly Generated Recovery Key
    // ==========================================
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
                        shape = RoundedCornerShape(8.dp),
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

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun SettingsCardContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = Modifier.size(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun StatusPillBadge(active: Boolean) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Text(
            text = stringResource(id = if (active) R.string.status_active else R.string.status_inactive),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag(testTag)
        )
    }
}

@Composable
private fun SettingsNavigationCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsIconBadge(icon = icon)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}
