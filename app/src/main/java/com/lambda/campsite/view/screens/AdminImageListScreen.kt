/*
 * Purpose: The admin's view of every uploaded image, which campsite or
 * profile each one belongs to, and a remove action for each (US 03.06.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 image list screen, its confirmation dialog and its TalkBack
 * labels, following AdminCampsiteModerationScreen; human review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki name the image on each Remove button for TalkBack (#46), on
 * November 29, 2026. Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki show the uploader's name, not the campsite's, on November 30, 2026.
 * Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.lambda.campsite.controller.AdminImageListController
import com.lambda.campsite.controller.AdminImageListUiState
import com.lambda.campsite.controller.ImageOwnerInfo
import com.lambda.campsite.controller.ImageOwnerKind
import com.lambda.campsite.model.Image
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import com.lambda.campsite.view.theme.StatusBarIconStyle

/**
 * The admin images tab (US 03.06.01). Every uploaded image, campsite promo
 * photos and profile photos alike, with the campsite or profile using it and
 * a remove action for each.
 *
 * @param controller the list controller watching every image.
 */
@Composable
fun AdminImageListScreen(controller: AdminImageListController) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminImageListContent(state,
        onRetry = controller::onRetry,
        onRemoveRequested = controller::onRemoveRequested,
        onRemovalConfirmed = controller::onRemovalConfirmed,
        onRemovalDismissed = controller::onRemovalDismissed,
        onRemovalRetry = controller::onRemovalRetry)
}

/** The stateless list content, so UI tests can render it without Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminImageListContent(
    state: AdminImageListUiState,
    onRetry: () -> Unit,
    onRemoveRequested: (String) -> Unit,
    onRemovalConfirmed: () -> Unit,
    onRemovalDismissed: () -> Unit,
    onRemovalRetry: () -> Unit,
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = {
            Text(stringResource(R.string.admin_image_list_title),
                modifier = Modifier.semantics { heading() })
        }, colors = TopAppBarDefaults.topAppBarColors(
            containerColor = ForestGreen, titleContentColor = Color.White))
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Mint)) {
            if (state.removalFailed != null || state.removed != null) {
                RemovalResultLines(state, onRemovalRetry)
            }
            when {
                state.isLoading && !state.loadFailed && state.images.isEmpty() -> Box(Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ForestGreen)
                }
                state.loadFailed && state.images.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.admin_image_list_load_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) {
                        Text(stringResource(R.string.owner_retry))
                    }
                }
                state.images.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.admin_image_list_empty),
                        style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(state.images, key = { it.id }) { image ->
                            AdminImageListRow(image, state) { onRemoveRequested(image.id) }
                        }
                    }
                }
            }
        }
    }
    state.pendingRemoval?.let {
        RemovalConfirmation(onRemovalConfirmed, onRemovalDismissed)
    }
}

@Composable
private fun RemovalResultLines(state: AdminImageListUiState, onRemovalRetry: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        val failure = state.removalFailed
        if (failure != null) {
            Text(stringResource(R.string.admin_image_removal_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            TextButton(onClick = onRemovalRetry) {
                Text(stringResource(R.string.owner_retry))
            }
        }
        if (state.removed != null) {
            Text(stringResource(R.string.admin_image_removed),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun AdminImageListRow(image: Image, state: AdminImageListUiState, onRemove: () -> Unit) {
    val owner = state.owners[image.id]
    val title = when (owner?.kind) {
        ImageOwnerKind.CAMPSITE ->
            stringResource(R.string.admin_image_campsite_format, owner.name.orEmpty())
        ImageOwnerKind.PROFILE ->
            stringResource(R.string.admin_image_profile_format, owner.name.orEmpty())
        else -> stringResource(R.string.admin_image_unused)
    }
    val uploader = uploaderLabel(image, owner)
    val thumbnail = state.urls[image.id]
    val rowDescription = "$title, $uploader"
    // Every row has a Remove button, so TalkBack names the image it removes.
    val removeLabel = stringResource(R.string.admin_image_remove_named, title)

    // The merged row reads as one entry for TalkBack, so the thumbnail's own
    // description doesn't repeat the title.
    Surface(Modifier.fillMaxWidth()
        .semantics(mergeDescendants = true) { contentDescription = rowDescription },
        shape = RoundedCornerShape(16.dp),
        color = CampSurfaceHigh, contentColor = CampOnSurface) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            ImageThumbnail(image.id, thumbnail)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium)
                Text(uploader, style = MaterialTheme.typography.bodySmall,
                    color = CampSecondaryText)
            }
            Spacer(Modifier.width(8.dp))
            if (state.removing == image.id) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                TextButton(onClick = onRemove, enabled = state.removing == null,
                    modifier = Modifier.semantics { contentDescription = removeLabel }) {
                    Text(stringResource(R.string.admin_image_remove))
                }
            }
        }
    }
}

/** Whose upload this image is, from its document's `ownerId` (US 03.06.01). */
@Composable
private fun uploaderLabel(image: Image, owner: ImageOwnerInfo?) =
    owner?.uploaderName?.takeIf { it.isNotBlank() }?.let {
        stringResource(R.string.admin_image_uploaded_by_format, it)
    } ?: stringResource(R.string.admin_image_uploader_unknown)

/** The image's preview, or a placeholder while it loads or when it has none. */
@Composable
private fun ImageThumbnail(imageId: String, url: String?) {
    Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp))
        .background(Mint), contentAlignment = Alignment.Center) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = stringResource(R.string.admin_image_thumbnail),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(Icons.Filled.Image, contentDescription = null, tint = CampSecondaryText)
        }
    }
}

/** Asks once more before the permanent removal (US 03.06.01). */
@Composable
private fun RemovalConfirmation(
    onRemovalConfirmed: () -> Unit,
    onRemovalDismissed: () -> Unit,
) {
    AlertDialog(onDismissRequest = onRemovalDismissed,
        title = { Text(stringResource(R.string.admin_image_remove_title)) },
        text = { Text(stringResource(R.string.admin_image_remove_body)) },
        confirmButton = {
            Button(onClick = onRemovalConfirmed) {
                Text(stringResource(R.string.admin_image_confirm_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onRemovalDismissed) {
                Text(stringResource(R.string.admin_image_keep))
            }
        })
}
