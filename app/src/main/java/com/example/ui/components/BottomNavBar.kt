package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.example.R

sealed class Screen(val route: String, val titleRes: Int, val icon: androidx.compose.ui.graphics.vector.ImageVector) {
    data object Vault : Screen("vault", R.string.nav_vault, Icons.Default.Lock)
    data object Generator : Screen("generator", R.string.nav_generator, Icons.Default.VpnKey)
    data object Health : Screen("health", R.string.nav_health, Icons.Default.Security)
    data object Backup : Screen("backup", R.string.nav_backup, Icons.Default.Backup)
    data object Settings : Screen("settings", R.string.nav_settings, Icons.Default.Settings)
}

@Composable
fun BottomNavBar(currentRoute: String, onNavigate: (String) -> Unit) {
    val items = listOf(
        Screen.Vault,
        Screen.Generator,
        Screen.Health,
        Screen.Backup,
        Screen.Settings
    )

    NavigationBar {
        items.forEach { screen ->
            val label = stringResource(id = screen.titleRes)
            NavigationBarItem(
                icon = { Icon(screen.icon, contentDescription = label) },
                label = { Text(label) },
                selected = currentRoute == screen.route,
                onClick = {
                    if (currentRoute != screen.route) {
                        onNavigate(screen.route)
                    }
                }
            )
        }
    }
}
