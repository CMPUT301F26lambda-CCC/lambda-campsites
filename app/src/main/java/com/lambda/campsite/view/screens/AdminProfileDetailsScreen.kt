/*
 * Purpose: The admin's view of one profile's full details (US 03.05.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 details screen, following AdminCampsiteModerationScreen; human
 * review is pending.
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminProfileDetailsController
import com.lambda.campsite.controller.AdminProfileAction
import com.lambda.campsite.controller.AdminProfileDetailsUiState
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
 * One profile's details screen (US 03.05.01). The admin sees the person's
 * name, contact details, roles and status, kept current with Firestore.
 *
 * @param controller the details controller for this profile.
 * @param onBack returns to the admin's profile list.
 * @param onProfileRemoved returns to the list and reports a successful removal.
 */
@Composable
fun AdminProfileDetailsScreen(
    controller: AdminProfileDetailsController,
    onBack: () -> Unit,
    onProfileRemoved: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.completedAction) {
        if (state.completedAction == AdminProfileAction.REMOVE_PROFILE) onProfileRemoved()
    }
    AdminProfileDetailsContent(state,
        onRetry = controller::onRetry, onBack = onBack,
        onRemoveProfile = controller::onRemoveProfileRequested,
        onBanOwner = controller::onBanOwnerRequested,
        onActionConfirmed = controller::onActionConfirmed,
        onActionDismissed = controller::onActionDismissed)
}

/** The stateless details content, so UI tests can render it without Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminProfileDetailsContent(
    state: AdminProfileDetailsUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onRemoveProfile: () -> Unit = {},
    onBanOwner: () -> Unit = {},
    onActionConfirmed: () -> Unit = {},
    onActionDismissed: () -> Unit = {},
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.admin_profile_details_title)) },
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
                state.isLoading -> Box(Modifier.fillMaxWidth().padding(48.dp),
                    contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.loadFailed -> Column(Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.admin_profile_details_load_failed),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) { Text(stringResource(R.string.owner_retry)) }
                }
                state.profile == null -> Text(
                    stringResource(R.string.admin_profile_details_no_such_profile),
                    Modifier.padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium)
                else -> ProfileDetails(state, onRemoveProfile, onBanOwner)
            }
        }
    }
    if (state.pendingAction != null && state.profile != null) {
        ProfileActionConfirmation(state, onActionConfirmed, onActionDismissed)
    }
}

@Composable
private fun ProfileDetails(state: AdminProfileDetailsUiState,
    onRemoveProfile: () -> Unit, onBanOwner: () -> Unit) {
    val profile = state.profile ?: return
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // The avatar shows the person's initials until the photo's
                // address arrives, or when there's no photo.
                ProfileAvatar(
                    name = profile.name,
                    photoUrl = state.photoUrl,
                    size = 72.dp,
                )
                Text(profile.name, style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() })
                Text(rolesLabel(profile), style = MaterialTheme.typography.bodyMedium,
                    color = CampSecondaryText)
                StatusLine(profile)
            }
        }
        item {
            DetailRows(profile)
        }
        if (!state.isCurrentUser && !profile.removed) {
            item { ProfileModerationActions(state, onRemoveProfile, onBanOwner) }
        }
    }
}

@Composable
private fun ProfileModerationActions(state: AdminProfileDetailsUiState,
    onRemoveProfile: () -> Unit, onBanOwner: () -> Unit) {
    val profile = state.profile ?: return
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.completedAction == AdminProfileAction.BAN_OWNER) {
            Text(stringResource(R.string.admin_profile_owner_removed),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (profile.hasRole(Role.OWNER) && !profile.ownerBanned) {
            TextButton(onClick = onBanOwner, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Text(stringResource(R.string.admin_profile_remove_owner),
                    color = MaterialTheme.colorScheme.error)
            }
        }
        TextButton(onClick = onRemoveProfile, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(stringResource(R.string.admin_profile_remove_profile),
                color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun ProfileActionConfirmation(state: AdminProfileDetailsUiState,
    onConfirmed: () -> Unit, onDismissed: () -> Unit) {
    val profile = state.profile ?: return
    val removingProfile = state.pendingAction == AdminProfileAction.REMOVE_PROFILE
    val name = profile.name.ifBlank { stringResource(R.string.admin_profile_unnamed) }
    AlertDialog(onDismissRequest = { if (!state.isSaving) onDismissed() },
        title = { Text(stringResource(if (removingProfile) R.string.admin_profile_remove_title
            else R.string.admin_profile_ban_title, name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(if (removingProfile) R.string.admin_profile_remove_body
                    else R.string.admin_profile_ban_body))
                if (state.activeCampsiteCount > 0) {
                    Text(pluralStringResource(R.plurals.admin_profile_active_campsites,
                        state.activeCampsiteCount, state.activeCampsiteCount),
                        color = MaterialTheme.colorScheme.error)
                }
                if (state.actionFailed) Text(stringResource(R.string.admin_profile_action_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            }
        },
        confirmButton = {
            Button(onClick = onConfirmed, enabled = !state.isSaving) {
                if (state.isSaving) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.admin_profile_confirm_remove))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissed, enabled = !state.isSaving) {
                Text(stringResource(R.string.admin_profile_cancel))
            }
        })
}

/** The photo goes above the name when its address has been found. */
@Composable
private fun StatusLine(profile: Profile) {
    val status = when {
        profile.removed -> stringResource(R.string.admin_profile_details_status_removed)
        else -> stringResource(R.string.admin_profile_details_status_active)
    }
    val banned = stringResource(R.string.admin_profile_details_owner_banned)
    val label = if (profile.ownerBanned) "$status · $banned" else status
    Text(label, style = MaterialTheme.typography.bodyMedium,
        color = if (profile.removed || profile.ownerBanned) MaterialTheme.colorScheme.error
        else CampSecondaryText)
}

@Composable
private fun DetailRows(profile: Profile) {
    Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DetailRow(stringResource(R.string.admin_profile_details_email), profile.email)
        DetailRow(stringResource(R.string.admin_profile_details_phone),
            profile.phone ?: stringResource(R.string.admin_profile_details_no_phone))
        DetailRow(
            stringResource(R.string.admin_profile_details_notifications),
            stringResource(if (profile.notificationsOn)
                R.string.admin_profile_details_notifications_on
            else R.string.admin_profile_details_notifications_off),
        )
        DetailRow(
            stringResource(R.string.admin_profile_details_policy),
            profile.policyVersionAgreed?.let {
                stringResource(R.string.admin_profile_details_policy_format, it)
            } ?: stringResource(R.string.admin_profile_details_policy_none),
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        color = CampSurfaceHigh, contentColor = CampOnSurface) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge,
                color = CampSecondaryText, modifier = Modifier.weight(0.4f))
            Text(value, style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(0.6f))
        }
    }
}
