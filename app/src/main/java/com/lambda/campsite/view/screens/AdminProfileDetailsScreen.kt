/*
 * Purpose: The admin's view of one profile's full details (US 03.05.01).
 * Outstanding issues: Removing or banning this profile comes with Flow 25
 * (#42, #47); this flow only browses.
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminProfileDetailsController
import com.lambda.campsite.controller.AdminProfileDetailsUiState
import com.lambda.campsite.model.Profile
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
 */
@Composable
fun AdminProfileDetailsScreen(
    controller: AdminProfileDetailsController,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminProfileDetailsContent(state,
        onRetry = controller::onRetry, onBack = onBack)
}

/** The stateless details content, so UI tests can render it without Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminProfileDetailsContent(
    state: AdminProfileDetailsUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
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
                else -> ProfileDetails(state.profile, state.photoUrl)
            }
        }
    }
}

@Composable
private fun ProfileDetails(profile: Profile, photoUrl: String?) {
    LazyColumn(Modifier.fillMaxWidth()) {
        item {
            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // The avatar shows the person's initials until the photo's
                // address arrives, or when there's no photo.
                ProfileAvatar(
                    name = profile.name,
                    photoUrl = photoUrl,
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
    }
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
