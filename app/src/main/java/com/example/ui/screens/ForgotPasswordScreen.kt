package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.viewmodel.VaultViewModel

@Composable
fun ForgotPasswordScreen(
    viewModel: VaultViewModel,
    onSuccess: (ByteArray) -> Unit,
    onBack: () -> Unit
) {
    var recoveryKeyInput by remember { mutableStateOf("") }
    var newMaster by remember { mutableStateOf("") }
    var confirmNewMaster by remember { mutableStateOf("") }
    var newMasterVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isStepTwo by remember { mutableStateOf(false) }
    var recoveredVk by remember { mutableStateOf<ByteArray?>(null) }

    val isBusy by viewModel.isBusy.collectAsState()

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("forgot_password_screen"),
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
            Text(
                text = stringResource(id = R.string.forgot_password),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(id = R.string.forgot_password_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(24.dp))

            if (!isStepTwo) {
                OutlinedTextField(
                    value = recoveryKeyInput,
                    onValueChange = { recoveryKeyInput = it; errorMessage = null },
                    label = { Text(stringResource(id = R.string.recovery_key_input)) },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forgot_recovery_input")
                )
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = stringResource(id = R.string.recovery_lost_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("recovery_lost_warning_text")
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("forgot_error_text")
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        try {
                            val cleanKey = recoveryKeyInput.trim()
                            if (cleanKey.isEmpty()) {
                                errorMessage = "Please enter your recovery key."
                                return@Button
                            }
                            val keyBytes = com.example.security.RecoveryManager.parseBase32ToBytes(cleanKey)
                            viewModel.unlockVaultWithRecoveryKey(keyBytes) { success, vk ->
                                if (success && vk != null) {
                                    recoveredVk = vk
                                    isStepTwo = true
                                } else {
                                    errorMessage = "Incorrect recovery key."
                                }
                            }
                        } catch (e: Exception) {
                            errorMessage = "Invalid recovery key format."
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("forgot_verify_button")
                ) {
                    Text(stringResource(id = R.string.unlock_button))
                }
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(id = R.string.cancel))
                }
            } else {
                // Step 2: Enter new master password
                OutlinedTextField(
                    value = newMaster,
                    onValueChange = { newMaster = it; errorMessage = null },
                    label = { Text(stringResource(id = R.string.new_master_password)) },
                    singleLine = true,
                    visualTransformation = if (newMasterVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        val image = if (newMasterVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility
                        IconButton(onClick = { newMasterVisible = !newMasterVisible }) {
                            Icon(image, contentDescription = null)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forgot_new_master_input")
                )
                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = confirmNewMaster,
                    onValueChange = { confirmNewMaster = it; errorMessage = null },
                    label = { Text(stringResource(id = R.string.confirm_new_master_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("forgot_confirm_master_input")
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        if (newMaster.length < 10) {
                            errorMessage = "Password must be at least 10 characters."
                        } else if (newMaster != confirmNewMaster) {
                            errorMessage = "Passwords do not match."
                        } else {
                            val vk = recoveredVk
                            if (vk != null) {
                                viewModel.resetMasterPasswordWithRecoveredVk(newMaster.toCharArray(), vk) { newRecoveryBytes ->
                                    onSuccess(newRecoveryBytes)
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("forgot_reset_button")
                ) {
                    Text(stringResource(id = R.string.reset_master_password))
                }
            }
        }
    }
}
