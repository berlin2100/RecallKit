package com.berlin2100.recallkit

import android.app.Application
import com.berlin2100.recallkit.di.AppContainer

/**
 * Application entry point for RecallKit.
 *
 * Owns the manual dependency container that wires the Room database,
 * repository implementations, and domain use cases. The container is created
 * lazily and the database opens on first data access.
 */
class RecallKitApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
