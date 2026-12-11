package com.example.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.export.RecoveryKeyExporter
import com.example.security.RecoveryManager
import com.example.ui.components.ConfirmDialog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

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

    val focusRequesters = remember { List(challenge.size) { FocusRequester() } }
    val userInputs = remember { mutableStateMapOf<Int, String>() }
    val fieldErrors = remember { mutableStateMapOf<Int, Boolean>() }
    var isConfirmedSaved by remember { mutableStateOf(false) }
    var showPdfConfirmDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var copyTimerJob by remember { mutableStateOf<Job?>(null) }

    // Screen disposal cleanup: cancel copy timer and delete temporary cache print file
    DisposableEffect(Unit) {
        onDispose {
            copyTimerJob?.cancel()
            val tempFile = File(context.cacheDir, "recovery_print.pdf")
            RecoveryKeyExporter.cleanupTempFile(tempFile)
        }
    }

    Scaffold(
        modifier = Modifier.testTag("recovery_key_screen"),
        contentWindowInsets = WindowInsets.safeDrawing,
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
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(id = R.string.recovery_key_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Recovery Key Display Card with Three Equal Buttons
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Non-selectable Monospace Key wrapping on small screens without overflow
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp
                    ) {
                        DisableSelection {
                            Text(
                                text = formattedKey.replace("-", "-\u200B"),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    letterSpacing = 1.sp,
                                    textAlign = TextAlign.Center
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                                    .testTag("recovery_key_text")
                            )
                        }
                    }

                    // Column of Three Equal, Consistent Buttons (52.dp height, RoundedCornerShape(26.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Copy Button
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Recovery Key", formattedKey).apply {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        description.extras = PersistableBundle().apply {
                                            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                                        }
                                    }
                                }
                                clipboard.setPrimaryClip(clip)

                                copyTimerJob?.cancel()
                                copyTimerJob = scope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.recovery_key_copied_timer))
                                    delay(30_000L)
                                    val currentClip = clipboard.primaryClip
                                    if (currentClip != null && currentClip.itemCount > 0) {
                                        val text = currentClip.getItemAt(0)?.text?.toString()
                                        if (text == formattedKey) {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                                clipboard.clearPrimaryClip()
                                            } else {
                                                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                                            }
                                            snackbarHostState.showSnackbar(context.getString(R.string.clipboard_cleared))
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("copy_recovery_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(id = R.string.copy_recovery_key))
                        }

                        // 2. Print Button
                        OutlinedButton(
                            onClick = {
                                val activity = context.findActivity()
                                if (activity != null) {
                                    RecoveryKeyExporter.printRecoveryKey(
                                        activity = activity,
                                        formattedKey = formattedKey,
                                        onError = { errorMsg ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(errorMsg)
                                            }
                                        }
                                    )
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar(context.getString(R.string.print_service_unavailable))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("print_recovery_button")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(id = R.string.print_recovery_key))
                        }

                        // 3. Save as PDF Button
                        OutlinedButton(
                            onClick = { showPdfConfirmDialog = true },
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_pdf_recovery_button")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(id = R.string.save_recovery_pdf))
                        }
                    }
                }
            }

            // Warning Notice
            Text(
                text = stringResource(id = R.string.recovery_key_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // Confirmation Challenge Section
            Text(
                text = stringResource(id = R.string.recovery_challenge_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(id = R.string.recovery_challenge_prompt),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )

            challenge.forEachIndexed { index, (pos, _) ->
                val currentVal = userInputs[pos] ?: ""
                val hasError = fieldErrors[pos] == true

                OutlinedTextField(
                    value = currentVal,
                    onValueChange = { newVal ->
                        val char = newVal.takeLast(1).uppercase()
                        userInputs[pos] = char
                        fieldErrors[pos] = false
                        if (char.isNotEmpty() && index < challenge.size - 1) {
                            focusRequesters[index + 1].requestFocus()
                        }
                    },
                    label = {
                        Text(stringResource(id = R.string.challenge_char_label, index + 1, pos))
                    },
                    singleLine = true,
                    isError = hasError,
                    supportingText = {
                        if (hasError) {
                            Text(
                                text = stringResource(id = R.string.error_wrong_character),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Text,
                        capitalization = KeyboardCapitalization.Characters
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequesters[index])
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

            // Continue Button (disabled until all 4 positions filled and checkbox confirmed)
            val allPositionsFilled = challenge.all { (pos, _) -> !userInputs[pos].isNullOrBlank() }
            val canSubmit = allPositionsFilled && isConfirmedSaved

            Button(
                onClick = {
                    var anyWrong = false
                    challenge.forEach { (pos, expectedChar) ->
                        val inputChar = userInputs[pos]?.trim()?.uppercase() ?: ""
                        val expected = expectedChar.toString().trim().uppercase()
                        if (inputChar != expected) {
                            fieldErrors[pos] = true
                            anyWrong = true
                        } else {
                            fieldErrors[pos] = false
                        }
                    }
                    if (!anyWrong) {
                        onConfirmed()
                    }
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("recovery_continue_button")
            ) {
                Text(stringResource(id = R.string.continue_button))
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // PDF Confirmation Warning Dialog
    if (showPdfConfirmDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.pdf_warning_title),
            message = stringResource(id = R.string.pdf_warning_message),
            confirmText = stringResource(id = R.string.pdf_warning_confirm),
            dismissText = stringResource(id = R.string.cancel),
            onConfirm = {
                showPdfConfirmDialog = false
                scope.launch {
                    val result = RecoveryKeyExporter.savePdfToDownloads(context, formattedKey)
                    result.onSuccess { fileName ->
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.pdf_saved_success, fileName)
                        )
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.pdf_save_error, err.message ?: "")
                        )
                    }
                }
            },
            onDismiss = { showPdfConfirmDialog = false }
        )
    }
}

/**
 * Helper to unwrap Activity from Compose LocalContext.
 */
private fun Context.findActivity(): Activity? {
    var cur = this
    while (cur is ContextWrapper) {
        if (cur is Activity) return cur
        cur = cur.baseContext
    }
    return null
}
