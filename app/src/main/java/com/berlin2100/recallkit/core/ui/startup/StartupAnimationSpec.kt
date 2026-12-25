package com.berlin2100.recallkit.core.ui.startup

/**
 * Timing and easing curve for the short first-launch sequence.
 *
 * Kept as pure Kotlin so the complete 900 ms timeline can be unit-tested
 * without Compose or a device. The Compose overlay advances a single linear
 * clock over [TOTAL_DURATION_MS] and asks these functions for each frame's
 * properties, keeping entrance and exit perfectly synchronized.
 */
internal object StartupAnimationSpec {
    const val TOTAL_DURATION_MS = 900L

    const val LOGO_START_MS = 0L
    const val LOGO_DURATION_MS = 420L
    const val LOGO_INITIAL_SCALE = 0.82f

    const val TITLE_START_MS = 140L
    const val TITLE_DURATION_MS = 400L
    const val TITLE_INITIAL_OFFSET_DP = 16f

    const val EXIT_START_MS = 680L
    const val EXIT_DURATION_MS = 220L

    fun logoProgress(elapsedMs: Long): Float =
        easeOutCubic(segmentProgress(elapsedMs, LOGO_START_MS, LOGO_DURATION_MS))

    fun logoAlpha(elapsedMs: Long): Float = logoProgress(elapsedMs)

    fun logoScale(elapsedMs: Long): Float =
        LOGO_INITIAL_SCALE + (1f - LOGO_INITIAL_SCALE) * logoProgress(elapsedMs)

    fun titleProgress(elapsedMs: Long): Float =
        easeOutCubic(segmentProgress(elapsedMs, TITLE_START_MS, TITLE_DURATION_MS))

    fun titleAlpha(elapsedMs: Long): Float = titleProgress(elapsedMs)

    fun titleOffsetDp(elapsedMs: Long): Float =
        TITLE_INITIAL_OFFSET_DP * (1f - titleProgress(elapsedMs))

    fun exitProgress(elapsedMs: Long): Float =
        easeInOutCubic(segmentProgress(elapsedMs, EXIT_START_MS, EXIT_DURATION_MS))

    fun overlayAlpha(elapsedMs: Long): Float = 1f - exitProgress(elapsedMs)

    private fun segmentProgress(
        elapsedMs: Long,
        startMs: Long,
        durationMs: Long,
    ): Float {
        if (elapsedMs <= startMs) return 0f
        if (elapsedMs >= startMs + durationMs) return 1f
        return (elapsedMs - startMs).toFloat() / durationMs.toFloat()
    }

    private fun easeOutCubic(t: Float): Float {
        val inverse = 1f - t
        return 1f - inverse * inverse * inverse
    }

    private fun easeInOutCubic(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        return if (t < 0.5f) {
            4f * t * t * t
        } else {
            val inverse = -2f * t + 2f
            1f - (inverse * inverse * inverse) / 2f
        }
    }
}
