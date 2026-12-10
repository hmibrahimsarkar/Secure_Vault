package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.HealthReport
import com.example.data.IssueType
import com.example.data.PasswordEntry
import com.example.data.SecurityIssue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthScreen(
    entries: List<PasswordEntry>,
    onEntryClick: (String) -> Unit
) {
    val issues = remember(entries) {
        HealthReport.analyze(entries)
    }

    Scaffold(
        modifier = Modifier.testTag("health_screen"),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(id = R.string.health_title)) }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = stringResource(id = R.string.health_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (issues.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("health_no_issues"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(id = R.string.health_no_issues),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("health_issues_list"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(issues, key = { "${it.entryId}_${it.issueType}" }) { issue ->
                        SecurityIssueCard(issue = issue) {
                            onEntryClick(issue.entryId)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SecurityIssueCard(issue: SecurityIssue, onClick: () -> Unit) {
    val issueDescription = when (issue.issueType) {
        IssueType.WEAK -> stringResource(id = R.string.issue_weak)
        IssueType.REUSED -> stringResource(id = R.string.issue_reused)
        IssueType.OLD -> stringResource(id = R.string.issue_old)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("issue_card_${issue.entryId}")
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = issue.entryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = issueDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f)
                )
            }
        }
    }
}
