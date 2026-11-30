/*
 * Purpose: the owner's Messages list: every guest chat about the owner's
 * campsites, newest first, with the guest, campsite, stay, last message
 * and an unread badge. Tapping one opens the chat (US 02.12.01).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026. Sashreek Addanki
 * reviewed it.
 *
 * On November 30, 2026 it also helped Sashreek Addanki give each row its
 * campsite and stay on their own lines with icons, readable dates like
 * "Jul 14 – Jul 30, 2027", a larger avatar and more room. Sashreek Addanki
 * reviewed it.
 *
 * On November 30, 2026 it also helped Sashreek Addanki have TalkBack read
 * the back arrow as Back, since it returns to the owner home and not to
 * campsite search. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Event
import com.lambda.campsite.view.components.NoticeText
import java.util.Locale
import com.lambda.campsite.view.theme.CampPositive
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Email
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.Timestamp
import com.lambda.campsite.R
import com.lambda.campsite.controller.OwnerMessageThread
import com.lambda.campsite.controller.OwnerMessagesController
import com.lambda.campsite.controller.OwnerMessagesUiState
import com.lambda.campsite.view.components.initials
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.DeepGreen
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import com.lambda.campsite.view.theme.StatusBarIconStyle
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The owner's Messages list (US 02.12.01).
 *
 * @param controller watches the owner's chats and bookings.
 * @param onBack returns to Owner Home.
 * @param onOpenChat opens the chat for the booking with this ID.
 */
@Composable
fun OwnerMessagesScreen(controller: OwnerMessagesController, onBack: () -> Unit, onOpenChat: (String) -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    OwnerMessagesContent(state, onBack, onOpenChat, controller::onRetry)
}

/** The stateless list, so UI tests can render it without Firestore. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerMessagesContent(
    state: OwnerMessagesUiState,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    onRetry: () -> Unit,
) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = {
            Text(stringResource(R.string.owner_messages_title), modifier = Modifier.semantics { heading() })
        }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
            }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen,
            titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Mint, contentColor = CampOnSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            when {
                state.isLoading && state.threads.isEmpty() -> Box(Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center) { CircularProgressIndicator(color = ForestGreen) }
                state.loadFailed && state.threads.isEmpty() -> Column(Modifier.fillMaxSize().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                    Text(stringResource(R.string.owner_messages_load_failed),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) { Text(stringResource(R.string.owner_retry)) }
                }
                state.threads.isEmpty() -> EmptyMessages()
                else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.threads, key = { it.reservationId }) { thread ->
                        OwnerMessageRow(thread) { onOpenChat(thread.reservationId) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyMessages() {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Box(Modifier.size(64.dp).background(CampSurfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Email, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(32.dp))
        }
        Text(stringResource(R.string.owner_messages_empty_title), style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.owner_messages_empty_body), style = MaterialTheme.typography.bodyMedium,
            color = CampSecondaryText)
    }
}

@Composable
private fun OwnerMessageRow(thread: OwnerMessageThread, onClick: () -> Unit) {
    val unread = thread.unreadCount > 0
    val longDate = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault())
    val stay = stringResource(R.string.owner_messages_stay, thread.campsiteName,
        longDate.format(thread.checkIn), longDate.format(thread.checkOut))
    val sentAt = sentLabel(thread.lastMessageAt)
    val unreadLabel = if (unread) pluralStringResource(R.plurals.owner_messages_unread_badge,
        thread.unreadCount, thread.unreadCount) + "." else ""
    val description = stringResource(R.string.owner_messages_row_description, thread.guestName, stay,
        unreadLabel, sentAt, thread.lastMessage)

    // One TalkBack stop that reads the guest, stay, unread count and last message.
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(CampSurfaceHigh)
        .clickable(onClick = onClick).padding(16.dp)
        .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(48.dp).background(if (unread) CampPositive else Mint, CircleShape),
            contentAlignment = Alignment.Center) {
            Text(initials(thread.guestName), style = MaterialTheme.typography.titleMedium, color = DeepGreen)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(thread.guestName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (unread) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sentAt, style = MaterialTheme.typography.labelMedium,
                    color = if (unread) ForestGreen else CampSecondaryText)
            }
            MessageInfoLine(Icons.Outlined.Place, thread.campsiteName)
            MessageInfoLine(Icons.Outlined.Event, NoticeText.dateRange(thread.checkIn, thread.checkOut))
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(thread.lastMessage, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                    color = if (unread) CampOnSurface else CampSecondaryText,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (unread) {
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.size(22.dp).background(ForestGreen, CircleShape), contentAlignment = Alignment.Center) {
                        Text(thread.unreadCount.coerceAtMost(99).toString(), color = Color.White,
                            style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

/** A small icon and one line of text under the guest's name. */
@Composable
private fun MessageInfoLine(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, contentDescription = null, tint = CampSecondaryText, modifier = Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = CampSecondaryText,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The time for a message sent today, otherwise its date. */
private fun sentLabel(sentAt: Timestamp): String {
    val zone = ZoneId.systemDefault()
    val sent = sentAt.toDate().toInstant().atZone(zone)
    return if (sent.toLocalDate() == LocalDate.now(zone)) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(sent)
    } else {
        DateTimeFormatter.ofPattern("MMM d").format(sent)
    }
}
