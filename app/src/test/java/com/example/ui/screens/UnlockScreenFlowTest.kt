package com.example.ui.screens

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.viewmodel.UnlockMode
import com.example.viewmodel.UnlockViewModel
import com.example.viewmodel.VaultViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UnlockScreenFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testUnlockScreen_coldStart_showsMasterPasswordField() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val unlockViewModel = UnlockViewModel(app)
        val vaultViewModel = VaultViewModel(app)

        composeTestRule.setContent {
            UnlockScreen(
                viewModel = vaultViewModel,
                onUnlocked = {},
                onForgot = {},
                unlockViewModel = unlockViewModel,
                initialMode = UnlockMode.MASTER_ONLY
            )
        }

        // On cold start / MASTER_ONLY mode, master password input must be displayed
        composeTestRule.onNodeWithTag("unlock_password_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unlock_button").assertIsDisplayed()
    }

    @Test
    fun testUnlockScreen_pinEnabledAndNotColdStart_showsPinKeypad() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val unlockViewModel = UnlockViewModel(app)
        val vaultViewModel = VaultViewModel(app)

        composeTestRule.setContent {
            UnlockScreen(
                viewModel = vaultViewModel,
                onUnlocked = {},
                onForgot = {},
                unlockViewModel = unlockViewModel,
                initialMode = UnlockMode.PIN
            )
        }

        // With PIN enabled and warm start, PIN keypad and dots indicator must be displayed
        composeTestRule.onNodeWithTag("pin_dots_indicator").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pin_keypad").assertIsDisplayed()
        composeTestRule.onNodeWithTag("use_master_password_button").assertExists()
    }
}
