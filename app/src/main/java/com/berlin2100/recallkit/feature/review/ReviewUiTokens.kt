package com.berlin2100.recallkit.feature.review

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.theme.RatingColorTokens
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.ReviewRating

/** Localized rating visuals: a friendly glyph paired with distinct color tokens. */
internal data class RatingVisual(
    val glyph: String,
    val colors: RatingColorTokens,
)

@Composable
internal fun ratingVisual(rating: ReviewRating?): RatingVisual {
    val extended = RecallTheme.colors
    return when (rating) {
        ReviewRating.AGAIN -> RatingVisual(RecallGlyphs.AGAIN, extended.ratingAgain)
        ReviewRating.HARD -> RatingVisual(RecallGlyphs.HARD, extended.ratingHard)
        ReviewRating.GOOD -> RatingVisual(RecallGlyphs.GOOD, extended.ratingGood)
        ReviewRating.EASY -> RatingVisual(RecallGlyphs.EASY, extended.ratingEasy)
        null -> RatingVisual(
            glyph = RecallGlyphs.UNKNOWN,
            colors = RatingColorTokens(
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
                accent = MaterialTheme.colorScheme.outline,
            ),
        )
    }
}
