package com.example.update

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    fun testIsNewerVersion_semanticVersionComparison() {
        // Newer version cases
        assertTrue(AppUpdateManager.isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion("1.1.0", "1.0.5"))
        assertTrue(AppUpdateManager.isNewerVersion("2.0.0", "1.9.9"))
        assertTrue(AppUpdateManager.isNewerVersion("V1.0.1", "1.0.0"))
        assertTrue(AppUpdateManager.isNewerVersion("v1.0.2", "v1.0.1"))
        assertTrue(AppUpdateManager.isNewerVersion("V1.0.10", "1.0.9"))

        // Equal version cases (Must NOT flag update)
        assertFalse(AppUpdateManager.isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("V1.0.0", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.0", "V1.0.0"))

        // Older version cases (Must NOT flag update)
        assertFalse(AppUpdateManager.isNewerVersion("1.0.0", "1.0.1"))
        assertFalse(AppUpdateManager.isNewerVersion("1.0.0", "2.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("0.9.9", "1.0.0"))

        // Malformed or empty cases
        assertFalse(AppUpdateManager.isNewerVersion("", "1.0.0"))
        assertFalse(AppUpdateManager.isNewerVersion("unknown", "1.0.0"))
    }

    @Test
    fun testDismissOptionalUpdate_doesNotDismissIfMandatory() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = AppUpdateManager.getInstance(app)

        manager.setSimulatedUpdateForTesting(isAvailable = true, versionName = "1.2.0", isMandatory = true)
        assertTrue(manager.isMandatory.value)
        assertTrue(manager.isUpdateAvailable.value)

        manager.dismissOptionalUpdate()
        // If mandatory, update cannot be dismissed until updated
        assertTrue(manager.isUpdateAvailable.value)
    }

    @Test
    fun testCompleteUpdateAndDismiss() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val manager = AppUpdateManager.getInstance(app)

        manager.setSimulatedUpdateForTesting(isAvailable = true, versionName = "1.2.0", isMandatory = true)
        assertTrue(manager.isUpdateAvailable.value)

        manager.completeUpdateAndDismiss()
        assertFalse(manager.isUpdateAvailable.value)
        assertFalse(manager.isDownloaded.value)
    }
}
