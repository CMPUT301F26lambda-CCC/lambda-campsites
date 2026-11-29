/*
 * Purpose: The admin's view of one campsite's full details, ratings and
 * reviews, with a remove action for each (US 03.04.01, 03.09.01, 03.10.01),
 * and a Remove action for the campsite itself (US 03.01.01, Flow 25, #41),
 * which warns but doesn't block on an active lottery or reservation.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 moderation screen, its confirmation dialog and its TalkBack
 * labels; human review is pending. The same assistant helped add the full
 * campsite details section for Flow 24 (US 03.04.01); human review is
 * pending.
 *
 * The campsite removal action was added by Aarush Bhat with the assistance
 * of Claude Sonnet 5 (Anthropic), through Claude Code, in November 2026.
 * Aarush Bhat reviewed and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki disable Remove campsite while the removal runs (#41), on November
 * 28, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminCampsiteModerationController
import com.lambda.campsite.controller.AdminCampsiteModerationUiState
import com.lambda.campsite.controller.ModerationItemId
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.CampsiteReview
import com.lambda.campsite.model.Rating
import com.lambda.campsite.view.components.CampsiteReadingSection
import com.lambda.campsite.view.components.CampsiteRating
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import com.lambda.campsite.view.theme.StatusBarIconStyle
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * One campsite's details and moderation screen (US 03.04.01, 03.09.01,
 * 03.10.01). The admin sees the campsite's full details, and every rating and
 * review with a remove action for each; the live lists and the campsite's
 * average update on their own.
 *
 * @param controller the moderation controller for this campsite.
 * @param onBack returns to the admin's campsite list.
 */
@Composable
fun AdminCampsiteModerationScreen(
    controller: AdminCampsiteModerationController,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminCampsiteModerationContent(state,
        onRetry = controller::onRetry,
        onRemoveRequested = controller::onRemoveRequested,
        onRemovalConfirmed = controller::onRemovalConfirmed,
        onRemovalDismissed = controller::onRemovalDismissed,
        onRemovalRetry = controller::onRemovalRetry,
        onBack = onBack,
        onRemoveCampsiteClicked = controller::onRemoveCampsiteClicked,
        onRemoveCampsiteConfirmed = controller::onRemoveCampsiteConfirmed,
        onRemoveCampsiteDismissed = controller::onRemoveCampsiteDismissed)
    if (state.campsiteRemoved) {
        LaunchedEffect(Unit) { onBack() }
    }
}

/** The stateless moderation content, so UI tests can render it without Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCampsiteModerationContent(
    state: AdminCampsiteModerationUiState,
    onRetry: () -> Unit,
    onRemoveRequested: (ModerationItemId) -> Unit,
    onRemovalConfirmed: () -> Unit,
    onRemovalDismissed: () -> Unit,
    onRemovalRetry: () -> Unit,
    onBack: () -> Unit,
    onRemoveCampsiteClicked: () -> Unit = {},
    onRemoveCampsiteConfirmed: () -> Unit = {},
    onRemoveCampsiteDismissed: () -> Unit = {},
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.admin_moderation_title)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.entrant_campsite_back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen,
                titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        Surface(Modifier.fillMaxWidth().padding(padding), color = Mint,
            contentColor = CampOnSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            when {
                state.isLoading -> Column(Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                }
                state.loadFailed -> Column(Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.admin_moderation_load_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) { Text(stringResource(R.string.owner_retry)) }
                }
                state.campsite == null -> Text(
                    stringResource(R.string.admin_moderation_no_such_campsite),
                    Modifier.padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium)
                else -> ModerationLists(state, onRemoveRequested, onRemovalRetry, onRemoveCampsiteClicked)
            }
        }
        val pending = state.pendingRemoval
        if (pending != null) RemovalConfirmation(pending, onRemovalConfirmed, onRemovalDismissed)
        if (state.confirmingCampsiteRemoval) {
            RemoveCampsiteConfirmation(
                campsiteName = state.campsite?.name.orEmpty(),
                warn = state.hasActiveLottery || state.hasActiveReservation,
                removing = state.removingCampsite,
                onConfirmed = onRemoveCampsiteConfirmed,
                onDismissed = onRemoveCampsiteDismissed,
            )
        }
    }
}

@Composable
private fun ModerationLists(
    state: AdminCampsiteModerationUiState,
    onRemoveRequested: (ModerationItemId) -> Unit,
    onRemovalRetry: () -> Unit,
    onRemoveCampsiteClicked: () -> Unit,
) {
    val camp = state.campsite ?: return
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            CampsiteDetails(camp, state.photoUrl)
        }
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // The name, owner, location and rating live in the details
                // item above; this item holds the removal actions.
                Button(
                    onClick = onRemoveCampsiteClicked,
                    enabled = !state.removingCampsite,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(R.string.admin_remove_campsite_button))
                }
                if (state.campsiteRemovalFailed) {
                    Text(stringResource(R.string.admin_remove_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                }
                val failure = state.removalFailed
                if (failure != null) {
                    Text(stringResource(R.string.admin_moderation_removal_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                    TextButton(onClick = onRemovalRetry) {
                        Text(stringResource(R.string.owner_retry))
                    }
                }
                state.removed?.let { removed ->
                    Text(stringResource(if (removed.isRating)
                        R.string.admin_moderation_rating_removed
                        else R.string.admin_moderation_review_removed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        }
        item {
            CampsiteReadingSection(stringResource(R.string.admin_moderation_ratings_heading)) {
                if (state.ratings.isEmpty()) {
                    Text(stringResource(R.string.admin_moderation_ratings_empty),
                        style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                } else state.ratings.forEach { rating ->
                    RatingRow(rating, state.removing, onRemoveRequested)
                }
            }
        }
        item {
            CampsiteReadingSection(stringResource(R.string.admin_moderation_reviews_heading)) {
                if (state.reviews.isEmpty()) {
                    Text(stringResource(R.string.admin_moderation_reviews_empty),
                        style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                } else state.reviews.forEach { review ->
                    ReviewRow(review, state.removing, onRemoveRequested)
                }
            }
        }
    }
}

/**
 * The campsite's full details (US 03.04.01): its photo, name, owner,
 * location, description, amenities, occupancy, price, rules and published
 * state, with its live average rating.
 */
@Composable
private fun CampsiteDetails(camp: Campsite, photoUrl: String?) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(160.dp)
            .clip(RoundedCornerShape(16.dp)).background(CampSurfaceHigh),
            contentAlignment = Alignment.Center) {
            if (photoUrl != null) {
                AsyncImage(photoUrl,
                    contentDescription = stringResource(R.string.owner_campsite_photo, camp.name),
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Text(stringResource(R.string.entrant_campsite_photo_placeholder),
                    style = MaterialTheme.typography.labelMedium, color = CampSecondaryText)
            }
        }
        Text(camp.name, style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() })
        DetailLine(stringResource(R.string.admin_campsite_details_owner),
            camp.ownerName.ifBlank { stringResource(R.string.admin_owner_unknown) })
        DetailLine(stringResource(R.string.admin_campsite_details_location), camp.location)
        CampsiteRating(camp.averageRating, camp.ratingCount)
        Text(stringResource(if (camp.published) R.string.admin_campsite_published
            else R.string.admin_campsite_unpublished),
            style = MaterialTheme.typography.labelLarge, color = CampSecondaryText)
        DetailLine(stringResource(R.string.admin_campsite_details_description),
            camp.description.ifBlank { stringResource(R.string.admin_campsite_details_none) })
        DetailLine(stringResource(R.string.heading_amenities),
            camp.amenities.joinToString(", ").ifBlank {
                stringResource(R.string.admin_campsite_details_none)
            })
        DetailLine(stringResource(R.string.admin_campsite_details_occupancy),
            stringResource(R.string.admin_campsite_details_occupancy_format, camp.maxOccupancy))
        DetailLine(stringResource(R.string.admin_campsite_details_price),
            camp.pricePerNight?.let { stringResource(R.string.price_per_night_format, it) }
                ?: stringResource(R.string.admin_campsite_details_no_price))
        DetailLine(stringResource(R.string.owner_rules_label),
            camp.rules.ifBlank { stringResource(R.string.admin_campsite_details_none) })
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = CampSecondaryText)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun RatingRow(
    rating: Rating,
    removing: ModerationItemId?,
    onRemoveRequested: (ModerationItemId) -> Unit,
) {
    val item = ModerationItemId(isRating = true, id = rating.raterId)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = CampSurfaceHigh, contentColor = CampOnSurface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.admin_moderation_stars_format, rating.stars),
                style = MaterialTheme.typography.titleSmall)
            Text(rating.ratedAt.toDate().toInstant().atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())),
                style = MaterialTheme.typography.labelSmall, color = CampSecondaryText)
            RemoveAction(item, removing, onRemoveRequested)
        }
    }
}

@Composable
private fun ReviewRow(
    review: CampsiteReview,
    removing: ModerationItemId?,
    onRemoveRequested: (ModerationItemId) -> Unit,
) {
    val item = ModerationItemId(isRating = false, id = review.reviewerId)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = CampSurfaceHigh, contentColor = CampOnSurface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(review.text, style = MaterialTheme.typography.bodyMedium)
            Text(review.postedAt.toDate().toInstant().atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())),
                style = MaterialTheme.typography.labelSmall, color = CampSecondaryText)
            RemoveAction(item, removing, onRemoveRequested)
        }
    }
}

@Composable
private fun RemoveAction(
    item: ModerationItemId,
    removing: ModerationItemId?,
    onRemoveRequested: (ModerationItemId) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically) {
        if (removing == item) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
            TextButton(onClick = { onRemoveRequested(item) }, enabled = removing == null) {
                Text(stringResource(R.string.admin_moderation_remove))
            }
        }
    }
}

/** Asks once more before the permanent removal (US 03.09.01, 03.10.01). */
@Composable
private fun RemovalConfirmation(
    pending: ModerationItemId,
    onRemovalConfirmed: () -> Unit,
    onRemovalDismissed: () -> Unit,
) {
    AlertDialog(onDismissRequest = onRemovalDismissed,
        title = { Text(stringResource(if (pending.isRating)
            R.string.admin_moderation_remove_rating_title
            else R.string.admin_moderation_remove_review_title)) },
        text = { Text(stringResource(if (pending.isRating)
            R.string.admin_moderation_remove_rating_body
            else R.string.admin_moderation_remove_review_body)) },
        confirmButton = {
            Button(onClick = onRemovalConfirmed) {
                Text(stringResource(R.string.admin_moderation_confirm_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onRemovalDismissed) {
                Text(stringResource(R.string.admin_moderation_keep))
            }
        })
}

/**
 * Asks once more before removing the campsite itself (US 03.01.01). Warns
 * if [warn] is set, but the confirm button always removes it either way.
 */
@Composable
private fun RemoveCampsiteConfirmation(
    campsiteName: String,
    warn: Boolean,
    removing: Boolean,
    onConfirmed: () -> Unit,
    onDismissed: () -> Unit,
) {
    AlertDialog(onDismissRequest = { if (!removing) onDismissed() },
        title = { Text(stringResource(R.string.admin_remove_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.admin_remove_confirm_body, campsiteName))
                if (warn) {
                    Text(stringResource(R.string.admin_remove_warning_active),
                        color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirmed, enabled = !removing) {
                if (removing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.admin_moderation_confirm_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissed, enabled = !removing) {
                Text(stringResource(R.string.admin_moderation_keep))
            }
        })
}
