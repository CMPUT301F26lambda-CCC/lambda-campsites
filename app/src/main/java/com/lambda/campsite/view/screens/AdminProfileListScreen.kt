/*
 * Purpose: The admin's list of every profile, with each person's name and
 * roles, leading to their full details (US 03.05.01).
 * Outstanding issues: Removing or banning a profile from this screen comes
 * with Flow 25 (#42, #47); this flow only browses.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 list screen, following AdminCampsiteListScreen; human review
 * is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki show "No name given" for a profile without a name, on November 29,
 * 2026. Sashreek Addanki reviewed it.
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminProfileListController
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.view.components.ProfileAvatar
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import com.lambda.campsite.view.theme.StatusBarIconStyle

/**
 * The admin profiles tab (US 03.05.01). Every profile, with the person's name
 * and roles, opens their full details.
 *
 * @param controller the list controller watching every profile.
 * @param onProfileClick opens the profile's details screen.
 */
@Composable
fun AdminProfileListScreen(
    controller: AdminProfileListController,
    onProfileClick: (Profile) -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminProfileListContent(state.profiles, state.isLoading, state.loadFailed,
        onProfileClick = onProfileClick, onRetry = controller::onRetry)
}

/** The stateless list content, so UI tests can render it without Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminProfileListContent(
    profiles: List<Profile>,
    isLoading: Boolean,
    loadFailed: Boolean,
    onProfileClick: (Profile) -> Unit,
    onRetry: () -> Unit,
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = {
            Text(stringResource(R.string.admin_profile_list_title),
                modifier = Modifier.semantics { heading() })
        }, colors = TopAppBarDefaults.topAppBarColors(
            containerColor = ForestGreen, titleContentColor = Color.White))
    }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Mint)) {
            when {
                isLoading && profiles.isEmpty() -> Box(Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ForestGreen)
                }
                loadFailed && profiles.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    Text(stringResource(R.string.admin_profile_list_load_failed),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) {
                        Text(stringResource(R.string.owner_retry))
                    }
                }
                profiles.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp),
                    contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.admin_profile_list_empty),
                        style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                }
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(profiles, key = { it.deviceId }) { profile ->
                        AdminProfileListRow(profile) { onProfileClick(profile) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminProfileListRow(profile: Profile, onClick: () -> Unit) {
    val subtitle = rolesLabel(profile)
    val unnamed = profile.name.isBlank()
    val name = if (unnamed) stringResource(R.string.admin_profile_no_name) else profile.name
    val rowDescription = "$name, $subtitle"

    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(CampSurfaceHigh).clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .semantics(mergeDescendants = true) { contentDescription = rowDescription },
        verticalAlignment = Alignment.CenterVertically) {
        // The list doesn't fetch photo addresses, so the avatar shows initials.
        ProfileAvatar(name = profile.name, photoUrl = null, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium,
                color = if (unnamed) CampSecondaryText else CampOnSurface,
                fontStyle = if (unnamed) FontStyle.Italic else FontStyle.Normal)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CampSecondaryText)
        }
        Spacer(Modifier.width(8.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
            tint = CampSecondaryText)
    }
}

/** The profile's roles as one label, like "Entrant · Owner" (US 03.05.01). */
@Composable
internal fun rolesLabel(profile: Profile): String {
    val labels = buildList {
        if (profile.hasRole(Role.ENTRANT)) add(stringResource(R.string.role_entrant))
        if (profile.hasRole(Role.OWNER)) add(stringResource(R.string.role_owner))
        if (profile.hasRole(Role.ADMIN)) add(stringResource(R.string.role_admin))
    }
    return labels.joinToString(" · ")
}
