/*
 * Purpose: shows swipeable featured campsite cards on entrant Home (Flow 29).
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.lambda.campsite.R
import com.lambda.campsite.controller.FeaturedCampsitesUiState
import com.lambda.campsite.controller.LotteryController
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.view.components.CampsiteStatusChip
import com.lambda.campsite.view.theme.CampField
import com.lambda.campsite.view.theme.CampGold
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.ForestGreen

/** The Home section keeps its heading and status visible while cards scroll sideways. */
@Composable
fun FeaturedCampsiteCarousel(state: FeaturedCampsitesUiState, onDetails: (String) -> Unit,
    onRetry: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.featured_title), style = MaterialTheme.typography.titleMedium,
            color = ForestGreen, modifier = Modifier.semantics { heading() })
        when {
            state.isLoading -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text(stringResource(R.string.featured_loading))
            }
            state.loadFailed -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.featured_load_failed),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.featured_retry)) }
            }
            state.campsites.isEmpty() -> Text(stringResource(R.string.featured_empty),
                style = MaterialTheme.typography.bodyMedium)
            else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.campsites, key = { it.id }) { site ->
                        FeaturedCampsiteCard(site, site.imageId?.let { state.photoUrls[it] }, { onDetails(site.id) })
                    }
                }
                if (state.failedPhotoIds.isNotEmpty()) {
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.featured_retry_photos)) }
                }
            }
        }
    }
}

/** One card shows every campsite detail requested by the featured carousel story. */
@Composable
private fun FeaturedCampsiteCard(site: Campsite, photoUrl: String?, onDetails: () -> Unit) {
    val lottery: LotteryController = viewModel(key = "featured-lottery-${site.id}",
        factory = LotteryController.createFactory(site.id))
    val lotteryState by lottery.state.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { lottery.onRefreshTime() }
    val openLottery = lotteryState.lotteries.any { it.isRegistrationOpen(lotteryState.observedAt) }
    Card(onClick = onDetails, modifier = Modifier.width(292.dp), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CampSurfaceHigh, contentColor = CampOnSurface)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))) {
                if (photoUrl != null) AsyncImage(model = photoUrl,
                    contentDescription = stringResource(R.string.featured_photo, site.name),
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(140.dp))
                else Surface(color = CampField, modifier = Modifier.fillMaxWidth().height(140.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Photo, contentDescription = null, tint = CampSecondaryText,
                            modifier = Modifier.size(36.dp))
                    }
                }
            }
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(site.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                FeaturedInfo(Icons.Outlined.LocationOn, site.location)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    FeaturedInfo(Icons.Outlined.Person, stringResource(R.string.campsite_guest_summary, site.maxOccupancy))
                    Icon(Icons.Outlined.Star, contentDescription = null, tint = CampGold, modifier = Modifier.size(18.dp))
                    Text(site.averageRating?.let { stringResource(R.string.featured_rating_format, it, site.ratingCount) }
                        ?: stringResource(R.string.featured_rating_unknown), style = MaterialTheme.typography.bodySmall)
                }
                Text(site.pricePerNight?.let { stringResource(R.string.price_per_night_format, it) }
                    ?: stringResource(R.string.featured_price_unknown), style = MaterialTheme.typography.bodyMedium)
                if (openLottery) CampsiteStatusChip(stringResource(R.string.featured_lottery_open), positive = true)
                Text(stringResource(R.string.featured_card_details, site.name), color = ForestGreen,
                    style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.End))
            }
        }
    }
}

/** Compact icon and value row in a featured card. */
@Composable
private fun FeaturedInfo(icon: androidx.compose.ui.graphics.vector.ImageVector, value: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = CampSecondaryText, modifier = Modifier.size(18.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, color = CampSecondaryText, maxLines = 1)
    }
}
