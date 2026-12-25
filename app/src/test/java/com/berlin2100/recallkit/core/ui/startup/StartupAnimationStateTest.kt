package com.berlin2100.recallkit.core.ui.startup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behavior tests for the one-time startup overlay state.
 *
 * The host persists the "played" flag as soon as the animation starts, so a
 * configuration change recreates the activity without replaying the splash,
 * and completing the animation never makes it reappear during navigation.
 */
class StartupAnimationStateTest {

    @Test
    fun freshLaunchShowsOverlayAndHasNotPlayedYet() {
        val state = StartupAnimationState()

        assertTrue(state.overlayVisible)
        assertFalse(state.hasPlayedOnLaunch)
    }

    @Test
    fun markingPlayedKeepsOverlayVisibleUntilAnimationFinishes() {
        val state = StartupAnimationState()

        state.markPlayedOnLaunch()

        assertTrue(state.hasPlayedOnLaunch)
        assertTrue(state.overlayVisible)
    }

    @Test
    fun finishingAnimationHidesOverlay() {
        val state = StartupAnimationState()
        state.markPlayedOnLaunch()

        state.onAnimationFinished()

        assertFalse(state.overlayVisible)
        assertTrue(state.hasPlayedOnLaunch)
    }

    @Test
    fun configurationChangeMidAnimationSkipsOverlayInsteadOfRestarting() {
        val original = StartupAnimationState()
        original.markPlayedOnLaunch()

        // Activity recreation restores the saved boolean and creates a new state.
        val recreated = StartupAnimationState(hasAlreadyPlayed = original.hasPlayedOnLaunch)

        assertTrue(recreated.hasPlayedOnLaunch)
        assertFalse(recreated.overlayVisible)
    }

    @Test
    fun recreatedActivityAfterCompletionDoesNotReplayAnimation() {
        val original = StartupAnimationState()
        original.markPlayedOnLaunch()
        original.onAnimationFinished()

        val recreated = StartupAnimationState(hasAlreadyPlayed = original.hasPlayedOnLaunch)

        assertTrue(recreated.hasPlayedOnLaunch)
        assertFalse(recreated.overlayVisible)
    }

    @Test
    fun repeatedFinishCallbacksRemainHiddenDuringNavigation() {
        val state = StartupAnimationState()
        state.markPlayedOnLaunch()
        state.onAnimationFinished()

        state.onAnimationFinished()
        state.onAnimationFinished()

        assertFalse(state.overlayVisible)
        assertTrue(state.hasPlayedOnLaunch)
    }
}
