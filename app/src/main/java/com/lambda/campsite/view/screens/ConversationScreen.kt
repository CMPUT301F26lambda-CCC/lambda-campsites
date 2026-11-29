/*
 * Purpose: Shows live owner and entrant messages about one reservation for Flow 20.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.ConversationController
import com.lambda.campsite.controller.ConversationUiState
import com.lambda.campsite.model.Message
import com.lambda.campsite.model.Reservation
import com.lambda.campsite.view.theme.Flow11Colors
import com.lambda.campsite.view.theme.StatusBarIconStyle
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Live chat for the owner and entrant of [reservation]. */
@Composable
fun ConversationScreen(
    reservation: Reservation,
    currentUserId: String,
    ownerName: String,
    controller: ConversationController,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    ConversationContent(reservation, currentUserId, ownerName, state, onBack,
        controller::onDraftChanged, controller::onSend, controller::onLoadOlder, controller::onRetry)
}

/** Shows a back or retry action when the reservation itself cannot be loaded. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationRouteState(isLoading: Boolean, loadFailed: Boolean,
    onRetry: () -> Unit, onBack: () -> Unit) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = Flow11Colors.header, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.flow20_title)) },
            navigationIcon = { IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
            } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Flow11Colors.header,
                titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Flow11Colors.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                if (isLoading) CircularProgressIndicator(color = Flow11Colors.header)
                else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(if (loadFailed) R.string.flow20_load_failed
                        else R.string.flow10_reservation_unavailable))
                    Button(onClick = if (loadFailed) onRetry else onBack) {
                        Text(stringResource(if (loadFailed) R.string.retry_button else R.string.back_button))
                    }
                }
            }
        }
    }
}

/** Figma conversation layout shared by the two reservation roles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationContent(
    reservation: Reservation,
    currentUserId: String,
    ownerName: String,
    state: ConversationUiState,
    onBack: () -> Unit,
    onDraftChanged: (String) -> Unit,
    onSend: () -> Unit,
    onLoadOlder: () -> Unit,
    onRetry: () -> Unit,
) {
    val isOwner = currentUserId == reservation.ownerId
    val otherName = if (isOwner) reservation.guestName else ownerName
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.lastOrNull()?.id, state.sendFailed) {
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = Flow11Colors.header, topBar = {
        TopAppBar(
            title = { Text(otherName, modifier = Modifier.semantics { heading() }) },
            navigationIcon = { IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
            } },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Flow11Colors.header,
                titleContentColor = Color.White,
                navigationIconContentColor = Color.White,
            ),
        )
    }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding).imePadding(), color = Flow11Colors.surface,
            contentColor = Flow11Colors.text,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(if (isOwner) stringResource(R.string.flow20_owner_context,
                        reservation.campsiteName, reservation.number)
                    else stringResource(R.string.flow20_entrant_context, reservation.campsiteName),
                        style = MaterialTheme.typography.bodyMedium, color = Flow11Colors.secondaryText)
                    Text(stringResource(R.string.flow20_private),
                        style = MaterialTheme.typography.labelSmall, color = Flow11Colors.secondaryText)
                    HorizontalDivider(color = Flow11Colors.outline)
                }
                when {
                    state.isLoading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Flow11Colors.header)
                    }
                    state.loadFailed -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                        contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.flow20_load_failed),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            Button(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
                        }
                    }
                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (state.hasOlder) item(key = "older") {
                            TextButton(onClick = onLoadOlder, enabled = !state.isLoadingOlder,
                                modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.flow20_older_messages))
                            }
                        }
                        if (state.olderLoadFailed) item(key = "older-error") {
                            TextButton(onClick = onLoadOlder, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.flow20_older_failed))
                            }
                        }
                        if (state.messages.isEmpty()) item(key = "empty") {
                            Text(stringResource(R.string.flow20_empty), color = Flow11Colors.secondaryText)
                        }
                        items(state.messages, key = { it.id }) { message ->
                            MessageBubble(message, currentUserId, reservation.ownerId,
                                reservation.guestName, ownerName)
                        }
                        if (state.sendFailed) item(key = "send-error") {
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                                Surface(modifier = Modifier.fillMaxWidth(0.78f).widthIn(max = 286.dp),
                                    color = Flow11Colors.header, shape = RoundedCornerShape(16.dp)) {
                                    Text(state.draft.trim(), modifier = Modifier.padding(14.dp),
                                        style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                }
                                TextButton(onClick = onSend) {
                                    Text(stringResource(R.string.flow20_send_failed),
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                                }
                            }
                        }
                    }
                }
                if (!state.isLoading && !state.loadFailed) {
                    MessageComposer(state, onDraftChanged, onSend)
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(message: Message, currentUserId: String, ownerId: String,
    guestName: String, ownerName: String) {
    val mine = message.senderId == currentUserId
    val sender = if (message.senderId == ownerId) ownerName else guestName
    val time = if (message.sentAt.seconds == 0L) stringResource(R.string.flow20_sending_time)
    else message.sentAt.toDate().toInstant().atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d, yyyy · h:mm a", Locale.getDefault()))
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(sender, style = MaterialTheme.typography.labelSmall, color = Flow11Colors.secondaryText)
        Surface(modifier = Modifier.fillMaxWidth(0.78f).widthIn(max = 286.dp),
            color = if (mine) Flow11Colors.header else Flow11Colors.card,
            shape = RoundedCornerShape(16.dp)) {
            Text(message.text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (mine) Color.White else Flow11Colors.text)
        }
        Text(time, style = MaterialTheme.typography.labelSmall, color = Flow11Colors.secondaryText)
    }
}

@Composable
private fun MessageComposer(state: ConversationUiState, onDraftChanged: (String) -> Unit, onSend: () -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val hint = stringResource(R.string.flow20_write_message)
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp)
        .background(Flow11Colors.card, CircleShape).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = state.draft,
            onValueChange = onDraftChanged,
            enabled = !state.isSending,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp)
                .semantics { contentDescription = hint },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Flow11Colors.text),
            maxLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend(); keyboard?.hide() }),
            decorationBox = { inner ->
                Box {
                    if (state.draft.isEmpty()) Text(hint,
                        style = MaterialTheme.typography.bodyLarge, color = Flow11Colors.secondaryText)
                    inner()
                }
            },
        )
        IconButton(onClick = onSend, enabled = state.draft.isNotBlank() && !state.isSending,
            modifier = Modifier.size(48.dp).background(Flow11Colors.header, CircleShape)) {
            if (state.isSending) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
            else Icon(Icons.AutoMirrored.Filled.Send, stringResource(R.string.flow20_send), tint = Color.White)
        }
    }
}
