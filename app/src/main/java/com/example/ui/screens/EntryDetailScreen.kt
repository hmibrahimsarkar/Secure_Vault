package com.example.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PasswordEntry
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.PasswordStrengthMeter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entryId: String,
    entries: List<PasswordEntry>,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onDuplicate: (PasswordEntry) -> Unit,
    onDelete: (String) -> Unit
) {
    val entry = entries.find { it.id == entryId }
    var passwordVisible by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val copyToClipboard = { label: String, text: String, isSensitive: Boolean ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        if (isSensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = android.os.PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)
        scope.launch {
            val msg = context.getString(R.string.clipboard_copied)
            val job = launch { snackbarHostState.showSnackbar(msg) }
            delay(30000)
            job.cancel()
            val currentClip = clipboard.primaryClip
            if (currentClip != null && currentClip.itemCount > 0 && currentClip.getItemAt(0).text?.toString() == text) {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                snackbarHostState.showSnackbar(context.getString(R.string.clipboard_cleared))
            }
        }
    }

    if (entry == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Entry not found")
        }
        return
    }

    Scaffold(
        modifier = Modifier.testTag("entry_detail_screen"),
        topBar = {
            TopAppBar(
                title = { Text(text = entry.title) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("back_button")) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { onEdit(entry.id) }, modifier = Modifier.testTag("edit_button")) {
                        Icon(Icons.Default.Edit, contentDescription = stringResource(id = R.string.edit))
                    }
                    IconButton(onClick = { onDuplicate(entry); onBack() }, modifier = Modifier.testTag("duplicate_button")) {
                        Icon(Icons.Default.ContentCopy, contentDescription = stringResource(id = R.string.duplicate))
                    }
                    IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.testTag("delete_button")) {
                        Icon(Icons.Default.Delete, contentDescription = stringResource(id = R.string.delete))
                    }
                }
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
            // Username card / field
            if (entry.username.isNotEmpty()) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = stringResource(id = R.string.username), style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = entry.username, style = MaterialTheme.typography.bodyLarge)
                        }
                        IconButton(
                            onClick = { copyToClipboard("Username", entry.username, false) },
                            modifier = Modifier.testTag("copy_username_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(id = R.string.copy_username))
                        }
                    }
                }
            }

            // Password card
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = stringResource(id = R.string.password), style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (passwordVisible) entry.password else "••••••••••••",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("toggle_password_visibility")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = null
                            )
                        }
                        IconButton(
                            onClick = { copyToClipboard("Password", entry.password, true) },
                            modifier = Modifier.testTag("copy_password_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(id = R.string.copy_password))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    PasswordStrengthMeter(password = entry.password, title = entry.title, username = entry.username)
                }
            }

            // URL
            if (entry.url.isNotEmpty()) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = stringResource(id = R.string.url), style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = entry.url, style = MaterialTheme.typography.bodyLarge)
                        }
                        IconButton(
                            onClick = {
                                var targetUrl = entry.url
                                if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
                                    targetUrl = "https://$targetUrl"
                                }
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.testTag("open_url_button")
                        ) {
                            Icon(Icons.Default.OpenInBrowser, contentDescription = stringResource(id = R.string.copy_url))
                        }
                    }
                }
            }

            // Category & Notes & Tags
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "${stringResource(id = R.string.category)}: ${entry.category}", style = MaterialTheme.typography.bodyMedium)
                    if (entry.notes.isNotEmpty()) {
                        Text(text = "${stringResource(id = R.string.notes)}:\n${entry.notes}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (entry.tags.isNotEmpty()) {
                        Text(text = "${stringResource(id = R.string.tags)}: ${entry.tags.joinToString(", ")}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Divider()
                    Text(text = "${stringResource(id = R.string.password_updated_at)}: ${entry.passwordUpdatedAt}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }

    if (showDeleteDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.delete),
            message = stringResource(id = R.string.confirm_delete),
            confirmText = stringResource(id = R.string.delete),
            onConfirm = {
                showDeleteDialog = false
                onDelete(entry.id)
                onBack()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }
}
