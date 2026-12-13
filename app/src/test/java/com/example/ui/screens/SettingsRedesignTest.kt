package com.example.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.cloud.SyncStatus
import com.example.ui.components.settings.AutoLockBottomSheet
import com.example.ui.components.settings.SegmentedOptionRow
import com.example.ui.components.settings.SyncStatusChip
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsRedesignTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun segmentedOptionRow_hasExactlyOneSelectedItem_andSelectingChangesValue() {
        var selectedValue = "system"

        composeTestRule.setContent {
            val (current, setCurrent) = remember { mutableStateOf(selectedValue) }
            SegmentedOptionRow(
                options = listOf(
                    "System" to "system",
                    "Light" to "light",
                    "Dark" to "dark"
                ),
                selected = current,
                onSelect = {
                    setCurrent(it)
                    selectedValue = it
                }
            )
        }

        // Verify "System" is selected initially
        composeTestRule.onNodeWithText("System").assertIsSelected()
        composeTestRule.onNodeWithText("Light").assertIsNotSelected()
        composeTestRule.onNodeWithText("Dark").assertIsNotSelected()

        // Tap "Dark"
        composeTestRule.onNodeWithText("Dark").performClick()

        // Verify "Dark" is now selected and "System" is not
        composeTestRule.onNodeWithText("Dark").assertIsSelected()
        composeTestRule.onNodeWithText("System").assertIsNotSelected()
        composeTestRule.onNodeWithText("Light").assertIsNotSelected()
        assertEquals("dark", selectedValue)
    }

    @Test
    fun autoLockBottomSheet_selectingNever_savesZeroAndClosesSheet() {
        var savedSeconds = 300
        var isSheetOpen = true

        composeTestRule.setContent {
            val (currentSecs, setCurrentSecs) = remember { mutableIntStateOf(savedSeconds) }
            val (isOpen, setIsOpen) = remember { mutableStateOf(isSheetOpen) }

            if (isOpen) {
                AutoLockBottomSheet(
                    selectedSeconds = currentSecs,
                    onSelect = { secs ->
                        setCurrentSecs(secs)
                        savedSeconds = secs
                        setIsOpen(false)
                        isSheetOpen = false
                    },
                    onDismiss = {
                        setIsOpen(false)
                        isSheetOpen = false
                    }
                )
            }
        }

        // Verify sheet is open
        composeTestRule.onNodeWithTag("autolock_bottom_sheet").assertExists()
        // Scroll to and click option "Never" (secs = 0)
        composeTestRule.onNodeWithTag("autolock_option_0")
            .assertExists()
            .performScrollTo()
            .performClick()

        // Verify value changed to 0 and sheet is closed
        assertEquals(0, savedSeconds)
        composeTestRule.onNodeWithTag("autolock_bottom_sheet").assertDoesNotExist()
    }

    @Test
    fun syncStatusChip_displaysProperState() {
        composeTestRule.setContent {
            SyncStatusChip(syncStatus = SyncStatus.Idle)
        }

        composeTestRule.onNodeWithTag("sync_status_chip").assertIsDisplayed()
    }
}
