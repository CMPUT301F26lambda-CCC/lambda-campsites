/*
 * Purpose: Flow 8 in-app inbox and win/lose notice details (US 01.03.01/.02).
 * Feature owner: Lalith Valluru. Last updated: 2026-11-03.
 * Outstanding issues: manual TalkBack/device review remains pending (#125).
 * AI use: OpenAI GPT-6 through Codex assisted with Compose UI, navigation callbacks and KDoc; human review pending.
 * AI use: GPT-6 (OpenAI), through Codex, assisted with the US 02.08.01
 * reservation rejection notification label. Human review pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add the Mark as read TalkBack action to unread rows (#83), on
 * November 28, 2026. Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki list unread notices first and read ones below, bold unread titles,
 * keep each row to two lines, show the notice text with readable dates
 * (NoticeText), and redesign an opened notice with a header for every type,
 * campsite photos, readable dates, full-width actions and a message card,
 * on November 30, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.ui.graphics.vector.ImageVector
import coil3.compose.AsyncImage
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.foundation.rememberScrollState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lambda.campsite.controller.WinnerBookingController
import com.lambda.campsite.controller.WinnerBookingUiState
import com.lambda.campsite.controller.WinnerBookingStep
import com.lambda.campsite.view.components.CampsiteSummaryCard
import com.lambda.campsite.view.components.LotteryCelebrationArtwork
import com.lambda.campsite.view.components.NoticeText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import com.lambda.campsite.view.theme.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.NotificationController
import com.lambda.campsite.controller.NotificationError
import com.lambda.campsite.controller.NotificationUiState
import com.lambda.campsite.model.Notification
import com.lambda.campsite.model.NotificationType
import com.lambda.campsite.view.AppTab
import com.lambda.campsite.view.theme.StatusBarIconStyle
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Inbox route with live notices and non-blocking read acknowledgements.
 * @param controller supplies own-profile notices and marks opened records read.
 * @param onBack leaves the route and returns to Home.
 * @param onBrowse opens campsite browsing, without guessing a lottery ID.
 */
@Composable
fun InboxScreen(controller: NotificationController, onBack: () -> Unit, onBrowse: () -> Unit,
    onAccept: (String) -> Unit = {}, onCampsite: (String) -> Unit = {}) {
    val state by controller.state.collectAsStateWithLifecycle()
    val lotteryId = state.selected?.lotteryId
    val resultController: WinnerBookingController? = if (lotteryId != null) viewModel(
        key = "notice-result-${state.selectedId}", factory = WinnerBookingController.createFactory(lotteryId)) else null
    val result = resultController?.state?.collectAsStateWithLifecycle()?.value
    BackHandler(enabled = state.selectedId != null) { if (result?.saving != true) controller.onBackToInbox() }
    InboxContent(state, controller::onOpen, controller::onRetry, controller::onRetryMarkRead,
        controller::onErrorShown, controller::onBackToInbox, onBack, onBrowse, result,
        onAccept = { if (lotteryId != null) onAccept(lotteryId) }, onCampsite = onCampsite,
        onRetryResult = { resultController?.onRetry() }, onDecline = { resultController?.onRequestDecline() },
        onCancelDecline = { resultController?.onCancelDecline() }, onConfirmDecline = { resultController?.onConfirmDecline() },
        onMarkRead = controller::onMarkRead)
}

/**
 * Stateless inbox/details presentation. All actions call the controller through callbacks.
 * @param state live records, selection and loading/action status.
 * @param onOpen selects a notice ID.
 * @param onRetry retries loading.
 * @param onRetryRead retries read acknowledgement.
 * @param onDismissError acknowledges a displayed action error.
 * @param onBackToInbox returns from a notice to the list.
 * @param onBack leaves the inbox route.
 * @param onBrowse returns to campsite browsing.
 * @param onMarkRead marks a notice read without opening it, through TalkBack's
 *   actions menu on an unread row (US 04.10.01).
 */
@Composable
fun InboxContent(
    state: NotificationUiState, onOpen: (String) -> Unit, onRetry: () -> Unit,
    onRetryRead: () -> Unit, onDismissError: () -> Unit, onBackToInbox: () -> Unit,
    onBack: () -> Unit, onBrowse: () -> Unit,
    result: WinnerBookingUiState? = null, onAccept: () -> Unit = {}, onCampsite: (String) -> Unit = {},
    onRetryResult: () -> Unit = {}, onDecline: () -> Unit = {}, onCancelDecline: () -> Unit = {}, onConfirmDecline: () -> Unit = {},
    onMarkRead: (String) -> Unit = {},
) {
    StatusBarIconStyle(darkIcons = false)
    val showingDetail = state.selectedId != null
    val listState = key(state.selectedId) { rememberLazyListState() }
    val back = if (showingDetail) onBackToInbox else onBack
    val lose = showingDetail && state.selected?.type == NotificationType.LOSE
    val today = LocalDate.now(ZoneId.systemDefault())
    Scaffold(containerColor = MaterialTheme.colorScheme.primary,
        bottomBar = { if (lose) Surface(color = MaterialTheme.colorScheme.primaryContainer) {
            TextButton(onClick = onBrowse, modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).heightIn(min = 56.dp)) {
                Text(stringResource(R.string.flow8_browse))
            }
        } },
        topBar = { NoticeHeader(stringResource(if (showingDetail) R.string.flow8_result_title else R.string.flow8_inbox),
            onBack = back, backDescription = stringResource(if (showingDetail) R.string.flow8_back_inbox else R.string.flow8_back_home)) }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding),
            shape = RoundedCornerShape(topStart = if (showingDetail) 0.dp else 28.dp, topEnd = if (showingDetail) 0.dp else 28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = if (showingDetail) 0.dp else 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)) {
            when {
                state.isLoading -> item { Column(Modifier.padding(24.dp)) { CircularProgressIndicator(); Text(stringResource(R.string.flow8_loading)) } }
                state.loadFailed -> item {
                    Text(stringResource(R.string.flow8_load_failed), color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.flow8_retry)) }
                }
                showingDetail -> {
                    val notice = state.selected
                    if (notice == null) item { Text(stringResource(R.string.flow8_missing)) }
                    else item { NoticeDetails(notice, notice.id in state.pendingReadIds, result, onAccept, onCampsite, onRetryResult, onDecline) }
                }
                state.notifications.isEmpty() -> item { Text(stringResource(R.string.flow8_empty), Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) }
                else -> {
                    // Unread notices stay on top, newest first. Opening one marks it
                    // read, so it moves down into Read.
                    val sentToday = { notice: Notification ->
                        notice.sentAt.toDate().toInstant().atZone(ZoneId.systemDefault()).toLocalDate() == today
                    }
                    if (state.unread.isNotEmpty()) {
                        item(key = "unread-title") { NoticeGroupTitle(stringResource(R.string.flow8_section_unread)) }
                        items(state.unread, key = { it.id }) { notice ->
                            NoticeRow(notice, sentToday(notice), { onMarkRead(notice.id) }) { onOpen(notice.id) }
                        }
                    }
                    if (state.read.isNotEmpty()) {
                        item(key = "read-title") { NoticeGroupTitle(stringResource(R.string.flow8_section_read)) }
                        items(state.read, key = { it.id }) { notice ->
                            NoticeRow(notice, sentToday(notice), { onMarkRead(notice.id) }) { onOpen(notice.id) }
                        }
                    }
                }
            }
            state.error?.let { error -> item {
                Text(stringResource(if (error == NotificationError.MARK_READ_FAILED) R.string.flow8_read_failed else R.string.flow8_missing),
                    color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (error == NotificationError.MARK_READ_FAILED && state.selected != null) {
                    OutlinedButton(onClick = onRetryRead, enabled = state.selectedId !in state.pendingReadIds) {
                        Text(stringResource(R.string.flow8_retry_read))
                    }
                }
                TextButton(onClick = onDismissError) { Text(stringResource(R.string.flow8_dismiss)) }
            } }
        }
    }
}

    if (result?.confirmDecline == true) AlertDialog(onDismissRequest = onCancelDecline,
        title = { Text(stringResource(R.string.flow9_decline_title)) },
        text = { Column { Text(stringResource(R.string.flow9_decline_body))
            if (result.error != null) Text(stringResource(R.string.flow9_save_error), color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
        confirmButton = { TextButton(onClick = onConfirmDecline, enabled = !result.saving) { Text(stringResource(R.string.flow9_decline)) } },
        dismissButton = { TextButton(onClick = onCancelDecline, enabled = !result.saving) { Text(stringResource(R.string.flow9_cancel)) } })

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NoticeHeader(title: String, onBack: (() -> Unit)? = null, backDescription: String = "", onOpenInbox: (() -> Unit)? = null) {
    TopAppBar(title = {
        if (onBack != null) Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() }) else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.camp_logo), null, Modifier.size(40.dp).clip(CircleShape))
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            }
        }
    }, navigationIcon = {
        if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, backDescription) }
    }, actions = {
        if (onOpenInbox != null) IconButton(onClick = onOpenInbox, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Default.Notifications, stringResource(R.string.flow8_open_inbox))
        }
    }, colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primary,
        titleContentColor = MaterialTheme.colorScheme.onPrimary, navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
        actionIconContentColor = MaterialTheme.colorScheme.onPrimary))
}

@Composable
private fun NoticeGroupTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = InboxSecondaryText,
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp).semantics { heading() })
}

@Composable
private fun NoticeRow(notice: Notification, today: Boolean, onMarkRead: () -> Unit, onOpen: () -> Unit) {
    val readLabel = stringResource(if (notice.read) R.string.flow8_read else R.string.flow8_unread)
    val markReadLabel = stringResource(R.string.flow8_mark_read)
    // An unread row offers Mark as read in TalkBack's actions menu. By touch,
    // opening the notice marks it read (US 04.10.01).
    Surface(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onOpen)
        .semantics {
            stateDescription = readLabel
            if (!notice.read) customActions = listOf(CustomAccessibilityAction(markReadLabel) { onMarkRead(); true })
        },
        color = if (notice.read) MaterialTheme.colorScheme.primaryContainer else InboxUnreadSurface,
        contentColor = InboxText) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Surface(shape = CircleShape, color = if (notice.type == NotificationType.WIN) InboxWinIconSurface else InboxNeutralSurface) {
                if (notice.type == NotificationType.LOSE) Image(painterResource(R.drawable.flow8_tent), null, Modifier.size(40.dp).padding(9.dp)) else Icon(if (notice.type == NotificationType.WIN) Icons.Default.Star else Icons.Default.Info,
                    contentDescription = null, modifier = Modifier.size(40.dp).padding(9.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(notice.title.ifBlank { stringResource(typeTitle(notice.type)) }, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (notice.read) FontWeight.Normal else FontWeight.SemiBold)
                Text(NoticeText.readable(notice.body).ifBlank { stringResource(R.string.flow8_no_body) },
                    style = MaterialTheme.typography.bodyMedium, color = InboxSecondaryText,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val format = if (today) DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) else DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
                Text(format.withZone(ZoneId.systemDefault()).format(notice.sentAt.toDate().toInstant()),
                    style = MaterialTheme.typography.labelSmall, color = InboxSecondaryText)
                if (!notice.read) Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
            }
        }
    }
}


/**
 * One notice, opened. Every notice gets a green header: the win celebration,
 * or an icon and title for its type. Under it come the lottery's campsites
 * with their photos, the stay or registration dates, the win's actions, the
 * message itself and when it arrived.
 */
@Composable
private fun NoticeDetails(notice: Notification, pending: Boolean, result: WinnerBookingUiState?,
    onAccept: () -> Unit, onCampsite: (String) -> Unit, onRetry: () -> Unit, onDecline: () -> Unit) {
    val won = notice.type == NotificationType.WIN
    val lottery = result?.lottery
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.primary)) {
        if (won) WinHero(if (notice.title.isNotBlank()) lottery?.name ?: notice.title else null)
        else NoticeHero(notice, lottery?.name)
        Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = InboxText, shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                when {
                    result?.isLoading == true -> CircularProgressIndicator()
                    result?.loadFailed == true -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.flow8_result_failed))
                        OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.flow9_retry)) }
                    }
                    result != null && lottery != null -> {
                        if (won) WinDetails(result, onAccept, onCampsite, onDecline)
                        else LotteryDetails(result)
                    }
                    won || notice.type == NotificationType.LOSE -> Text(stringResource(R.string.flow8_legacy),
                        style = MaterialTheme.typography.bodyMedium, color = InboxSecondaryText)
                }
                Surface(shape = RoundedCornerShape(16.dp), color = InboxNeutralSurface, border = BorderStroke(1.dp, InboxOutline)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.flow8_message_heading), style = MaterialTheme.typography.labelLarge,
                            color = InboxSecondaryText, modifier = Modifier.semantics { heading() })
                        Text(NoticeText.readable(notice.body).ifBlank { stringResource(R.string.flow8_no_body) },
                            style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.flow8_received, receivedAt(notice)), style = MaterialTheme.typography.labelMedium,
                        color = InboxSecondaryText, modifier = Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(8.dp), color = if (notice.read) InboxNeutralSurface else InboxUnreadSurface,
                        border = BorderStroke(1.dp, InboxOutline)) {
                        Text(stringResource(if (notice.read) R.string.flow8_read else R.string.flow8_unread),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
                if (pending) Text(stringResource(R.string.flow8_saving_read), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/** The win celebration: artwork, "You won!" and the lottery's name. */
@Composable
private fun WinHero(subtitle: String?) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LotteryCelebrationArtwork()
        Text(stringResource(R.string.flow8_won), color = MaterialTheme.colorScheme.onPrimary,
            fontFamily = FontFamily(Font(R.font.fraunces, weight = FontWeight.SemiBold)), fontWeight = FontWeight.SemiBold,
            fontSize = 34.sp, lineHeight = 40.sp, modifier = Modifier.semantics { heading() })
        subtitle?.let {
            Text(it, color = MaterialTheme.colorScheme.primaryContainer, style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
        }
    }
}

/** Any other notice's header: an icon for its type, its title and what it's about. */
@Composable
private fun NoticeHero(notice: Notification, lotteryName: String?) {
    val typeName = stringResource(typeTitle(notice.type))
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(72.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center) {
            if (notice.type == NotificationType.LOSE) Image(painterResource(R.drawable.flow8_tent), null,
                Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
            else Icon(typeIcon(notice.type), contentDescription = null, tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp))
        }
        Text(typeName, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimary,
            textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        val subtitle = lotteryName ?: notice.title.takeIf { it.isNotBlank() && it != typeName }
        subtitle?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primaryContainer,
                textAlign = TextAlign.Center)
        }
    }
}

/** A won lottery: its campsites with photos, the stay dates and what to do next. */
@Composable
private fun WinDetails(result: WinnerBookingUiState, onAccept: () -> Unit, onCampsite: (String) -> Unit, onDecline: () -> Unit) {
    val lottery = result.lottery ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        result.sites.forEach { site ->
            val camp = site.campsite
            if (camp == null) Text(stringResource(R.string.flow9_site_missing))
            else CampsiteSummaryCard(camp.name, camp.location, camp.maxOccupancy, camp.averageRating, camp.ratingCount,
                onDetails = { onCampsite(camp.id) }, photoUrl = result.photoUrl(camp))
        }
    }
    DetailInfoRow(Icons.Outlined.Event, stringResource(R.string.flow8_stay_period),
        NoticeText.dateRange(lottery.stayStart, lottery.stayEnd))
    when {
        result.step == WinnerBookingStep.DECLINED -> Text(stringResource(R.string.flow9_declined),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        result.step == WinnerBookingStep.CONFIRMED -> OutlinedButton(onClick = onAccept,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.flow8_view_booking)) }
        result.canBook -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Button(onClick = onAccept, enabled = !result.saving, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.flow8_accept))
            }
            TextButton(onClick = onDecline, enabled = !result.saving, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(R.string.flow9_decline), color = MaterialTheme.colorScheme.error)
            }
        }
        else -> Text(stringResource(R.string.flow9_winner_only))
    }
}

/** Any other lottery notice: the lottery's campsites with photos and when registration ran. */
@Composable
private fun LotteryDetails(result: WinnerBookingUiState) {
    val lottery = result.lottery ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.flow8_campsites_heading), style = MaterialTheme.typography.titleSmall,
            color = InboxSecondaryText, modifier = Modifier.semantics { heading() })
        result.sites.forEach { site ->
            val camp = site.campsite
            if (camp == null) Text(stringResource(R.string.flow9_site_missing))
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics(mergeDescendants = true) {}) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(InboxNeutralSurface),
                    contentAlignment = Alignment.Center) {
                    val photo = result.photoUrl(camp)
                    if (photo != null) AsyncImage(photo, contentDescription = null, modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop)
                    else Image(painterResource(R.drawable.flow8_tent), null, Modifier.size(24.dp))
                }
                Column {
                    Text(camp.name, style = MaterialTheme.typography.titleSmall)
                    Text(camp.location, style = MaterialTheme.typography.bodySmall, color = InboxSecondaryText)
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.flow8_registration), style = MaterialTheme.typography.titleSmall,
            color = InboxSecondaryText, modifier = Modifier.semantics { heading() })
        Text(stringResource(R.string.flow8_opened, NoticeText.dateTime(lottery.registrationOpens.toDate().toInstant())),
            style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.flow8_closed, NoticeText.dateTime(lottery.registrationCloses.toDate().toInstant())),
            style = MaterialTheme.typography.bodyMedium)
    }
}

/** An icon beside a small label and its value, read by TalkBack as one stop. */
@Composable
private fun DetailInfoRow(icon: ImageVector, label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Box(Modifier.size(40.dp).background(InboxNeutralSurface, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = InboxSecondaryText)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** The header icon for a notice that isn't a win or a loss. */
private fun typeIcon(type: NotificationType): ImageVector = when (type) {
    NotificationType.RESERVATION_CONFIRMED -> Icons.Outlined.EventAvailable
    NotificationType.RESERVATION_REJECTED -> Icons.Outlined.EventBusy
    NotificationType.WAITING_LIST_MESSAGE -> Icons.Outlined.Campaign
    else -> Icons.Outlined.Info
}

private fun typeTitle(type: NotificationType): Int = when (type) {
    NotificationType.WIN -> R.string.flow8_won
    NotificationType.LOSE -> R.string.flow8_lost
    NotificationType.RESERVATION_CONFIRMED -> R.string.flow8_confirmed
    NotificationType.RESERVATION_REJECTED -> R.string.owner_reservation_rejected_title
    NotificationType.CAMPSITE_REMOVED -> R.string.flow8_removed
    NotificationType.WAITING_LIST_MESSAGE -> R.string.waitlist_message_title
}

/** When [notice] arrived, like "Dec 1, 2026, 2:22 AM", in the phone's time zone. */
private fun receivedAt(notice: Notification): String = NoticeText.dateTime(notice.sentAt.toDate().toInstant())
