package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ConfirmDialog
import com.example.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(viewModel: VaultViewModel) {
    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf("") }
    var exportConfirmPass by remember { mutableStateOf("") }
    var importPass by remember { mutableStateOf("") }
    var selectedImportUri by remember { mutableStateOf<Uri?>(null) }
    var showConflictDialog by remember { mutableStateOf(false) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Export launcher
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            try {
                val jsonContainer = viewModel.exportVaultBackup(exportPass.toCharArray())
                if (jsonContainer != null) {
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(jsonContainer.toByteArray(Charsets.UTF_8))
                    }
                    scope.launch { snackbarHostState.showSnackbar("Backup exported successfully.") }
                }
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Export failed: ${e.localizedMessage}") }
            }
        }
    }

    // Import launcher
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bytes = inputStream?.readBytes() ?: byteArrayOf()
                if (bytes.size > 5 * 1024 * 1024) {
                    scope.launch { snackbarHostState.showSnackbar("File size exceeds 5 MB limit.") }
                    return@rememberLauncherForActivityResult
                }
                pendingImportJson = String(bytes, Charsets.UTF_8)
                showImportDialog = true
            } catch (e: Exception) {
                scope.launch { snackbarHostState.showSnackbar("Failed to read file.") }
            }
        }
    }

    Scaffold(
        modifier = Modifier.testTag("backup_screen"),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.backup_title)) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = { showExportDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_button")
            ) {
                Text(text = stringResource(id = R.string.export_backup))
            }

            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json")) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("import_button")
            ) {
                Text(text = stringResource(id = R.string.import_backup))
            }
        }
    }

    // Export Password Dialog
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text(stringResource(id = R.string.export_backup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = exportPass,
                        onValueChange = { exportPass = it; errorMessage = null },
                        label = { Text(stringResource(id = R.string.backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.testTag("export_password_input")
                    )
                    OutlinedTextField(
                        value = exportConfirmPass,
                        onValueChange = { exportConfirmPass = it; errorMessage = null },
                        label = { Text(stringResource(id = R.string.confirm_backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.testTag("export_confirm_input")
                    )
                    if (errorMessage != null) {
                        Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (exportPass.length < 10) {
                            errorMessage = "Password must be at least 10 characters."
                        } else if (exportPass != exportConfirmPass) {
                            errorMessage = "Passwords do not match."
                        } else {
                            showExportDialog = false
                            exportLauncher.launch("vault_backup.json")
                        }
                    },
                    modifier = Modifier.testTag("confirm_export_button")
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    // Import Password & Conflict Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(id = R.string.import_backup)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importPass,
                        onValueChange = { importPass = it; errorMessage = null },
                        label = { Text(stringResource(id = R.string.backup_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.testTag("import_password_input")
                    )
                    if (errorMessage != null) {
                        Text(text = errorMessage!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showImportDialog = false
                        showConflictDialog = true
                    },
                    modifier = Modifier.testTag("confirm_import_password")
                ) {
                    Text(stringResource(id = R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(id = R.string.cancel))
                }
            }
        )
    }

    if (showConflictDialog && pendingImportJson != null) {
        AlertDialog(
            onDismissRequest = { showConflictDialog = false },
            title = { Text(stringResource(id = R.string.import_mode_title)) },
            text = { Text(stringResource(id = R.string.import_mode_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConflictDialog = false
                        viewModel.importVaultBackup(pendingImportJson!!, importPass.toCharArray(), replace = false) { success, _ ->
                            scope.launch {
                                snackbarHostState.showSnackbar(if (success) "Backup merged successfully." else "Import failed.")
                            }
                        }
                    },
                    modifier = Modifier.testTag("merge_import_button")
                ) {
                    Text(stringResource(id = R.string.merge))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showConflictDialog = false
                        viewModel.importVaultBackup(pendingImportJson!!, importPass.toCharArray(), replace = true) { success, _ ->
                            scope.launch {
                                snackbarHostState.showSnackbar(if (success) "Vault replaced successfully." else "Import failed.")
                            }
                        }
                    },
                    modifier = Modifier.testTag("replace_import_button")
                ) {
                    Text(stringResource(id = R.string.replace))
                }
            }
        )
    }
}
