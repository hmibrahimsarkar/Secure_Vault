package com.example.ui.components.settings

import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.cloud.SyncStatus

@Composable
fun SyncStatusChip(
    syncStatus: SyncStatus,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val (labelRes, icon, iconColor, containerColor) = when (syncStatus) {
        is SyncStatus.Syncing -> Quad(
            R.string.sync_status_syncing,
            Icons.Default.Sync,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
        )
        is SyncStatus.Synced -> Quad(
            R.string.sync_status_synced,
            Icons.Default.CloudDone,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.surfaceContainerHigh
        )
        is SyncStatus.Error -> Quad(
            R.string.sync_status_error,
            Icons.Default.CloudOff,
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        )
        is SyncStatus.Idle -> Quad(
            R.string.sync_status_idle,
            Icons.Default.CloudQueue,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .testTag("sync_status_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (syncStatus is SyncStatus.Syncing) {
                val infiniteTransition = rememberInfiniteTransition(label = "sync_spin")
                val angle by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(1000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "spin_angle"
                )
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(id = labelRes),
                    tint = iconColor,
                    modifier = Modifier
                        .size(16.dp)
                        .rotate(angle)
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(id = labelRes),
                    tint = iconColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = stringResource(id = labelRes),
                style = MaterialTheme.typography.labelSmall,
                color = iconColor,
                maxLines = 1
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
