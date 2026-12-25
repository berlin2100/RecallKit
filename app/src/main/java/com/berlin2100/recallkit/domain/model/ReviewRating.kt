package com.berlin2100.recallkit.domain.model

/**
 * The four user-facing review grades. Each maps to exactly one SM-2 answer
 * quality value so scheduling stays deterministic and consistent.
 */
enum class ReviewRating(val quality: Int) {
    AGAIN(0),
    HARD(3),
    GOOD(4),
    EASY(5),
    ;

    companion object {
        /** Returns the rating for a persisted SM-2 quality, or `null` if unknown. */
        fun fromQuality(quality: Int): ReviewRating? =
            entries.firstOrNull { it.quality == quality }
    }
}
