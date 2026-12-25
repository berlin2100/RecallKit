package com.berlin2100.recallkit.core.ui.startup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Timeline tests for the startup animation curves. These verify the required
 * fade/scale entrance, the delayed upward title motion, the short overlay
 * reveal into the dashboard, and the 800-1000 ms total duration.
 */
class StartupAnimationSpecTest {

    @Test
    fun totalDurationIsShortAndFullyAccountedFor() {
        assertTrue(StartupAnimationSpec.TOTAL_DURATION_MS in 800L..1000L)
        assertEquals(
            StartupAnimationSpec.TOTAL_DURATION_MS,
            StartupAnimationSpec.EXIT_START_MS + StartupAnimationSpec.EXIT_DURATION_MS,
        )
    }

    @Test
    fun logoFadesInAndScalesSmoothly() {
        assertEquals(0f, StartupAnimationSpec.logoAlpha(0L), 0.0001f)
        assertEquals(
            StartupAnimationSpec.LOGO_INITIAL_SCALE,
            StartupAnimationSpec.logoScale(0L),
            0.0001f,
        )

        val logoEnd = StartupAnimationSpec.LOGO_START_MS + StartupAnimationSpec.LOGO_DURATION_MS
        var previousAlpha = -1f
        var previousScale = -1f
        for (elapsed in 0L..logoEnd step 20L) {
            val alpha = StartupAnimationSpec.logoAlpha(elapsed)
            val scale = StartupAnimationSpec.logoScale(elapsed)
            assertTrue(alpha in 0f..1f)
            assertTrue(scale in StartupAnimationSpec.LOGO_INITIAL_SCALE..1f)
            assertTrue(alpha >= previousAlpha)
            assertTrue(scale >= previousScale)
            previousAlpha = alpha
            previousScale = scale
        }

        assertEquals(1f, StartupAnimationSpec.logoAlpha(logoEnd), 0.0001f)
        assertEquals(1f, StartupAnimationSpec.logoScale(logoEnd), 0.0001f)
        assertEquals(1f, StartupAnimationSpec.logoAlpha(StartupAnimationSpec.TOTAL_DURATION_MS), 0.0001f)
        assertEquals(1f, StartupAnimationSpec.logoScale(StartupAnimationSpec.TOTAL_DURATION_MS), 0.0001f)
    }

    @Test
    fun titleAppearsAfterDelayAndMovesUpSubtly() {
        assertTrue(StartupAnimationSpec.TITLE_START_MS > StartupAnimationSpec.LOGO_START_MS)
        assertEquals(0f, StartupAnimationSpec.titleAlpha(0L), 0.0001f)
        assertEquals(0f, StartupAnimationSpec.titleAlpha(StartupAnimationSpec.TITLE_START_MS), 0.0001f)
        assertEquals(
            StartupAnimationSpec.TITLE_INITIAL_OFFSET_DP,
            StartupAnimationSpec.titleOffsetDp(StartupAnimationSpec.TITLE_START_MS),
            0.0001f,
        )

        val titleEnd = StartupAnimationSpec.TITLE_START_MS + StartupAnimationSpec.TITLE_DURATION_MS
        var previousAlpha = -1f
        var previousOffset = Float.MAX_VALUE
        for (elapsed in StartupAnimationSpec.TITLE_START_MS..titleEnd step 20L) {
            val alpha = StartupAnimationSpec.titleAlpha(elapsed)
            val offset = StartupAnimationSpec.titleOffsetDp(elapsed)
            assertTrue(alpha in 0f..1f)
            assertTrue(offset in 0f..StartupAnimationSpec.TITLE_INITIAL_OFFSET_DP)
            assertTrue(alpha >= previousAlpha)
            assertTrue(offset <= previousOffset)
            previousAlpha = alpha
            previousOffset = offset
        }

        assertEquals(1f, StartupAnimationSpec.titleAlpha(titleEnd), 0.0001f)
        assertEquals(0f, StartupAnimationSpec.titleOffsetDp(titleEnd), 0.0001f)
        assertEquals(1f, StartupAnimationSpec.titleAlpha(StartupAnimationSpec.TOTAL_DURATION_MS), 0.0001f)
        assertEquals(
            0f,
            StartupAnimationSpec.titleOffsetDp(StartupAnimationSpec.TOTAL_DURATION_MS),
            0.0001f,
        )
    }

    @Test
    fun overlayFadesOutSmoothlyIntoDashboard() {
        assertEquals(1f, StartupAnimationSpec.overlayAlpha(0L), 0.0001f)
        assertEquals(1f, StartupAnimationSpec.overlayAlpha(StartupAnimationSpec.EXIT_START_MS), 0.0001f)

        var previousAlpha = Float.MAX_VALUE
        for (elapsed in StartupAnimationSpec.EXIT_START_MS..StartupAnimationSpec.TOTAL_DURATION_MS step 20L) {
            val alpha = StartupAnimationSpec.overlayAlpha(elapsed)
            assertTrue(alpha in 0f..1f)
            assertTrue(alpha <= previousAlpha)
            previousAlpha = alpha
        }

        assertEquals(0f, StartupAnimationSpec.overlayAlpha(StartupAnimationSpec.TOTAL_DURATION_MS), 0.0001f)
        assertEquals(0f, StartupAnimationSpec.overlayAlpha(StartupAnimationSpec.TOTAL_DURATION_MS + 500L), 0.0001f)
    }

    @Test
    fun sequenceFinishesAtTotalDurationWithoutExtraWaiting() {
        val total = StartupAnimationSpec.TOTAL_DURATION_MS
        assertEquals(1f, StartupAnimationSpec.logoAlpha(total), 0.0001f)
        assertEquals(1f, StartupAnimationSpec.titleAlpha(total), 0.0001f)
        assertEquals(0f, StartupAnimationSpec.titleOffsetDp(total), 0.0001f)
        assertEquals(0f, StartupAnimationSpec.overlayAlpha(total), 0.0001f)

        for (elapsed in 0L..1_000L step 25L) {
            assertTrue(StartupAnimationSpec.logoAlpha(elapsed) in 0f..1f)
            assertTrue(StartupAnimationSpec.logoScale(elapsed) in 0f..1f)
            assertTrue(StartupAnimationSpec.titleAlpha(elapsed) in 0f..1f)
            assertTrue(
                StartupAnimationSpec.titleOffsetDp(elapsed) in
                    0f..StartupAnimationSpec.TITLE_INITIAL_OFFSET_DP,
            )
            assertTrue(StartupAnimationSpec.overlayAlpha(elapsed) in 0f..1f)
        }
    }
}
