package com.berlin2100.recallkit.feature.flashcards

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.domain.model.CardReviewFilter
import com.berlin2100.recallkit.domain.model.CardSortOption
import com.berlin2100.recallkit.domain.model.DeckSortOption
import com.berlin2100.recallkit.domain.model.SortDirection

/**
 * Compact sort selector and direction toggle for the deck list.
 */
@Composable
fun DeckSortControls(
    sortOption: DeckSortOption,
    direction: SortDirection,
    onSortOptionSelected: (DeckSortOption) -> Unit,
    onToggleDirection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = DeckSortOption.entries.map { option -> option to deckSortLabel(option) }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SortOptionControl(
            selectedLabel = deckSortLabel(sortOption),
            options = options,
            onOptionSelected = onSortOptionSelected,
            modifier = Modifier.weight(1f),
        )
        SortDirectionButton(direction = direction, onToggle = onToggleDirection)
    }
}

/**
 * Review-filter chips plus sort controls for cards inside a deck.
 */
@Composable
fun CardOrganizationControls(
    filter: CardReviewFilter,
    onFilterSelected: (CardReviewFilter) -> Unit,
    sortOption: CardSortOption,
    onSortOptionSelected: (CardSortOption) -> Unit,
    direction: SortDirection,
    onToggleDirection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sortOptions = CardSortOption.entries.map { option -> option to cardSortLabel(option) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CardReviewFilter.entries.forEach { option ->
                FilterChip(
                    selected = option == filter,
                    onClick = { onFilterSelected(option) },
                    label = { Text(text = cardFilterLabel(option)) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SortOptionControl(
                selectedLabel = cardSortLabel(sortOption),
                options = sortOptions,
                onOptionSelected = onSortOptionSelected,
                modifier = Modifier.weight(1f),
            )
            SortDirectionButton(direction = direction, onToggle = onToggleDirection)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SortOptionControl(
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onOptionSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp),
            shape = MaterialTheme.shapes.large,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_sort),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = selectedLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                painter = painterResource(R.drawable.ic_arrow_drop_down),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(text = label) },
                    onClick = {
                        expanded = false
                        onOptionSelected(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun SortDirectionButton(
    direction: SortDirection,
    onToggle: () -> Unit,
) {
    val directionLabel = stringResource(
        if (direction == SortDirection.ASCENDING) {
            R.string.sort_ascending
        } else {
            R.string.sort_descending
        },
    )
    IconButton(onClick = onToggle) {
        Icon(
            painter = painterResource(
                if (direction == SortDirection.ASCENDING) {
                    R.drawable.ic_arrow_upward
                } else {
                    R.drawable.ic_arrow_downward
                },
            ),
            contentDescription = stringResource(
                R.string.sort_direction_cd,
                directionLabel,
            ),
        )
    }
}

@Composable
private fun deckSortLabel(option: DeckSortOption): String = stringResource(
    when (option) {
        DeckSortOption.ALPHABETICAL -> R.string.deck_sort_alphabetical
        DeckSortOption.CREATION_DATE -> R.string.deck_sort_creation_date
        DeckSortOption.CARD_COUNT -> R.string.deck_sort_card_count
        DeckSortOption.UPDATED_DATE -> R.string.deck_sort_updated_date
    },
)

@Composable
private fun cardSortLabel(option: CardSortOption): String = stringResource(
    when (option) {
        CardSortOption.CREATION_ORDER -> R.string.card_sort_creation_order
        CardSortOption.QUESTION_ALPHABETICAL -> R.string.card_sort_question_alphabetical
        CardSortOption.NEXT_REVIEW_DATE -> R.string.card_sort_next_review_date
    },
)

@Composable
private fun cardFilterLabel(filter: CardReviewFilter): String = stringResource(
    when (filter) {
        CardReviewFilter.ALL -> R.string.filter_all
        CardReviewFilter.DUE -> R.string.filter_due
        CardReviewFilter.UPCOMING -> R.string.filter_upcoming
        CardReviewFilter.NO_REVIEW_HISTORY -> R.string.filter_no_review_history
    },
)
