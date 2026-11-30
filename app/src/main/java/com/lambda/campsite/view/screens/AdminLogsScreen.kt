/*
 * Purpose: the admin's Logs tab (US 03.08.01, 03.12.01, Flow 26). It has its
 * own header ("Logs", an Admin badge and the admin's initials, which open
 * their profile) and a Notifications / Messages toggle.
 * - Notifications: a search by recipient and the live list of every
 *   notification, newest first. Each entry shows what it's about, when it
 *   was sent, the recipient and the message.
 * - Messages: a search by sender or recipient and the live list of every
 *   message owners and entrants sent each other, newest first. Each entry
 *   shows when it was sent, who sent it to whom, and the message. It uses
 *   AdminMessageLogController.
 * Outstanding issues: none known.
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur build this screen from the Figma mockup, with
 * the Compose layout and the KDoc. Harmanjoth Kaur reviewed and committed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki turn each log entry into a card on November 30, 2026: a type chip
 * and time on top, the people, and the message with readable dates and no
 * reservation ID, three lines until tapped. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import com.lambda.campsite.view.theme.CampSurfaceHigh
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextOverflow
import com.lambda.campsite.view.components.NoticeText
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Email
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
import com.lambda.campsite.controller.AdminMessageLogController
import com.lambda.campsite.controller.AdminMessageLogRow
import com.lambda.campsite.controller.AdminMessageLogUiState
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
 * The admin's Logs tab, connected to [controller] and [messageController]
 * (US 03.08.01, 03.12.01).
 *
 * @param adminName the admin's name, for the initials in the header.
 * @param onOpenProfile called when the admin taps their initials.
 * @param controller the notification log. Created with its Factory by default.
 * @param messageController the message log. Created with its Factory by default.
 */
@Composable
fun AdminLogsTab(
    adminName: String,
    onOpenProfile: () -> Unit,
    controller: AdminNotificationLogController = viewModel(factory = AdminNotificationLogController.Factory),
    messageController: AdminMessageLogController = viewModel(factory = AdminMessageLogController.Factory),
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val messages by messageController.state.collectAsStateWithLifecycle()
    AdminLogsContent(
        adminName = adminName,
        state = state,
        onOpenProfile = onOpenProfile,
        onQueryChanged = controller::onQueryChanged,
        onSearch = controller::onSearch,
        onClearSearch = controller::onClearSearch,
        onRetry = controller::onRetry,
        messages = messages,
        onMessageQueryChanged = messageController::onQueryChanged,
        onMessageSearch = messageController::onSearch,
        onClearMessageSearch = messageController::onClearSearch,
        onRetryMessages = messageController::onRetry,
    )
}

/**
 * The Logs tab's layout, from the Figma mockup (US 03.08.01, 03.12.01). It
 * only shows [state] and [messages] and reports taps, so it can be tested
 * without a controller.
 *
 * @param adminName the admin's name, for the initials in the header.
 * @param state the notifications to show and the search.
 * @param onOpenProfile called when the admin taps their initials.
 * @param onQueryChanged called as the admin types in the search box.
 * @param onSearch called when the admin presses search.
 * @param onClearSearch called when the admin clears the search.
 * @param onRetry called when the admin retries after a failed load.
 * @param messages the messages to show and their search (US 03.12.01).
 * @param onMessageQueryChanged called as the admin types in the message search box.
 * @param onMessageSearch called when the admin presses search on the message log.
 * @param onClearMessageSearch called when the admin clears the message search.
 * @param onRetryMessages called when the admin retries after the messages failed to load.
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
    messages: AdminMessageLogUiState = AdminMessageLogUiState(),
    onMessageQueryChanged: (String) -> Unit = {},
    onMessageSearch: () -> Unit = {},
    onClearMessageSearch: () -> Unit = {},
    onRetryMessages: () -> Unit = {},
) {
    var kind by rememberSaveable { mutableStateOf(AdminLogKind.NOTIFICATIONS) }
    val keyboard = LocalSoftwareKeyboardController.current
    val submit: () -> Unit = {
        onSearch()
        keyboard?.hide()
    }
    val submitMessages: () -> Unit = {
        onMessageSearch()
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
                        AdminLogSearch(
                            messages.query, onMessageQueryChanged, onSubmit = submitMessages,
                            onClear = onClearMessageSearch, label = R.string.admin_logs_message_search_label,
                        )
                    }
                    when {
                        messages.isLoading -> item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = ForestGreen, modifier = Modifier.size(24.dp))
                                Text(stringResource(R.string.admin_logs_messages_loading))
                            }
                        }
                        messages.loadFailed -> item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.admin_logs_messages_load_failed),
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                                Button(onClick = onRetryMessages) { Text(stringResource(R.string.admin_logs_retry)) }
                            }
                        }
                        messages.rows.isEmpty() && messages.submittedQuery.isNotBlank() -> item {
                            AdminLogNoMatch(
                                title = stringResource(R.string.admin_logs_messages_no_match_title),
                                body = stringResource(R.string.admin_logs_messages_no_match_body, messages.submittedQuery),
                                onClearSearch = onClearMessageSearch,
                            )
                        }
                        messages.rows.isEmpty() -> item {
                            Text(stringResource(R.string.admin_logs_messages_empty), color = CampSecondaryText)
                        }
                        else -> {
                            item {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.admin_logs_message_count,
                                        messages.rows.size,
                                        messages.rows.size,
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CampSecondaryText,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                            items(messages.rows, key = { it.id }) { AdminMessageRow(it) }
                            item {
                                Text(
                                    text = stringResource(R.string.admin_logs_messages_live),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CampSecondaryText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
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
                            AdminLogNoMatch(
                                title = stringResource(R.string.admin_logs_no_match_title),
                                body = stringResource(R.string.admin_logs_no_match_body, state.submittedQuery),
                                onClearSearch = onClearSearch,
                            )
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
                            items(state.notifications, key = { it.id }) {
                                // A deleted profile, or one with no name yet, shows its ID.
                                val name = state.names[it.recipientId]?.takeIf { name -> name.isNotBlank() } ?: it.recipientId
                                AdminNotificationRow(it, name)
                            }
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
private fun AdminLogSearch(
    query: String,
    onQueryChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    label: Int = R.string.admin_logs_search_label,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        label = { Text(stringResource(label)) },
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
private fun AdminNotificationRow(notification: Notification, recipientName: String) {
    AdminLogCard(
        icon = typeIcon(notification.type),
        iconSurface = if (notification.type == NotificationType.WIN) InboxWinIconSurface else CampSurfaceContainer,
        type = stringResource(typeLabel(notification.type)),
        sentAt = notification.sentAt,
        people = { Text(recipientName, style = MaterialTheme.typography.titleMedium, color = CampOnSurface) },
        message = NoticeText.readable(notification.body),
    )
}

@Composable
private fun AdminMessageRow(row: AdminMessageLogRow) {
    AdminLogCard(
        icon = Icons.Default.Email,
        iconSurface = CampSurfaceContainer,
        type = stringResource(R.string.admin_logs_type_message),
        sentAt = row.sentAt,
        people = {
            // Read as "sender to recipient", like the line it replaces.
            val spoken = stringResource(R.string.admin_logs_sender_to_recipient, row.senderName, row.recipientName)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = spoken }) {
                Text(row.senderName, style = MaterialTheme.typography.titleMedium, color = CampOnSurface)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = CampSecondaryText,
                    modifier = Modifier.size(16.dp))
                Text(row.recipientName, style = MaterialTheme.typography.titleMedium, color = CampOnSurface)
            }
        },
        message = row.text,
    )
}

/**
 * One log entry as a card: a type chip and the time on top, then who it's
 * for, then the message. A long message shows three lines until it's
 * tapped. TalkBack reads the card as one item.
 */
@Composable
private fun AdminLogCard(
    icon: ImageVector,
    iconSurface: Color,
    type: String,
    sentAt: Timestamp,
    people: @Composable () -> Unit,
    message: String,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CampSurfaceHigh,
        contentColor = CampOnSurface,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .clickable { expanded = !expanded }.semantics(mergeDescendants = true) {},
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(shape = CircleShape, color = iconSurface, modifier = Modifier.size(32.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = DeepGreen, modifier = Modifier.size(18.dp))
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = Mint) {
                    Text(type, style = MaterialTheme.typography.labelMedium, color = DeepGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(sentAtText(sentAt), style = MaterialTheme.typography.labelSmall, color = CampSecondaryText)
            }
            people()
            Text(message, style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun AdminLogNoMatch(title: String, body: String, onClearSearch: () -> Unit) {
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
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Text(
            text = body,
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
