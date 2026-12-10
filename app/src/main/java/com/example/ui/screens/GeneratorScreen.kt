package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PasswordGenerator
import com.example.ui.components.PasswordStrengthMeter

@Composable
fun GeneratorScreen(
    inSheet: Boolean = false,
    onUsePassword: ((String) -> Unit)? = null
) {
    var length by remember { mutableStateOf(16f) }
    var useUpper by remember { mutableStateOf(true) }
    var useLower by remember { mutableStateOf(true) }
    var useNumbers by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var avoidAmbiguous by remember { mutableStateOf(false) }

    var generatedPassword by remember {
        mutableStateOf(
            PasswordGenerator.generate(
                length = length.toInt(),
                useUpper = useUpper,
                useLower = useLower,
                useNumbers = useNumbers,
                useSymbols = useSymbols,
                avoidAmbiguous = avoidAmbiguous
            )
        )
    }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val regenerate = {
        generatedPassword = PasswordGenerator.generate(
            length = length.toInt(),
            useUpper = useUpper,
            useLower = useLower,
            useNumbers = useNumbers,
            useSymbols = useSymbols,
            avoidAmbiguous = avoidAmbiguous
        )
    }

    val content = @Composable {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (inSheet) 8.dp else 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!inSheet) {
                Text(
                    text = stringResource(id = R.string.generator_title),
                    style = MaterialTheme.typography.headlineMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Password display card
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = generatedPassword,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generated_password_text")
                        )
                        IconButton(onClick = regenerate, modifier = Modifier.testTag("regenerate_button")) {
                            Icon(Icons.Default.Refresh, contentDescription = stringResource(id = R.string.regenerate))
                        }
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Generated Password", generatedPassword))
                            },
                            modifier = Modifier.testTag("copy_generated_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(id = R.string.copy_password))
                        }
                    }
                    PasswordStrengthMeter(password = generatedPassword)
                }
            }

            // Length slider
            Column {
                Text(text = stringResource(id = R.string.length, length.toInt()))
                Slider(
                    value = length,
                    onValueChange = {
                        length = it
                        regenerate()
                    },
                    valueRange = 8f..64f,
                    steps = 56,
                    modifier = Modifier.testTag("length_slider")
                )
            }

            // Switches
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(id = R.string.uppercase))
                    Switch(
                        checked = useUpper,
                        onCheckedChange = {
                            if (useLower || useNumbers || useSymbols || it) {
                                useUpper = it
                                regenerate()
                            }
                        },
                        modifier = Modifier.testTag("switch_uppercase")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(id = R.string.lowercase))
                    Switch(
                        checked = useLower,
                        onCheckedChange = {
                            if (useUpper || useNumbers || useSymbols || it) {
                                useLower = it
                                regenerate()
                            }
                        },
                        modifier = Modifier.testTag("switch_lowercase")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(id = R.string.numbers))
                    Switch(
                        checked = useNumbers,
                        onCheckedChange = {
                            if (useUpper || useLower || useSymbols || it) {
                                useNumbers = it
                                regenerate()
                            }
                        },
                        modifier = Modifier.testTag("switch_numbers")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(id = R.string.symbols))
                    Switch(
                        checked = useSymbols,
                        onCheckedChange = {
                            if (useUpper || useLower || useNumbers || it) {
                                useSymbols = it
                                regenerate()
                            }
                        },
                        modifier = Modifier.testTag("switch_symbols")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = stringResource(id = R.string.avoid_ambiguous))
                    Switch(
                        checked = avoidAmbiguous,
                        onCheckedChange = {
                            avoidAmbiguous = it
                            regenerate()
                        },
                        modifier = Modifier.testTag("switch_ambiguous")
                    )
                }
            }

            if (inSheet && onUsePassword != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { onUsePassword(generatedPassword) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("use_password_button")
                ) {
                    Text(text = stringResource(id = R.string.use_password))
                }
            }
        }
    }

    if (inSheet) {
        content()
    } else {
        Scaffold(
            modifier = Modifier.testTag("generator_screen"),
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { innerPadding ->
            Box(modifier = Modifier.padding(innerPadding)) {
                content()
            }
        }
    }
}
