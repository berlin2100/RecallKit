package com.berlin2100.recallkit.core.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.LayoutDirection
import com.berlin2100.recallkit.core.ui.theme.RecallKitTheme
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import java.util.Locale

/**
 * Applies persisted language and theme preferences to the whole Compose tree.
 * The selected language overrides the configuration locale direction-aware for
 * both resources and layout, while the theme choice controls light/dark
 * independently of the system setting when requested.
 */
@Composable
fun LocalizedRecallKitTheme(
    settings: AppSettings,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val currentConfiguration = LocalConfiguration.current
    val (locale, direction) = remember(settings.language) {
        when (settings.language) {
            AppLanguage.ENGLISH -> Locale.forLanguageTag("en") to LayoutDirection.Ltr
            AppLanguage.PERSIAN -> Locale.forLanguageTag("fa") to LayoutDirection.Rtl
        }
    }
    val configuration = remember(currentConfiguration, locale) {
        Configuration(currentConfiguration).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }
    val localizedContext = remember(baseContext, configuration) {
        baseContext.createConfigurationContext(configuration)
    }
    val activityResultRegistryOwner = remember(baseContext) {
        baseContext.findActivityResultRegistryOwner()
    }
    val darkTheme = when (settings.theme) {
        AppThemeOption.SYSTEM -> isSystemInDarkTheme()
        AppThemeOption.LIGHT -> false
        AppThemeOption.DARK -> true
    }

    DisposableEffect(locale) {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        onDispose { Locale.setDefault(previous) }
    }

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides configuration,
        LocalResources provides localizedContext.resources,
        LocalLayoutDirection provides direction,
    ) {
        if (activityResultRegistryOwner != null) {
            // Replacing LocalContext with a configuration context detaches it from
            // the Activity's ContextWrapper chain, so Compose's default owner
            // lookup from LocalContext can no longer find the Activity. Provide
            // the owner explicitly so rememberLauncherForActivityResult works on
            // every destination (notably Documents and Settings).
            CompositionLocalProvider(
                LocalActivityResultRegistryOwner provides activityResultRegistryOwner,
            ) {
                RecallKitTheme(darkTheme = darkTheme, content = content)
            }
        } else {
            RecallKitTheme(darkTheme = darkTheme, content = content)
        }
    }
}

/**
 * Resolves the nearest [ActivityResultRegistryOwner] by walking the context
 * wrapper chain, mirroring Compose's fallback lookup. This must be done before
 * [LocalContext] is replaced with a context created by
 * [Context.createConfigurationContext], because that context is not a
 * [ContextWrapper] around the Activity.
 */
internal fun Context.findActivityResultRegistryOwner(): ActivityResultRegistryOwner? =
    findOwnerInWrapperChain(this, ActivityResultRegistryOwner::class.java) { context ->
        (context as? ContextWrapper)?.baseContext
    }

internal fun <T : Any> findOwnerInWrapperChain(
    start: Any?,
    ownerType: Class<T>,
    nextInChain: (Any) -> Any?,
): T? {
    var current = start
    while (current != null) {
        if (ownerType.isInstance(current)) return ownerType.cast(current)
        current = nextInChain(current)
    }
    return null
}
