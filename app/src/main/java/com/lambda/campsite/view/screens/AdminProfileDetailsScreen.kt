/*
 * Purpose: The admin's view of one profile's full details (US 03.05.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 details screen, following AdminCampsiteModerationScreen; human
 * review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki tidy the layout: a header card with the avatar, name, role chips
 * and status, one card for the details, "Not given." for a missing email,
 * outlined remove buttons, and the mint sheet filling the screen, on
 * November 29, 2026. Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki have TalkBack read the back arrow as Back, since it returns to
 * the admin list and not to campsite search, on November 30, 2026.
 * Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontStyle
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
                        stringResource(R.string.back_button))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen,
                titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Mint,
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
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { ProfileHeader(profile, state.photoUrl) }
        item {
            SectionTitle(stringResource(R.string.admin_profile_details_section))
            Spacer(Modifier.height(8.dp))
            DetailRows(profile)
        }
        if (!state.isCurrentUser && !profile.removed) {
            item {
                SectionTitle(stringResource(R.string.admin_profile_moderation_section))
                Spacer(Modifier.height(8.dp))
                ProfileModerationActions(state, onRemoveProfile, onBanOwner)
            }
        }
    }
}

/** The avatar, name, one chip per role and the status, in one card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileHeader(profile: Profile, photoUrl: String?) {
    val unnamed = profile.name.isBlank()
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = CampSurfaceHigh,
        contentColor = CampOnSurface) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // The avatar shows the person's initials until the photo's
            // address arrives, or when there's no photo.
            ProfileAvatar(name = profile.name, photoUrl = photoUrl, size = 72.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (unnamed) stringResource(R.string.admin_profile_no_name) else profile.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (unnamed) CampSecondaryText else CampOnSurface,
                    fontStyle = if (unnamed) FontStyle.Italic else FontStyle.Normal,
                    modifier = Modifier.semantics { heading() })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (profile.hasRole(Role.ENTRANT)) RoleChip(stringResource(R.string.role_entrant))
                    if (profile.hasRole(Role.OWNER)) RoleChip(stringResource(R.string.role_owner))
                    if (profile.hasRole(Role.ADMIN)) RoleChip(stringResource(R.string.role_admin))
                }
                StatusLine(profile)
            }
        }
    }
}

@Composable
private fun RoleChip(label: String) {
    Surface(shape = RoundedCornerShape(8.dp), color = Mint, contentColor = ForestGreen) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = ForestGreen,
        modifier = Modifier.semantics { heading() })
}

@Composable
private fun ProfileModerationActions(state: AdminProfileDetailsUiState,
    onRemoveProfile: () -> Unit, onBanOwner: () -> Unit) {
    val profile = state.profile ?: return
    val error = MaterialTheme.colorScheme.error
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.completedAction == AdminProfileAction.BAN_OWNER) {
            Text(stringResource(R.string.admin_profile_owner_removed),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (profile.hasRole(Role.OWNER) && !profile.ownerBanned) {
            OutlinedButton(onClick = onBanOwner, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                border = BorderStroke(1.dp, error), colors = ButtonDefaults.outlinedButtonColors(contentColor = error)) {
                Text(stringResource(R.string.admin_profile_remove_owner))
            }
        }
        OutlinedButton(onClick = onRemoveProfile, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            border = BorderStroke(1.dp, error), colors = ButtonDefaults.outlinedButtonColors(contentColor = error)) {
            Text(stringResource(R.string.admin_profile_remove_profile))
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

/** Contact details and settings in one card, a divider between rows. */
@Composable
private fun DetailRows(profile: Profile) {
    val rows = listOf(
        stringResource(R.string.admin_profile_details_email) to
            profile.email.ifBlank { stringResource(R.string.admin_profile_details_no_email) },
        stringResource(R.string.admin_profile_details_phone) to
            (profile.phone?.takeIf { it.isNotBlank() } ?: stringResource(R.string.admin_profile_details_no_phone)),
        stringResource(R.string.admin_profile_details_notifications) to stringResource(
            if (profile.notificationsOn) R.string.admin_profile_details_notifications_on
            else R.string.admin_profile_details_notifications_off),
        stringResource(R.string.admin_profile_details_policy) to (profile.policyVersionAgreed?.let {
            stringResource(R.string.admin_profile_details_policy_format, it)
        } ?: stringResource(R.string.admin_profile_details_policy_none)),
    )
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = CampSurfaceHigh,
        contentColor = CampOnSurface) {
        Column {
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Mint)
                DetailRow(label, value)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    // Read as one stop: "Email, not given."
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
        .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge,
            color = CampSecondaryText, modifier = Modifier.weight(0.38f))
        Text(value, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.62f))
    }
}
