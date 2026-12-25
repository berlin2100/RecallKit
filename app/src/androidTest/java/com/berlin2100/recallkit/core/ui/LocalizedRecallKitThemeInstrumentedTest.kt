package com.berlin2100.recallkit.core.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.SideEffect
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.berlin2100.recallkit.domain.model.AppSettings
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compile-verified instrumentation regression test for the Phase 7 crash.
 *
 * It composes rememberLauncherForActivityResult inside LocalizedRecallKitTheme,
 * the common setup used by Documents and Settings. Before the fix the
 * composition threw IllegalStateException because LocalContext no longer
 * exposed the ActivityResultRegistryOwner.
 */
class LocalizedRecallKitThemeInstrumentedTest {

    @Test
    fun activityResultLauncherComposesInsideLocalizedTheme() {
        ActivityScenario.launch(LocalizedRecallKitThemeTestActivity::class.java).use { scenario ->
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            scenario.onActivity { activity ->
                assertTrue(activity.launcherRegistered)
                assertSame(activity, activity.observedOwner)
            }
        }
    }
}

class LocalizedRecallKitThemeTestActivity : ComponentActivity() {
    var observedOwner: ActivityResultRegistryOwner? = null
    var launcherRegistered: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LocalizedRecallKitTheme(settings = AppSettings()) {
                val owner = LocalActivityResultRegistryOwner.current
                rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { }
                SideEffect {
                    observedOwner = owner
                    launcherRegistered = true
                }
            }
        }
    }
}
