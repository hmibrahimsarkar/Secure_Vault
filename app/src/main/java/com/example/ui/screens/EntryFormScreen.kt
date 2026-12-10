package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PasswordEntry
import com.example.ui.components.ConfirmDialog
import com.example.ui.components.PasswordStrengthMeter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryFormScreen(
    entryId: String? = null,
    entries: List<PasswordEntry>,
    onSave: (String, String, String, String, String, String, List<String>) -> Unit,
    onBack: () -> Unit
) {
    val isEdit = entryId != null
    val existingEntry = entries.find { it.id == entryId }

    var title by remember { mutableStateOf(existingEntry?.title ?: "") }
    var username by remember { mutableStateOf(existingEntry?.username ?: "") }
    var password by remember { mutableStateOf(existingEntry?.password ?: "") }
    var url by remember { mutableStateOf(existingEntry?.url ?: "") }
    var category by remember { mutableStateOf(existingEntry?.category ?: "other") }
    var notes by remember { mutableStateOf(existingEntry?.notes ?: "") }
    var tagsInput by remember { mutableStateOf(existingEntry?.tags?.joinToString(", ") ?: "") }

    var titleError by remember { mutableStateOf(false) }
    var passwordError by remember { mutableStateOf(false) }
    var showGeneratorSheet by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var categoryExpanded by remember { mutableStateOf(false) }

    val categories = listOf("bank", "email", "social", "work", "shopping", "other")

    val hasChanges = remember(title, username, password, url, category, notes, tagsInput) {
        if (existingEntry == null) {
            title.isNotEmpty() || password.isNotEmpty()
        } else {
            title != existingEntry.title ||
                    username != existingEntry.username ||
                    password != existingEntry.password ||
                    url != existingEntry.url ||
                    category != existingEntry.category ||
                    notes != existingEntry.notes ||
                    tagsInput != existingEntry.tags.joinToString(", ")
        }
    }

    BackHandler {
        if (hasChanges) {
            showUnsavedDialog = true
        } else {
            onBack()
        }
    }

    Scaffold(
        modifier = Modifier.testTag("entry_form_screen"),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = if (isEdit) R.string.edit_entry_title else R.string.add_entry_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (hasChanges) showUnsavedDialog = true else onBack()
                        },
                        modifier = Modifier.testTag("form_back_button")
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            titleError = title.isBlank()
                            passwordError = password.isBlank()
                            if (!titleError && !passwordError) {
                                val tags = tagsInput.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                                onSave(title, username, password, url, category, notes, tags)
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("save_entry_button")
                    ) {
                        Text(text = stringResource(id = R.string.save))
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it; titleError = false },
                label = { Text(stringResource(id = R.string.add_entry_title) + " *") },
                isError = titleError,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_title_input")
            )
            if (titleError) {
                Text(text = stringResource(id = R.string.title_required), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text(stringResource(id = R.string.username)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_username_input")
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it; passwordError = false },
                label = { Text(stringResource(id = R.string.password) + " *") },
                isError = passwordError,
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { showGeneratorSheet = true }, modifier = Modifier.testTag("open_generator_button")) {
                        Icon(Icons.Default.VpnKey, contentDescription = stringResource(id = R.string.generator_title))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_password_input")
            )
            if (passwordError) {
                Text(text = stringResource(id = R.string.password_required), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            PasswordStrengthMeter(password = password, title = title, username = username)

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text(stringResource(id = R.string.url)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_url_input")
            )

            // Category dropdown
            ExposedDropdownMenuBox(
                expanded = categoryExpanded,
                onExpandedChange = { categoryExpanded = !categoryExpanded }
            ) {
                OutlinedTextField(
                    value = category,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(id = R.string.category)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                        .testTag("form_category_dropdown")
                )
                ExposedDropdownMenu(
                    expanded = categoryExpanded,
                    onDismissRequest = { categoryExpanded = false }
                ) {
                    categories.forEach { cat ->
                        DropdownMenuItem(
                            text = { Text(cat) },
                            onClick = {
                                category = cat
                                categoryExpanded = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(id = R.string.notes)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .testTag("form_notes_input")
            )

            OutlinedTextField(
                value = tagsInput,
                onValueChange = { tagsInput = it },
                label = { Text(stringResource(id = R.string.tags)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_tags_input")
            )
        }
    }

    if (showGeneratorSheet) {
        ModalBottomSheet(onDismissRequest = { showGeneratorSheet = false }) {
            Box(modifier = Modifier.padding(16.dp)) {
                GeneratorScreen(
                    inSheet = true,
                    onUsePassword = { generated ->
                        password = generated
                        showGeneratorSheet = false
                    }
                )
            }
        }
    }

    if (showUnsavedDialog) {
        ConfirmDialog(
            title = stringResource(id = R.string.unsaved_changes_title),
            message = stringResource(id = R.string.unsaved_changes_message),
            confirmText = stringResource(id = R.string.discard),
            dismissText = stringResource(id = R.string.cancel),
            onConfirm = {
                showUnsavedDialog = false
                onBack()
            },
            onDismiss = { showUnsavedDialog = false }
        )
    }
}
