package com.berlin2100.recallkit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.berlin2100.recallkit.core.ui.LocalizedRecallKitTheme
import com.berlin2100.recallkit.core.ui.RecallKitApp

/**
 * Single Activity that hosts the RecallKit Compose UI. Persisted language and
 * theme preferences are observed here so every destination and resource uses
 * the selected locale, layout direction, and light/dark palette.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as RecallKitApplication).container
        setContent {
            val settingsFlow = remember(container) { container.getSettingsUseCase() }
            val settings by settingsFlow.collectAsStateWithLifecycle(
                initialValue = container.initialSettings,
            )
            LocalizedRecallKitTheme(settings = settings) {
                RecallKitApp(container = container)
            }
        }
    }
}
