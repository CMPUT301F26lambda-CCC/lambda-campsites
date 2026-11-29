/*
 * Purpose: The admin's list of every campsite, with each entry's name, owner
 * and location, leading to the campsite's details and moderation screen
 * (US 03.04.01, 03.09.01, 03.10.01).
 * Outstanding issues: Removing the campsite itself comes with Flow 25 (#41).
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 list screen, following OwnerCampsiteListScreen; human review
 * is pending. The same assistant helped add the owner line for Flow 24
 * (US 03.04.01); human review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add each campsite's photo to its row (US 03.04.01), on November
 * 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminCampsiteListController
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.view.components.CampsiteRating
import com.lambda.campsite.view.theme.CampField
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import com.lambda.campsite.view.theme.StatusBarIconStyle

/**
 * The admin campsites tab (US 03.04.01, 03.09.01, 03.10.01). Every campsite,
 * published or not, with its name, owner and location, opens its details and
 * moderation screen.
 *
 * @param controller the list controller watching every campsite.
 * @param onCampsiteClick opens the campsite's details and moderation screen.
 */
@Composable
fun AdminCampsiteListScreen(
    controller: AdminCampsiteListController,
    onCampsiteClick: (Campsite) -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminCampsiteListContent(state.campsites, state.isLoading, state.loadFailed,
        onCampsiteClick = onCampsiteClick, onRetry = controller::onRetry, photoUrls = state.photoUrls)
}

/**
 * The stateless list content, so UI tests can render it without Firestore.
 *
 * @param photoUrls photo download URLs by image ID. A campsite without one
 *   shows the placeholder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminCampsiteListContent(
    campsites: List<Campsite>,
    isLoading: Boolean,
    loadFailed: Boolean,
    onCampsiteClick: (Campsite) -> Unit,
    onRetry: () -> Unit,
    photoUrls: Map<String, String> = emptyMap(),
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = {
            Text(stringResource(R.string.admin_campsite_list_title),
                modifier = Modifier.semantics { heading() })
        }, colors = TopAppBarDefaults.topAppBarColors(
            containerColor = ForestGreen, titleContentColor = Color.White))
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Mint)) {
            when {
                isLoading && campsites.isEmpty() -> Box(Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ForestGreen)
                }
                loadFailed && campsites.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.admin_campsite_list_load_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) {
                        Text(stringResource(R.string.owner_retry))
                    }
                }
                campsites.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.admin_campsite_list_empty),
                        style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(campsites, key = { it.id }) { camp ->
                        AdminCampsiteListRow(camp, camp.imageId?.let { photoUrls[it] }) { onCampsiteClick(camp) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminCampsiteListRow(camp: Campsite, photoUrl: String?, onClick: () -> Unit) {
    val stateLabel = stringResource(if (camp.published) R.string.admin_campsite_published
        else R.string.admin_campsite_unpublished)
    val owner = camp.ownerName.ifBlank { stringResource(R.string.admin_owner_unknown) }
    val subtitle = listOf(owner, camp.location, stateLabel).joinToString(" · ")
    val rowDescription = "${camp.name}, $subtitle"

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(CampSurfaceHigh).clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics(mergeDescendants = true) { contentDescription = rowDescription },
        verticalAlignment = Alignment.CenterVertically) {
        Surface(color = CampField, shape = RoundedCornerShape(12.dp), modifier = Modifier.size(56.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Photo, contentDescription = null, tint = CampSecondaryText)
                // Decorative: the row already reads the campsite's name.
                if (photoUrl != null) AsyncImage(model = photoUrl, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(camp.name, style = MaterialTheme.typography.bodyMedium, color = CampOnSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CampSecondaryText)
            CampsiteRating(camp.averageRating, camp.ratingCount, compact = true)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = CampSecondaryText)
    }
}
