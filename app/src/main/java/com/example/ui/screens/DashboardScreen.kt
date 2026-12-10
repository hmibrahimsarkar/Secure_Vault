package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PasswordEntry
import com.example.ui.components.EntryCard
import java.time.Instant
import java.util.Locale

import com.example.cloud.SyncStatus
import com.example.ui.components.SyncStatusBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    entries: List<PasswordEntry>,
    syncStatus: SyncStatus? = null,
    onEntryClick: (String) -> Unit,
    onAddClick: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("all") }
    var sortOption by remember { mutableStateOf("updated") } // title_az, title_za, updated, created
    var showSortMenu by remember { mutableStateOf(false) }

    val categories = listOf("all", "bank", "email", "social", "work", "shopping", "other")

    val filteredEntries = remember(entries, searchQuery, selectedCategory, sortOption) {
        entries.filter { entry ->
            val matchCategory = selectedCategory == "all" || entry.category.lowercase(Locale.ROOT) == selectedCategory
            val query = searchQuery.lowercase(Locale.ROOT)
            val matchQuery = query.isEmpty() ||
                    entry.title.lowercase(Locale.ROOT).contains(query) ||
                    entry.username.lowercase(Locale.ROOT).contains(query) ||
                    entry.url.lowercase(Locale.ROOT).contains(query) ||
                    entry.notes.lowercase(Locale.ROOT).contains(query) ||
                    entry.tags.any { it.lowercase(Locale.ROOT).contains(query) }

            matchCategory && matchQuery
        }.sortedWith { a, b ->
            when (sortOption) {
                "title_az" -> a.title.compareTo(b.title, ignoreCase = true)
                "title_za" -> b.title.compareTo(a.title, ignoreCase = true)
                "created" -> try {
                    Instant.parse(b.createdAt).compareTo(Instant.parse(a.createdAt))
                } catch (e: Exception) { 0 }
                else -> try { // updated
                    Instant.parse(b.updatedAt).compareTo(Instant.parse(a.updatedAt))
                } catch (e: Exception) { 0 }
            }
        }
    }

    Scaffold(
        modifier = Modifier.testTag("dashboard_screen"),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.dashboard_title)) },
                actions = {
                    if (syncStatus != null) {
                        SyncStatusBadge(syncStatus = syncStatus)
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }, modifier = Modifier.testTag("sort_menu_button")) {
                            Icon(Icons.Default.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(id = R.string.sort_updated)) },
                                onClick = { sortOption = "updated"; showSortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(id = R.string.sort_created)) },
                                onClick = { sortOption = "created"; showSortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(id = R.string.sort_title_az)) },
                                onClick = { sortOption = "title_az"; showSortMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(id = R.string.sort_title_za)) },
                                onClick = { sortOption = "title_za"; showSortMenu = false }
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddClick,
                modifier = Modifier.testTag("add_entry_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(id = R.string.add_entry))
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(id = R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_input")
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Category filter chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(categories) { cat ->
                    val labelRes = when (cat) {
                        "bank" -> R.string.category_bank
                        "email" -> R.string.category_email
                        "social" -> R.string.category_social
                        "work" -> R.string.category_work
                        "shopping" -> R.string.category_shopping
                        "other" -> R.string.category_other
                        else -> R.string.category_all
                    }
                    val count = if (cat == "all") entries.size else entries.count { it.category.lowercase(Locale.ROOT) == cat }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text("${stringResource(id = labelRes)} ($count)") },
                        modifier = Modifier.testTag("filter_chip_$cat")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("empty_state"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(id = R.string.empty_vault),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onAddClick,
                            modifier = Modifier.testTag("empty_add_button")
                        ) {
                            Text(text = stringResource(id = R.string.add_entry))
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("entry_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 80.dp)
                ) {
                    items(filteredEntries, key = { it.id }) { entry ->
                        EntryCard(entry = entry) {
                            onEntryClick(entry.id)
                        }
                    }
                }
            }
        }
    }
}
