package com.example.update

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateManagerTest {

    @Test
    fun testUpdateManagerSingleton() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val instance1 = AppUpdateManager.getInstance(app)
        val instance2 = AppUpdateManager.getInstance(app)
        assertSame(instance1, instance2)
    }

    @Test
    fun testCheckForUpdates_triggersUpdateAvailable() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = AppUpdateManager.getInstance(app)

        var resultCalled = false
        manager.checkForUpdates { available, version ->
            resultCalled = true
            assertTrue(available)
            assertEquals("1.2.0", version)
        }

        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertTrue(resultCalled)
        assertTrue(manager.isUpdateAvailable.value)
        assertTrue(manager.isMandatory.value)
        assertEquals("1.2.0", manager.latestVersionName.value)
    }

    @Test
    fun testDismissOptionalUpdate_doesNotDismissIfMandatory() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = AppUpdateManager.getInstance(app)

        manager.checkForUpdates()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue(manager.isMandatory.value)

        manager.dismissOptionalUpdate()
        // If mandatory, update cannot be dismissed until updated
        assertTrue(manager.isUpdateAvailable.value)
    }

    @Test
    fun testCompleteUpdateAndDismiss() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = AppUpdateManager.getInstance(app)

        manager.checkForUpdates()
        org.robolectric.shadows.ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        assertTrue(manager.isUpdateAvailable.value)

        manager.completeUpdateAndDismiss()
        assertFalse(manager.isUpdateAvailable.value)
        assertFalse(manager.isDownloaded.value)
    }
}
