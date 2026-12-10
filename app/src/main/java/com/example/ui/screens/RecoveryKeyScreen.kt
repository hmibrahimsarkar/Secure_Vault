package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.security.RecoveryManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecoveryKeyScreen(
    recoveryKeyBytes: ByteArray,
    onConfirmed: () -> Unit
) {
    val context = LocalContext.current
    val formattedKey = remember(recoveryKeyBytes) {
        RecoveryManager.bytesToBase32Formatted(recoveryKeyBytes)
    }
    
    val challenge = remember(formattedKey) {
        RecoveryManager.generateConfirmationChallenge(formattedKey)
    }

    val userInputs = remember { mutableStateMapOf<Int, String>() }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isConfirmedSaved by remember { mutableStateOf(false) }
    var showPrintView by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    Scaffold(
        modifier = Modifier.testTag("recovery_key_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(id = R.string.recovery_key_title)) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(id = R.string.recovery_key_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = formattedKey,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.sp
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("recovery_key_text")
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Recovery Key", formattedKey)
                                clipboard.setPrimaryClip(clip)
                                scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.recovery_key_copied))
                                }
                            },
                            modifier = Modifier.testTag("copy_recovery_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(id = R.string.copy_recovery_key))
                        }

                        OutlinedButton(
                            onClick = { showPrintView = true },
                            modifier = Modifier.testTag("print_recovery_button")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(id = R.string.print_friendly))
                        }
                    }
                }
            }

            Text(
                text = stringResource(id = R.string.recovery_key_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // Confirmation Challenge
            Text(
                text = stringResource(id = R.string.recovery_challenge_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(id = R.string.recovery_challenge_prompt),
                style = MaterialTheme.typography.bodySmall
            )

            challenge.forEach { (pos, expectedChar) ->
                OutlinedTextField(
                    value = userInputs[pos] ?: "",
                    onValueChange = { valStr ->
                        if (valStr.isNotEmpty()) {
                            userInputs[pos] = valStr.takeLast(1).uppercase()
                        } else {
                            userInputs.remove(pos)
                        }
                        errorMessage = null
                    },
                    label = { Text(stringResource(id = R.string.character_at_position, pos)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recovery_challenge_input_$pos")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = isConfirmedSaved,
                    onCheckedChange = { isConfirmedSaved = it },
                    modifier = Modifier.testTag("recovery_confirm_checkbox")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.confirm_saved),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Button(
                onClick = {
                    val allCorrect = challenge.all { (pos, expectedChar) ->
                        userInputs[pos]?.uppercase() == expectedChar.toString()
                    }
                    if (!allCorrect) {
                        errorMessage = "Incorrect confirmation characters. Please check and try again."
                    } else if (!isConfirmedSaved) {
                        errorMessage = "Please confirm you have saved your recovery key."
                    } else {
                        onConfirmed()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("recovery_continue_button")
            ) {
                Text(stringResource(id = R.string.save))
            }
        }
    }

    if (showPrintView) {
        AlertDialog(
            onDismissRequest = { showPrintView = false },
            title = { Text(stringResource(id = R.string.print_friendly)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SECURE VAULT EMERGENCY RECOVERY KEY", fontWeight = FontWeight.Bold)
                    Text(formattedKey, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    Text(stringResource(id = R.string.recovery_key_warning), color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrintView = false }) {
                    Text("Close")
                }
            }
        )
    }
}
