/*
 * Purpose: Lets an eligible entrant choose and save a campsite star rating.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lambda.campsite.R
import com.lambda.campsite.controller.CampsiteRatingUiState
import com.lambda.campsite.view.components.SheetDragHandle
import com.lambda.campsite.view.theme.CampGold
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceLow

/** Rating action below the campsite's average rating. */
@Composable
fun CampsiteRatingSection(
    state: CampsiteRatingUiState,
    onRateRequested: (Int) -> Unit,
    onRetry: () -> Unit,
) {
    when {
        state.isLoading -> CircularProgressIndicator()
        state.loadFailed -> {
            Text(stringResource(R.string.campsite_rating_load_failed), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
        }
        state.eligibleReservationId == null -> Text(
            stringResource(R.string.campsite_rating_completed_stay),
            style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
        else -> {
            Text(stringResource(if (state.myRating == null) R.string.campsite_rating_prompt
                else R.string.campsite_rating_yours), style = MaterialTheme.typography.bodyMedium)
            RatingStars(state.myRating?.stars ?: 0, onRateRequested, iconSize = 36,
                centered = false)
            if (state.saved) Text(stringResource(R.string.campsite_rating_saved),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

/** A row of five buttons with one accessible choice per star value. */
@Composable
private fun RatingStars(selectedStars: Int, onSelect: (Int) -> Unit, iconSize: Int,
    centered: Boolean) {
    Row(horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()) {
        for (stars in 1..5) {
            IconButton(onClick = { onSelect(stars) },
                modifier = Modifier.size(52.dp).semantics { selected = stars == selectedStars }) {
                Icon(if (stars <= selectedStars) Icons.Outlined.Star else Icons.Outlined.StarBorder,
                    contentDescription = stringResource(R.string.campsite_rating_star_choice, stars),
                    modifier = Modifier.size(iconSize.dp), tint = CampGold)
            }
        }
    }
}

/** Bottom sheet based on the Flow 17 Figma rating mockup. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampsiteRatingSheet(
    campsiteName: String,
    state: CampsiteRatingUiState,
    onStarsSelected: (Int) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit,
) {
    if (!state.sheetOpen) return
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = CampSurfaceLow,
        dragHandle = { SheetDragHandle() }) {
        Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.campsite_rating_sheet_title, campsiteName),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() })
            RatingStars(state.selectedStars, onStarsSelected, iconSize = 44,
                centered = true)
            Text(stringResource(R.string.campsite_rating_selected, state.selectedStars),
                style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.campsite_rating_change_hint),
                style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
            if (state.saveFailed) Text(stringResource(R.string.campsite_rating_save_failed),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss, enabled = !state.isSaving) {
                    Text(stringResource(R.string.campsite_reviews_cancel))
                }
                Button(onClick = onSubmit,
                    enabled = !state.isSaving && state.selectedStars in 1..5) {
                    if (state.isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.campsite_rating_submit))
                }
            }
        }
    }
}
