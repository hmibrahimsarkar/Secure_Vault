package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.viewmodel.LockReason
import com.example.viewmodel.UnlockMode
import com.example.viewmodel.UnlockViewModel
import com.example.viewmodel.VaultViewModel

@Composable
fun UnlockScreen(
    viewModel: VaultViewModel,
    onUnlocked: () -> Unit,
    onForgot: () -> Unit,
    modifier: Modifier = Modifier,
    unlockViewModel: UnlockViewModel = viewModel(),
    initialMode: UnlockMode? = null
) {
    val context = LocalContext.current
    val currentMode by unlockViewModel.currentMode.collectAsState()
    val availableModes by unlockViewModel.availableModes.collectAsState()
    val lockReason by viewModel.lockReason.collectAsState()

    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var errorResKey by remember { mutableStateOf<String?>(null) }

    val isBusy by viewModel.isBusy.collectAsState()
    val lockoutSeconds by viewModel.lockoutSecondsRemaining.collectAsState()

    // Evaluate unlock mode on initial composition and when lock reason or status updates
    LaunchedEffect(lockReason, viewModel.isColdStart, initialMode) {
        if (initialMode != null) {
            unlockViewModel.setModeOverride(initialMode)
        } else {
            val settings = viewModel.getEffectiveSettings()
            unlockViewModel.evaluateUnlockMode(
                context = context,
                settings = settings,
                isColdStart = viewModel.isColdStart,
                lockReason = lockReason,
                isMasterPasswordChanged = viewModel.isMasterPasswordChanged
            )
        }
    }

    if (currentMode == UnlockMode.PIN || currentMode == UnlockMode.BIOMETRIC) {
        PinUnlockScreen(
            onPinSubmit = { pin ->
                viewModel.unlockVaultWithPin(pin) { success, errKey ->
                    if (success) {
                        onUnlocked()
                    } else {
                        errorResKey = errKey
                    }
                }
            },
            onBiometricSuccess = {
                viewModel.unlockVaultWithBiometric { success, errKey ->
                    if (success) {
                        onUnlocked()
                    } else {
                        errorResKey = errKey
                    }
                }
            },
            onSwitchToMaster = {
                errorResKey = null
                unlockViewModel.setModeOverride(UnlockMode.MASTER_ONLY)
            },
            onForgotPassword = onForgot,
            isBiometricAvailable = (currentMode == UnlockMode.BIOMETRIC),
            lockReason = lockReason,
            lockoutSecondsRemaining = lockoutSeconds,
            isBusy = isBusy,
            errorMessage = errorResKey,
            modifier = modifier
        )
    } else {
        // MASTER_ONLY mode
        val submitUnlock = {
            if (lockoutSeconds <= 0 && password.isNotEmpty()) {
                viewModel.unlockVault(password.toCharArray()) { success, errKey ->
                    if (success) {
                        onUnlocked()
                    } else {
                        errorResKey = errKey
                    }
                }
            }
        }

        Surface(
            modifier = modifier
                .fillMaxSize()
                .testTag("unlock_screen"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Auto-lock inactivity banner
                if (lockReason == LockReason.AUTO_LOCK) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp)
                            .testTag("auto_lock_inactivity_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(id = R.string.locked_due_to_inactivity),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text(
                    text = stringResource(id = R.string.unlock_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(id = R.string.unlock_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(32.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; errorResKey = null },
                    label = { Text(stringResource(id = R.string.master_password)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitUnlock() }),
                    trailingIcon = {
                        val image = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(image, contentDescription = null)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .testTag("unlock_password_input")
                )

                if (errorResKey != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(id = R.string.error_wrong_password),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("unlock_error_text")
                    )
                }

                if (lockoutSeconds > 0) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(id = R.string.locked_out_message, lockoutSeconds),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("lockout_timer_text")
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.testTag("unlock_progress"))
                } else {
                    Button(
                        onClick = submitUnlock,
                        enabled = lockoutSeconds <= 0 && password.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("unlock_button")
                    ) {
                        Text(text = stringResource(id = R.string.unlock_button))
                    }

                    if (UnlockMode.PIN in availableModes) {
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                errorResKey = null
                                unlockViewModel.setModeOverride(
                                    if (UnlockMode.BIOMETRIC in availableModes) UnlockMode.BIOMETRIC else UnlockMode.PIN
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("switch_to_pin_button")
                        ) {
                            Text(text = stringResource(id = R.string.pin_use_pin))
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(
                        onClick = onForgot,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("forgot_password_button")
                    ) {
                        Text(text = stringResource(id = R.string.forgot_password))
                    }
                }
            }
        }
    }
}
