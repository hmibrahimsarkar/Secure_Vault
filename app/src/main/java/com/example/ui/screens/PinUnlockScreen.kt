package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.BiometricHelper
import com.example.security.findFragmentActivity
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.PinKeypad
import com.example.viewmodel.LockReason

@Composable
fun PinUnlockScreen(
    onPinSubmit: (String) -> Unit,
    onBiometricSuccess: () -> Unit,
    onSwitchToMaster: () -> Unit,
    onForgotPassword: () -> Unit,
    isBiometricAvailable: Boolean,
    lockReason: LockReason,
    lockoutSecondsRemaining: Int,
    isBusy: Boolean,
    errorMessage: String?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }
    var hasPromptedBiometric by remember { mutableStateOf(false) }

    val activity = remember(context) { context.findFragmentActivity() }

    val triggerBiometricPrompt: () -> Unit = {
        if (activity != null && isBiometricAvailable && lockoutSecondsRemaining <= 0) {
            BiometricHelper.showBiometricPrompt(
                activity = activity,
                title = context.getString(R.string.biometric_prompt_title),
                subtitle = context.getString(R.string.biometric_prompt_subtitle),
                negativeButtonText = context.getString(R.string.pin_use_pin),
                onSuccess = {
                    onBiometricSuccess()
                },
                onErrorOrCancel = { _, _ ->
                    // Fall back to PIN keypad with zero lockout penalty
                }
            )
        }
    }

    // Launch BiometricPrompt automatically on screen open if available
    LaunchedEffect(isBiometricAvailable) {
        if (isBiometricAvailable && !hasPromptedBiometric && lockoutSecondsRemaining <= 0) {
            hasPromptedBiometric = true
            triggerBiometricPrompt()
        }
    }

    // Reset entered PIN when errorMessage changes or on submit
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            enteredPin = ""
        }
    }

    val handleDigitClick: (Char) -> Unit = { digit ->
        localError = null
        if (lockoutSecondsRemaining <= 0 && enteredPin.length < 6) {
            val newPin = enteredPin + digit
            enteredPin = newPin
            if (newPin.length == 6) {
                onPinSubmit(newPin)
            }
        }
    }

    val handleDeleteClick: () -> Unit = {
        localError = null
        if (enteredPin.isNotEmpty()) {
            enteredPin = enteredPin.dropLast(1)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .testTag("pin_unlock_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                // Auto-lock inactivity banner
                if (lockReason == LockReason.AUTO_LOCK) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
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
                    text = stringResource(id = R.string.pin_unlock_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("pin_unlock_title")
                )

                Spacer(modifier = Modifier.height(32.dp))

                PinDotsIndicator(
                    length = enteredPin.length,
                    maxDigits = 6
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Lockout countdown or error message
                if (lockoutSecondsRemaining > 0) {
                    Text(
                        text = stringResource(id = R.string.locked_out_message, lockoutSecondsRemaining),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("pin_lockout_timer_text")
                    )
                } else if (errorMessage != null || localError != null) {
                    Text(
                        text = stringResource(id = R.string.error_wrong_pin),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("pin_unlock_error_text")
                    )
                } else if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("pin_unlock_progress")
                    )
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                PinKeypad(
                    onDigitClick = handleDigitClick,
                    onDeleteClick = handleDeleteClick,
                    enabled = lockoutSecondsRemaining <= 0 && !isBusy,
                    leftAction = if (isBiometricAvailable) {
                        {
                            IconButton(
                                onClick = triggerBiometricPrompt,
                                enabled = lockoutSecondsRemaining <= 0 && !isBusy,
                                modifier = Modifier
                                    .size(72.dp)
                                    .testTag("pin_biometric_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Fingerprint,
                                    contentDescription = stringResource(id = R.string.unlock_biometric),
                                    modifier = Modifier.size(36.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Secondary actions: Use Master Password & Forgot Password
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onSwitchToMaster,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("use_master_password_button")
                    ) {
                        Text(text = stringResource(id = R.string.pin_use_master_password))
                    }

                    TextButton(
                        onClick = onForgotPassword,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pin_forgot_password_button")
                    ) {
                        Text(text = stringResource(id = R.string.forgot_password))
                    }
                }
            }
        }
    }
}
