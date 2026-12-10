package com.example

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.example.ui.components.BottomNavBar
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme
import com.example.viewmodel.SettingsViewModel
import com.example.viewmodel.VaultState
import com.example.viewmodel.VaultViewModel

class MainActivity : AppCompatActivity() {
    private var backgroundTimestamp: Long = 0
    private var vaultViewModel: VaultViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // In release builds, apply FLAG_SECURE to prevent screenshots/screen recordings.
        // In debug builds, omit FLAG_SECURE to allow local preview rendering.
        if (!BuildConfig.DEBUG) {
            window.setFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE, android.view.WindowManager.LayoutParams.FLAG_SECURE)
        }
        enableEdgeToEdge()

        setContent {
            val vModel: VaultViewModel = viewModel()
            val sModel: SettingsViewModel = viewModel()
            vaultViewModel = vModel

            val theme by sModel.theme.collectAsState()

            val isDark = when (theme) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }

            MyApplicationTheme(darkTheme = isDark) {
                VaultApp(vaultViewModel = vModel, settingsViewModel = sModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        backgroundTimestamp = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        vaultViewModel?.checkAutoLockOnResume()
        backgroundTimestamp = 0
    }
}

@Composable
fun VaultApp(vaultViewModel: VaultViewModel, settingsViewModel: SettingsViewModel) {
    val navController = rememberNavController()
    val vaultState by vaultViewModel.vaultState.collectAsState()
    var showForgotPassword by remember { mutableStateOf(false) }
    var newlyGeneratedRecoveryKey by remember { mutableStateOf<ByteArray?>(null) }
    var hasOfferedPinSetup by remember { mutableStateOf(false) }

    val context = androidx.compose.ui.platform.LocalContext.current
    val updateManager = remember { com.example.update.AppUpdateManager.getInstance(context) }
    val isUpdateAvailable by updateManager.isUpdateAvailable.collectAsState()
    val latestVersionName by updateManager.latestVersionName.collectAsState()
    val releaseNotes by updateManager.releaseNotes.collectAsState()
    val isMandatory by updateManager.isMandatory.collectAsState()
    val isDownloading by updateManager.isDownloading.collectAsState()
    val isDownloaded by updateManager.isDownloaded.collectAsState()
    val downloadProgress by updateManager.downloadProgress.collectAsState()

    LaunchedEffect(Unit) {
        updateManager.checkForUpdates()
    }

    if (isUpdateAvailable) {
        com.example.ui.components.ForcedUpdateDialog(
            latestVersionName = latestVersionName,
            currentVersionName = updateManager.currentVersionName,
            isDownloading = isDownloading,
            downloadProgress = downloadProgress,
            isMandatory = isMandatory,
            isDownloaded = isDownloaded,
            releaseNotes = releaseNotes,
            onUpdateClick = {
                updateManager.startUpdateDownload(context)
            },
            onInstallOrContinue = {
                updateManager.completeUpdateAndDismiss()
            },
            onDismissRequest = {
                updateManager.dismissOptionalUpdate()
            }
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: "vault"

    val showBottomBar = vaultState is VaultState.Unlocked && !showForgotPassword &&
            (currentRoute == "vault" || currentRoute == "generator" || currentRoute == "health" || currentRoute == "backup" || currentRoute == "settings")

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            if (showBottomBar) {
                BottomNavBar(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                            vaultViewModel.recordInteraction()
                        }
                    }
                },
            color = MaterialTheme.colorScheme.background
        ) {
            when {
                newlyGeneratedRecoveryKey != null -> {
                    RecoveryKeyScreen(
                        recoveryKeyBytes = newlyGeneratedRecoveryKey!!,
                        onConfirmed = {
                            newlyGeneratedRecoveryKey = null
                            showForgotPassword = false
                            vaultViewModel.finishSetupAfterRecoveryConfirmation()
                        }
                    )
                }
                showForgotPassword -> {
                    ForgotPasswordScreen(
                        viewModel = vaultViewModel,
                        onSuccess = { newRecoveryBytes ->
                            newlyGeneratedRecoveryKey = newRecoveryBytes
                        },
                        onBack = { showForgotPassword = false }
                    )
                }
                else -> {
                    when (val state = vaultState) {
                        is VaultState.Loading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        is VaultState.SetupRequired -> {
                            SetupScreen(viewModel = vaultViewModel)
                        }
                        is VaultState.ShowRecoveryKey -> {
                            RecoveryKeyScreen(
                                recoveryKeyBytes = state.recoveryKeyBytes,
                                onConfirmed = {
                                    vaultViewModel.finishSetupAfterRecoveryConfirmation()
                                }
                            )
                        }
                        is VaultState.Locked -> {
                            UnlockScreen(
                                viewModel = vaultViewModel,
                                onUnlocked = {},
                                onForgot = { showForgotPassword = true }
                            )
                        }
                        is VaultState.Unlocked -> {
                            if (!vaultViewModel.isPinConfigured() && !hasOfferedPinSetup) {
                                PinSetupScreen(
                                    canSkip = true,
                                    onPinConfirmed = { pin ->
                                        vaultViewModel.enablePinWithUnlockedVk(pin)
                                        hasOfferedPinSetup = true
                                    },
                                    onCancelOrSkip = {
                                        hasOfferedPinSetup = true
                                    }
                                )
                            } else {
                                NavHost(navController = navController, startDestination = "vault") {
                                    composable("vault") {
                                        val syncStatus by vaultViewModel.syncStatus.collectAsState()
                                        DashboardScreen(
                                            entries = state.entries,
                                            syncStatus = syncStatus,
                                            onEntryClick = { entryId ->
                                                navController.navigate("detail/$entryId")
                                            },
                                            onAddClick = {
                                                navController.navigate("form")
                                            }
                                        )
                                    }
                                    composable("generator") {
                                        GeneratorScreen()
                                    }
                                    composable("health") {
                                        HealthScreen(
                                            entries = state.entries,
                                            onEntryClick = { entryId ->
                                                navController.navigate("detail/$entryId")
                                            }
                                        )
                                    }
                                    composable("backup") {
                                        BackupScreen(viewModel = vaultViewModel)
                                    }
                                    composable("settings") {
                                        SettingsScreen(
                                            vaultSettings = state.settings,
                                            vaultViewModel = vaultViewModel,
                                            settingsViewModel = settingsViewModel,
                                            onNavigateToPinSetup = {
                                                navController.navigate("pin_setup?canSkip=false")
                                            },
                                            onNavigateToAbout = {
                                                navController.navigate("about")
                                            },
                                            onNavigateToPrivacy = {
                                                navController.navigate("privacy")
                                            },
                                            onNavigateToTerms = {
                                                navController.navigate("terms")
                                            },
                                            onNavigateToFaq = {
                                                navController.navigate("faq")
                                            }
                                        )
                                    }
                                    composable("about") {
                                        AboutAppScreen(onBack = { navController.popBackStack() })
                                    }
                                    composable("privacy") {
                                        PrivacyPolicyScreen(onBack = { navController.popBackStack() })
                                    }
                                    composable("terms") {
                                        TermsOfServiceScreen(onBack = { navController.popBackStack() })
                                    }
                                    composable("faq") {
                                        FaqScreen(onBack = { navController.popBackStack() })
                                    }
                                    composable(
                                        route = "pin_setup?canSkip={canSkip}",
                                        arguments = listOf(navArgument("canSkip") {
                                            type = NavType.BoolType
                                            defaultValue = false
                                        })
                                    ) { backStackEntry ->
                                        val canSkip = backStackEntry.arguments?.getBoolean("canSkip") ?: false
                                        PinSetupScreen(
                                            canSkip = canSkip,
                                            onPinConfirmed = { pin ->
                                                vaultViewModel.enablePinWithUnlockedVk(pin)
                                                navController.popBackStack()
                                            },
                                            onCancelOrSkip = {
                                                navController.popBackStack()
                                            }
                                        )
                                    }
                                composable(
                                    route = "detail/{entryId}",
                                    arguments = listOf(navArgument("entryId") { type = NavType.StringType })
                                ) { backStackEntry ->
                                    val entryId = backStackEntry.arguments?.getString("entryId") ?: ""
                                    EntryDetailScreen(
                                        entryId = entryId,
                                        entries = state.entries,
                                        onBack = { navController.popBackStack() },
                                        onEdit = { id -> navController.navigate("form?entryId=$id") },
                                        onDuplicate = { entry -> vaultViewModel.duplicateEntry(entry) },
                                        onDelete = { id ->
                                            vaultViewModel.deleteEntry(id)
                                            navController.popBackStack()
                                        }
                                    )
                                }
                                composable(
                                    route = "form?entryId={entryId}",
                                    arguments = listOf(navArgument("entryId") {
                                        type = NavType.StringType
                                        nullable = true
                                        defaultValue = null
                                    })
                                ) { backStackEntry ->
                                    val entryId = backStackEntry.arguments?.getString("entryId")
                                    EntryFormScreen(
                                        entryId = entryId,
                                        entries = state.entries,
                                        onSave = { title, username, password, url, category, notes, tags ->
                                            if (entryId == null) {
                                                vaultViewModel.addEntry(title, username, password, url, category, notes, tags)
                                            } else {
                                                vaultViewModel.updateEntry(entryId, title, username, password, url, category, notes, tags)
                                            }
                                        },
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
}
