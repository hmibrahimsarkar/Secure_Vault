package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.PinDotsIndicator
import com.example.ui.components.PinKeypad

private enum class SetupStep {
    ENTER,
    CONFIRM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PinSetupScreen(
    onPinConfirmed: (String) -> Unit,
    onCancelOrSkip: () -> Unit,
    modifier: Modifier = Modifier,
    canSkip: Boolean = false,
    isSubmitting: Boolean = false
) {
    var step by remember { mutableStateOf(SetupStep.ENTER) }
    var enteredPin by remember { mutableStateOf("") }
    var confirmedPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val currentInput = if (step == SetupStep.ENTER) enteredPin else confirmedPin

    val handleDigitClick: (Char) -> Unit = { digit ->
        errorMessage = null
        if (step == SetupStep.ENTER) {
            if (enteredPin.length < 6) {
                val newPin = enteredPin + digit
                enteredPin = newPin
                if (newPin.length == 6) {
                    step = SetupStep.CONFIRM
                }
            }
        } else {
            if (confirmedPin.length < 6) {
                val newConfirm = confirmedPin + digit
                confirmedPin = newConfirm
                if (newConfirm.length == 6) {
                    if (newConfirm == enteredPin) {
                        onPinConfirmed(newConfirm)
                    } else {
                        errorMessage = "error_pins_do_not_match"
                        confirmedPin = ""
                    }
                }
            }
        }
    }

    val handleDeleteClick: () -> Unit = {
        errorMessage = null
        if (step == SetupStep.ENTER) {
            if (enteredPin.isNotEmpty()) {
                enteredPin = enteredPin.dropLast(1)
            }
        } else {
            if (confirmedPin.isNotEmpty()) {
                confirmedPin = confirmedPin.dropLast(1)
            } else {
                // If backspacing on empty confirm step, go back to enter step
                step = SetupStep.ENTER
                enteredPin = enteredPin.dropLast(1)
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("pin_setup_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(id = R.string.pin_setup_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = onCancelOrSkip,
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("pin_setup_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = R.string.cancel)
                        )
                    }
                },
                actions = {
                    if (canSkip) {
                        TextButton(
                            onClick = onCancelOrSkip,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("pin_setup_skip_button")
                        ) {
                            Text(stringResource(id = R.string.pin_setup_skip))
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth()
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = if (step == SetupStep.ENTER) {
                        stringResource(id = R.string.pin_setup_enter_pin)
                    } else {
                        stringResource(id = R.string.pin_setup_confirm_pin)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("pin_setup_step_text")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(id = R.string.pin_setup_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(32.dp))

                PinDotsIndicator(
                    length = currentInput.length,
                    maxDigits = 6
                )

                Spacer(modifier = Modifier.height(20.dp))

                if (errorMessage != null) {
                    Text(
                        text = stringResource(id = R.string.error_pins_do_not_match),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("pin_setup_error_text")
                    )
                } else if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("pin_setup_progress")
                    )
                } else {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            PinKeypad(
                onDigitClick = handleDigitClick,
                onDeleteClick = handleDeleteClick,
                enabled = !isSubmitting,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}
