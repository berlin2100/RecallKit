package com.berlin2100.recallkit.core.ui.startup

/**
 * Persisted-safe state for the one-time startup animation.
 *
 * The "played" flag is marked as soon as the animation is shown, so a
 * configuration change during the animation skips to the dashboard instead of
 * replaying the sequence. Ordinary in-app navigation never recreates the root
 * host, so the animation stays dismissed once it finishes.
 */
internal class StartupAnimationState(
    hasAlreadyPlayed: Boolean = false,
) {
    var hasPlayedOnLaunch: Boolean = hasAlreadyPlayed
        private set

    var overlayVisible: Boolean = !hasAlreadyPlayed
        private set

    fun markPlayedOnLaunch() {
        hasPlayedOnLaunch = true
    }

    fun onAnimationFinished() {
        overlayVisible = false
    }
}
