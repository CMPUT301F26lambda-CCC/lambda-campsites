/*
 * Purpose: Lets owners send a waiting-list message and view their sent history.
 * Outstanding issues: Manual TalkBack and deployed push checks remain.
 * Lalith Valluru, November 2026. GPT-6 through Codex assisted with #37 and #38.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki mark the titles as headings (#82), on November 28, 2026. Sashreek
 * Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki redesign the sent notifications on November 30, 2026: the app's
 * green header and rounded panel, a card per notice with an icon, readable
 * date, the message and who it reached, and a detail view with the message
 * and its recipients in cards. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import com.lambda.campsite.view.components.initials
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.ui.Alignment
import com.lambda.campsite.view.components.NoticeText
import com.lambda.campsite.view.theme.CampOnSurface
import com.lambda.campsite.view.theme.CampOutline
import com.lambda.campsite.view.theme.CampPositive
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.DeepGreen
import com.lambda.campsite.view.theme.StatusBarIconStyle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.WaitingListMessagesController
import com.lambda.campsite.controller.WaitingListSendError
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading

/** Composes a message for the lottery selected on the owner lottery screen. */
@Composable
fun ComposeWaitingListMessage(
    lotteryId: String,
    controller: WaitingListMessagesController,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    MessageScreen(R.string.waitlist_message_compose, onBack) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(
                    value = state.draft, onValueChange = controller::changeDraft,
                    label = { Text(stringResource(R.string.waitlist_message_label)) },
                    modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = !state.sending,
                )
            }
            item {
                Button(onClick = { confirming = true }, enabled = state.draft.isNotBlank() && !state.sending) {
                    Text(stringResource(R.string.waitlist_message_send))
                }
            }
            if (state.sending) item { Text(stringResource(R.string.waitlist_message_sending)) }
            if (state.sent) item {
                Text(stringResource(R.string.waitlist_message_sent),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            state.sendError?.let { error ->
                item {
                    Text(stringResource(when (error) {
                        WaitingListSendError.EMPTY -> R.string.waitlist_message_empty
                        WaitingListSendError.FAILED -> R.string.waitlist_message_failed
                    }), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        }
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.waitlist_message_confirm_title)) },
            text = { Text(stringResource(R.string.waitlist_message_confirm_body)) },
            confirmButton = {
                TextButton(onClick = { confirming = false; controller.send(lotteryId) }) {
                    Text(stringResource(R.string.waitlist_message_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.waitlist_message_keep)) }
            },
        )
    }
}

/** Displays all messages sent by the signed-in owner and their recorded recipients. */
@Composable
fun SentWaitingListMessages(controller: WaitingListMessagesController, onBack: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = state.history?.firstOrNull { it.id == selectedId }
    LaunchedEffect(controller) { controller.loadHistory() }
    var retryRecipients by remember { mutableIntStateOf(0) }
    val recipientNames by produceState<Result<List<String>>?>(null, selected, retryRecipients) {
        value = null
        val message = selected ?: return@produceState
        value = try {
            Result.success(controller.recipientNames(message))
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error)
        }
    }
    BackHandler(selected != null) { selectedId = null }
    MessageScreen(R.string.waitlist_message_history, { if (selected != null) selectedId = null else onBack() }) { padding ->
        val history = state.history
        when {
            state.historyFailed -> Column(Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Text(stringResource(R.string.waitlist_message_history_failed),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                Button(onClick = controller::loadHistory) { Text(stringResource(R.string.retry_button)) }
            }
            history == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ForestGreen)
            }
            selected != null -> LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { SentNoticeHeader(selected.lotteryName, selected.sentAt, big = true) }
                item {
                    SentCard {
                        Text(selected.message, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (!selected.complete) item {
                    SentCard {
                        PartialSendStatus(selected.recipientCount)
                        Button(onClick = { controller.resume(selected) },
                            enabled = state.resumingId == null && selected.lotteryId.isNotBlank()) {
                            Text(stringResource(if (state.resumingId == selected.id)
                                R.string.waitlist_message_sending else R.string.waitlist_message_resume))
                        }
                        if (state.resumeFailedId == selected.id) {
                            Text(stringResource(R.string.waitlist_message_resume_failed),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                }
                item {
                    Text(stringResource(R.string.waitlist_message_recipients),
                        style = MaterialTheme.typography.titleMedium, color = ForestGreen,
                        modifier = Modifier.padding(top = 8.dp).semantics { heading() })
                }
                val recipients = recipientNames
                when {
                    recipients == null -> item { CircularProgressIndicator(color = ForestGreen) }
                    recipients.isFailure -> item {
                        Text(stringResource(R.string.waitlist_message_recipients_failed))
                        TextButton(onClick = { retryRecipients++ }) { Text(stringResource(R.string.retry_button)) }
                    }
                    else -> item {
                        SentCard {
                            recipients.getOrThrow().forEachIndexed { index, name ->
                                if (index > 0) HorizontalDivider(color = CampOutline)
                                Row(verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(36.dp).background(Mint, CircleShape), contentAlignment = Alignment.Center) {
                                        Text(initials(name), style = MaterialTheme.typography.labelLarge, color = DeepGreen)
                                    }
                                    Text(name, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
            history.isEmpty() -> Column(Modifier.fillMaxSize().padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                Box(Modifier.size(64.dp).background(CampSurfaceHigh, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Campaign, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(32.dp))
                }
                Text(stringResource(R.string.waitlist_message_history_empty), style = MaterialTheme.typography.titleMedium)
            }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(history, key = { it.id }) { message ->
                    Card(onClick = { selectedId = message.id }, modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CampSurfaceHigh, contentColor = CampOnSurface)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SentNoticeHeader(message.lotteryName, message.sentAt, big = false)
                            Surface(shape = RoundedCornerShape(12.dp), color = Mint, modifier = Modifier.fillMaxWidth()) {
                                Text(message.message, style = MaterialTheme.typography.bodyMedium, maxLines = 3,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(12.dp))
                            }
                            if (!message.complete) PartialSendStatus(message.recipientCount)
                            else Text(pluralStringResource(R.plurals.waitlist_message_sent_to, message.recipientCount,
                                message.recipientCount), style = MaterialTheme.typography.labelMedium, color = CampSecondaryText)
                        }
                    }
                }
            }
        }
    }
}

/** The notice's icon, its lottery's name and when it was sent. */
@Composable
private fun SentNoticeHeader(lotteryName: String, sentAt: com.google.firebase.Timestamp, big: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(if (big) 48.dp else 40.dp).background(CampPositive, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Campaign, contentDescription = null, tint = ForestGreen,
                modifier = Modifier.size(if (big) 26.dp else 22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(lotteryName, style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                modifier = if (big) Modifier.semantics { heading() } else Modifier)
            Text(NoticeText.dateTime(sentAt.toDate().toInstant()), style = MaterialTheme.typography.labelMedium,
                color = CampSecondaryText)
        }
    }
}

/** A rounded card for one part of a sent notice. */
@Composable
private fun SentCard(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = CampSurfaceHigh, contentColor = CampOnSurface,
        modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun PartialSendStatus(count: Int) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Text(pluralStringResource(R.plurals.waitlist_message_partial, count, count),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MessageScreen(title: Int, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = { Text(stringResource(title), Modifier.semantics { heading() }) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
            }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen,
            titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        // The app's rounded light panel under the green header.
        Surface(Modifier.fillMaxSize().padding(padding), color = Mint, contentColor = CampOnSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            content(PaddingValues(0.dp))
        }
    }
}
