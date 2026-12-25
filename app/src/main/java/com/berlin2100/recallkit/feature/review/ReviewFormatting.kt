package com.berlin2100.recallkit.feature.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.domain.model.ReviewRating
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Formats a review timestamp using the device locale and time zone. */
internal fun formatReviewTimestamp(timestamp: Long): String =
    DateFormat.getDateTimeInstance(
        DateFormat.MEDIUM,
        DateFormat.SHORT,
        Locale.getDefault(),
    ).format(Date(timestamp))

/** Maps a stored SM-2 quality to its localized rating label. */
@Composable
internal fun reviewRatingLabel(rating: ReviewRating?): String = stringResource(
    when (rating) {
        ReviewRating.AGAIN -> R.string.review_rating_again
        ReviewRating.HARD -> R.string.review_rating_hard
        ReviewRating.GOOD -> R.string.review_rating_good
        ReviewRating.EASY -> R.string.review_rating_easy
        null -> R.string.review_rating_unknown
    },
)
