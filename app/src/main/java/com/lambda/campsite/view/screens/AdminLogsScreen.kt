/*
 * Purpose: the admin's Logs tab (US 03.08.01, Flow 26), matching the Figma
 * mockup. It has its own header ("Logs", an Admin badge and the admin's
 * initials, which open their profile), a Notifications / Messages toggle, a
 * search by recipient, and the live list of every notification, newest
 * first. Each entry shows what it's about, when it was sent, the recipient
 * and the message.
 * Feature owner: Harmanjoth Kaur. Last updated: 2026-11-29.
 * Outstanding issues: the recipient is shown by ID until profiles can be
 * read (Flow 24). The Messages side waits for messaging (Flow 20, US 03.12.01).
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur build this screen from the Figma mockup, with
 * the Compose layout and the KDoc. Harmanjoth Kaur reviewed and committed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminNotificationLogController
import com.lambda.campsite.controller.AdminNotificationLogUiState
import com.lambda.campsite.model.Notification
import com.lambda.campsite.model.NotificationType
import com.lambda.campsite.view.components.initials
import com.lambda.campsite.view.theme.CampField
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampOutline
import com.lambda.campsite.view.theme.CampPositive
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceContainer
import com.lambda.campsite.view.theme.DeepGreen
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.InboxWinIconSurface
import com.lambda.campsite.view.theme.Mint
import com.lambda.campsite.view.theme.SelectedMint
import com.lambda.campsite.view.theme.StatusBarIconStyle
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Which log the Logs tab shows (US 03.08.01, 03.12.01). */
enum class AdminLogKind { NOTIFICATIONS, MESSAGES }

/**
 * The admin's Logs tab, connected to [controller] (US 03.08.01).
 *
 * @param adminName the admin's name, for the initials in the header.
 * @param onOpenProfile called when the admin taps their initials.
 * @param controller the notification log. Created with its Factory by default.
 */
@Composable
fun AdminLogsTab(
    adminName: String,
    onOpenProfile: () -> Unit,
    controller: AdminNotificationLogController = viewModel(factory = AdminNotificationLogController.Factory),
) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminLogsContent(
        adminName = adminName,
        state = state,
        onOpenProfile = onOpenProfile,
        onQueryChanged = controller::onQueryChanged,
        onSearch = controller::onSearch,
        onClearSearch = controller::onClearSearch,
        onRetry = controller::onRetry,
    )
}

/**
 * The Logs tab's layout, from the Figma mockup (US 03.08.01). It only shows
 * [state] and reports taps, so it can be tested without a controller.
 *
 * @param adminName the admin's name, for the initials in the header.
 * @param state the notifications to show and the search.
 * @param onOpenProfile called when the admin taps their initials.
 * @param onQueryChanged called as the admin types in the search box.
 * @param onSearch called when the admin presses search.
 * @param onClearSearch called when the admin clears the search.
 * @param onRetry called when the admin retries after a failed load.
 */
@Composable
fun AdminLogsContent(
    adminName: String,
    state: AdminNotificationLogUiState,
    onOpenProfile: () -> Unit,
    onQueryChanged: (String) -> Unit,
    onSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onRetry: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(AdminLogKind.NOTIFICATIONS) }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit: () -> Unit = {
        onSearch()
        keyboard?.hide()
    }
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = { AdminLogsHeader(adminName, onOpenProfile) }) { padding ->
        Surface(
            modifier = Modifier.fillMaxSize().padding(padding),
            color = Mint,
            contentColor = CampOnSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { AdminLogToggle(kind, onSelected = { kind = it }) }
                if (kind == AdminLogKind.MESSAGES) {
                    item {
                        Text(
                            text = stringResource(R.string.admin_logs_messages_coming),
                            style = MaterialTheme.typography.bodyMedium,
                            color = CampSecondaryText,
                        )
                    }
                } else {
                    item { AdminLogSearch(state.query, onQueryChanged, onSubmit = submit, onClear = onClearSearch) }
                    when {
                        state.isLoading -> item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = ForestGreen, modifier = Modifier.size(24.dp))
                                Text(stringResource(R.string.admin_logs_loading))
                            }
                        }
                        state.loadFailed -> item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.admin_logs_load_failed),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                                Button(onClick = onRetry) { Text(stringResource(R.string.admin_logs_retry)) }
                            }
                        }
                        state.notifications.isEmpty() && state.submittedQuery.isNotBlank() -> item {
                            AdminLogNoMatch(state.submittedQuery, onClearSearch)
                        }
                        state.notifications.isEmpty() -> item {
                            Text(stringResource(R.string.admin_logs_empty), color = CampSecondaryText)
                        }
                        else -> {
                            item {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.admin_logs_notification_count,
                                        state.notifications.size,
                                        state.notifications.size,
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CampSecondaryText,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                            items(state.notifications, key = { it.id }) { AdminNotificationRow(it) }
                            item {
                                Text(
                                    text = stringResource(R.string.admin_logs_live),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CampSecondaryText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminLogsHeader(adminName: String, onOpenProfile: () -> Unit) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.admin_logs_title), modifier = Modifier.semantics { heading() })
                Surface(color = InboxWinIconSurface, contentColor = DeepGreen, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = stringResource(R.string.role_admin),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        },
        actions = {
            // The admin tabs have no Profile tab, so the initials open the profile.
            val description = stringResource(R.string.open_profile)
            IconButton(onClick = onOpenProfile, modifier = Modifier.semantics { contentDescription = description }) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape).background(Mint),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(initials(adminName), style = MaterialTheme.typography.labelLarge, color = DeepGreen)
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen, titleContentColor = Color.White),
    )
}

@Composable
private fun AdminLogToggle(selected: AdminLogKind, onSelected: (AdminLogKind) -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier.fillMaxWidth().height(40.dp).clip(shape).border(1.dp, CampOutline, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdminLogKind.entries.forEachIndexed { index, kind ->
            if (index > 0) Spacer(Modifier.width(1.dp).fillMaxHeight().background(CampOutline))
            val isSelected = kind == selected
            Row(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .background(if (isSelected) SelectedMint else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.Tab) { onSelected(kind) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSelected) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(
                        if (kind == AdminLogKind.NOTIFICATIONS) R.string.admin_logs_notifications
                        else R.string.admin_logs_messages,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun AdminLogSearch(query: String, onQueryChanged: (String) -> Unit, onSubmit: () -> Unit, onClear: () -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        label = { Text(stringResource(R.string.admin_logs_search_label)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = CampSecondaryText) },
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (query.isNotEmpty()) IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, stringResource(R.string.admin_logs_clear_search_text))
                }
                FilledIconButton(onClick = onSubmit, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.admin_logs_search_action))
                }
            }
        },
        shape = RoundedCornerShape(28.dp),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = CampField,
            focusedContainerColor = CampField,
            unfocusedBorderColor = CampOutline,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AdminNotificationRow(notification: Notification) {
    // Read as one item by TalkBack: type and time, recipient, then the message.
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = if (notification.type == NotificationType.WIN) InboxWinIconSurface else CampSurfaceContainer,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(typeIcon(notification.type), contentDescription = null, tint = DeepGreen, modifier = Modifier.size(20.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(
                    R.string.admin_logs_type_and_time,
                    stringResource(typeLabel(notification.type)),
                    sentAtText(notification.sentAt),
                ),
                style = MaterialTheme.typography.labelSmall,
                color = CampSecondaryText,
            )
            // Until profiles can be read (Flow 24), the recipient is their ID.
            Text(notification.recipientId, style = MaterialTheme.typography.titleMedium, color = CampOnSurface)
            Text(notification.body, style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
        }
    }
}

@Composable
private fun AdminLogNoMatch(query: String, onClearSearch: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(color = CampPositive, shape = CircleShape, modifier = Modifier.size(64.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(28.dp))
            }
        }
        Text(
            text = stringResource(R.string.admin_logs_no_match_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            text = stringResource(R.string.admin_logs_no_match_body, query),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onClearSearch) { Text(stringResource(R.string.admin_logs_clear_search), color = DeepGreen) }
    }
}

private fun typeIcon(type: NotificationType): ImageVector = when (type) {
    NotificationType.WIN -> Icons.Default.Star
    NotificationType.LOSE -> Icons.Default.Info
    NotificationType.RESERVATION_CONFIRMED -> Icons.Default.CheckCircle
    NotificationType.RESERVATION_REJECTED -> Icons.Default.Close
    NotificationType.CAMPSITE_REMOVED -> Icons.Default.Delete
    NotificationType.WAITING_LIST_MESSAGE -> Icons.Default.Notifications
}

private fun typeLabel(type: NotificationType): Int = when (type) {
    NotificationType.WIN -> R.string.admin_logs_type_win
    NotificationType.LOSE -> R.string.admin_logs_type_lose
    NotificationType.RESERVATION_CONFIRMED -> R.string.admin_logs_type_confirmed
    NotificationType.RESERVATION_REJECTED -> R.string.admin_logs_type_rejected
    NotificationType.CAMPSITE_REMOVED -> R.string.admin_logs_type_removed
    NotificationType.WAITING_LIST_MESSAGE -> R.string.admin_logs_type_waiting_list
}

// Like "Oct 19, 2026, 9:00 AM", in the phone's time zone.
private fun sentAtText(sentAt: Timestamp): String =
    DateTimeFormatter.ofPattern("MMM d, yyyy, h:mm a", Locale.getDefault())
        .format(sentAt.toDate().toInstant().atZone(ZoneId.systemDefault()))