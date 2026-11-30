/*
 * Purpose: entrant's own unused/booked/declined wins, opening the Flow 9 wizard.
 * Feature owner: Lalith Valluru. Last updated: 2026-11-03.
 * Outstanding issues: general reservation lists remain Flow 10 (#127).
 * AI use: OpenAI GPT-6 (OpenAI), through Codex, assisted with Compose and semantics; human review pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki redesign this screen on November 30, 2026: a back arrow, wins to
 * book first with a Choose your dates button, past wins below, each win's
 * campsite photo, campsites and stay, a status pill, and proper loading,
 * error and empty states. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.lambda.campsite.R
import com.lambda.campsite.controller.WinnerOffer
import com.lambda.campsite.controller.WinnerOffersController
import com.lambda.campsite.controller.WinnerOffersUiState
import com.lambda.campsite.model.EntryStatus
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.view.theme.*
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Real entry point for winner booking; win status remains visible after declining. */
@Composable
fun WinnerOffersScreen(controller: WinnerOffersController, onOpen: (String) -> Unit, onBack: (() -> Unit)? = null) {
    val state by controller.state.collectAsStateWithLifecycle()
    WinnerOffersContent(state, onOpen, controller::onRetry, onBack)
}

/**
 * The wins list, without its controller, so UI tests can show any state.
 *
 * @param state the entrant's wins and their campsite photos.
 * @param onOpen opens a win's booking screen by its lottery ID.
 * @param onRetry loads the wins again after a failure.
 * @param onBack returns to the Reservations tab, or `null` for no back arrow.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WinnerOffersContent(state: WinnerOffersUiState, onOpen: (String) -> Unit, onRetry: () -> Unit,
    onBack: (() -> Unit)? = null) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        CenterAlignedTopAppBar(
            title = { Text(stringResource(R.string.flow9_wins_title), Modifier.semantics { heading() }) },
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back_button))
                }
            },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = ForestGreen,
                titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Mint, contentColor = CampOnSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            when {
                state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ForestGreen)
                }
                state.failed -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.flow9_load_error), textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Button(onClick = onRetry) { Text(stringResource(R.string.flow9_retry)) }
                    }
                }
                state.offers.isEmpty() -> WinsEmpty()
                else -> LazyColumn(contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (state.ready.isNotEmpty()) {
                        item(key = "ready-heading") {
                            WinsSectionHeading(
                                pluralStringResource(R.plurals.flow9_wins_ready_heading, state.ready.size, state.ready.size),
                                stringResource(R.string.flow9_wins_ready_hint))
                        }
                        items(state.ready, key = { it.entry.lotteryId }) { offer ->
                            WinCard(offer, state.photoUrl(offer), onOpen)
                        }
                    }
                    if (state.history.isNotEmpty()) {
                        item(key = "history-heading") {
                            WinsSectionHeading(stringResource(R.string.flow9_wins_history_heading),
                                modifier = if (state.ready.isNotEmpty()) Modifier.padding(top = 12.dp) else Modifier)
                        }
                        items(state.history, key = { it.entry.lotteryId }) { offer ->
                            WinCard(offer, state.photoUrl(offer), onOpen)
                        }
                    }
                }
            }
        }
    }
}

/** A section title, with an optional line under it. */
@Composable
private fun WinsSectionHeading(title: String, hint: String? = null, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
    }
}

/**
 * One win: the campsite photo, the lottery's name, campsites and stay, and
 * its status. A win still to book gets a Choose your dates button. The card
 * opens the win too, unless its lottery was removed.
 */
@Composable
private fun WinCard(offer: WinnerOffer, photoUrl: String?, onOpen: (String) -> Unit) {
    val lottery = offer.lottery
    val toBook = offer.entry.status == EntryStatus.WON
    val open = { onOpen(offer.entry.lotteryId) }
    Card(onClick = open, enabled = lottery != null, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CampSurfaceHigh, contentColor = CampOnSurface,
            disabledContainerColor = CampSurfaceHigh, disabledContentColor = CampSecondaryText)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(CampField),
                    contentAlignment = Alignment.Center) {
                    if (photoUrl != null) AsyncImage(photoUrl, contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = ForestGreen)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(lottery?.name ?: stringResource(R.string.flow9_site_missing), style = MaterialTheme.typography.titleMedium)
                    lottery?.drawnCampsiteNames?.takeIf { it.isNotEmpty() }?.let { names ->
                        Text(names.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                    }
                    if (lottery != null) Text(stringResource(R.string.flow9_wins_stay, stayRange(lottery)),
                        style = MaterialTheme.typography.bodyMedium)
                    WinStatusPill(offer.entry.status)
                }
                if (!toBook && lottery != null) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null,
                    modifier = Modifier.align(Alignment.CenterVertically))
            }
            if (toBook && lottery != null) {
                Button(onClick = open, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ForestGreen, contentColor = Color.White)) {
                    Text(stringResource(R.string.flow9_choose_dates))
                }
            }
        }
    }
}

/** Ready to book, Booked or Declined, in the Reservations tab's pill style. */
@Composable
private fun WinStatusPill(status: EntryStatus) {
    val (label, color) = when (status) {
        EntryStatus.BOOKED -> R.string.flow9_booked to CampPrimaryContainer
        EntryStatus.DECLINED -> R.string.flow9_history_declined to CampSurfaceContainer
        else -> R.string.flow9_unused to CampPositive
    }
    Surface(shape = RoundedCornerShape(8.dp), color = color, modifier = Modifier.padding(top = 4.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = CampOnSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** No wins yet: what a win is and where it comes from. */
@Composable
private fun WinsEmpty() {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(36.dp)).background(CampPositive), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.EmojiEvents, contentDescription = null, tint = ForestGreen, modifier = Modifier.size(36.dp))
        }
        Text(stringResource(R.string.flow9_no_wins), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(stringResource(R.string.flow9_no_wins_hint), style = MaterialTheme.typography.bodyMedium,
            color = CampSecondaryText, textAlign = TextAlign.Center)
    }
}

/** The lottery's stay window, like "Jun 25 – Aug 29, 2027". */
private fun stayRange(lottery: Lottery, locale: Locale = Locale.getDefault()): String {
    val start = lottery.stayStart
    val end = lottery.stayEnd
    val left = start.format(DateTimeFormatter.ofPattern(if (start.year == end.year) "MMM d" else "MMM d, yyyy", locale))
    val right = end.format(DateTimeFormatter.ofPattern("MMM d, yyyy", locale))
    return "$left – $right"
}
