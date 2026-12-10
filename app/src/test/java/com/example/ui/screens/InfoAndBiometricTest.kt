package com.example.ui.screens

import android.view.ContextThemeWrapper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.fragment.app.FragmentActivity
import com.example.security.findFragmentActivity
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InfoAndBiometricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun aboutAppScreen_displaysExactDeveloperName_andIconOnlyContacts() {
        composeTestRule.setContent {
            AboutAppScreen(onBack = {})
        }

        composeTestRule.onNodeWithTag("developer_name_text")
            .assertExists()
            .assertTextEquals("H.M. Ibrahim Toha Sarkar")

        composeTestRule.onNodeWithTag("contact_email_icon_button").assertExists()
        composeTestRule.onNodeWithTag("contact_github_icon_button").assertExists()

        // Ensure usernames/emails are NOT shown as visible text
        assertTrue(
            composeTestRule.onAllNodesWithText("hmibrahimtoha", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            composeTestRule.onAllNodesWithText("hmibrahimsarkar", substring = true, ignoreCase = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun termsOfServiceScreen_displaysScreenAndBackButton() {
        composeTestRule.setContent {
            TermsOfServiceScreen(onBack = {})
        }

        composeTestRule.onNodeWithTag("terms_of_service_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("terms_back_button").assertIsDisplayed()
    }

    @Test
    fun findFragmentActivity_unwrapsContextThemeWrapper() {
        val activity = Robolectric.buildActivity(FragmentActivity::class.java).setup().get()
        val wrapped = ContextThemeWrapper(activity, android.R.style.Theme_Material_Light)

        val resolved = wrapped.findFragmentActivity()
        assertSame(activity, resolved)
    }
}
