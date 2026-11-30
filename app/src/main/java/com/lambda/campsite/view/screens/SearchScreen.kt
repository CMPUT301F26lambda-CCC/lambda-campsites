/*
 * Purpose: entrant search matched to the Figma brand header and summary cards (#154).
 * Feature owner: Lalith Valluru. Last updated: 2026-11-03.
 * Outstanding issues: filters and scanner remain in their separate flows.
 * Flow 8 (#125): the live unread bell opens the notification inbox.
 * AI use: OpenAI GPT-6 (OpenAI), through Codex, assisted with Compose layout and semantics;
 * human review pending.
 *
 * Harmanjoth Kaur, 2026-11-04. Added the campsite filters to this screen
 * The filter outstanding issue is now done
 * When the filter is applied the search list, it only
 * shows the controller's filtered results
 * instead of the plain search results
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November 2026,
 * helped Harmanjoth Kaur in connecting the filtes with the search screen.
 */
// Follow-up #174: Lalith Valluru, 2026-11-04. OpenAI GPT-6 through Codex assisted
// with filtered-empty actions and partial availability notices; human review pending.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki pass the Nearby chip's callback to the filter chips (WOW factor:
// map view), on November 29, 2026. Sashreek Addanki reviewed it.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki pass each result's photo to its card (US 01.01.04), on November 29,
// 2026. Sashreek Addanki reviewed it.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki add the Lotteries chip and its sheet (US 01.01.06, 02.04.02), on
// November 30, 2026. Sashreek Addanki reviewed it.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki open a separate Location, Dates or Guests picker from each chip,
// each changing only its own filter, on November 30, 2026. Sashreek Addanki
// reviewed it.
package com.lambda.campsite.view.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lambda.campsite.R
import com.lambda.campsite.controller.*
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.view.components.*
import com.lambda.campsite.view.theme.*
import java.time.LocalDate
import androidx.compose.runtime.saveable.rememberSaveable
import com.lambda.campsite.model.MatchScore

/** Entrant Home, with its real profile greeting and lifecycle-owned live lottery badges. */
@Composable
fun SearchScreen(controller: SearchController, onCampsiteClick: (String) -> Unit, profileName: String? = null,
                 onInbox: (() -> Unit)? = null, unreadCount: Int = 0, onNearbyClick: (() -> Unit)? = null,
                 filterController: CampsiteFilterController = viewModel(factory = CampsiteFilterController.Factory),
                 featuredController: FeaturedCampsitesController = viewModel(factory = FeaturedCampsitesController.Factory),
                 onLotteryClick: ((campsiteId: String, lotteryId: String) -> Unit)? = null) {
    val state by controller.state.collectAsStateWithLifecycle()
    // The Lotteries chip only shows when Home can open a lottery.
    val lotteries: OpenLotteriesController? =
        if (onLotteryClick != null) viewModel(factory = OpenLotteriesController.Factory) else null
    val lotteryState = lotteries?.state?.collectAsStateWithLifecycle()?.value
    val filters by filterController.state.collectAsStateWithLifecycle()
    val featured by featuredController.state.collectAsStateWithLifecycle()
    // The filters work on whatever the entrant searched for (Flow 15).
    LaunchedEffect(state.results) { filterController.onSearchResultsChanged(state.results) }
    // Scored in the same frame the filters change, so the list never shows old scores (#71).
    val scored = remember(filters) {
        MatchScore.scoreResults(filters.results, filters.location.isNotBlank(),
            filters.hasDates, filters.guests)
    }
    // Once a filter is applied, the list shows the filtered results instead of the plain search.
    val shown = if (!filters.hasFilters) state else state.copy(results = scored.results,
        isLoading = state.isLoading || filters.isLoading, loadFailed = state.loadFailed || filters.loadFailed)
    SearchContent(shown, controller::onQueryChanged, { controller.onRetry(); filterController.onRetry() }, onCampsiteClick,
        onSubmitSearch = controller::onSubmitSearch, onClearSearch = { controller.onSearch("") }, profileName = profileName,
        filters = filters, onApplyFilters = filterController::onApplyFilters, onClearFilters = filterController::onClearFilters,
        onInbox = onInbox, unreadCount = unreadCount, onRetryCalendars = filterController::onRetry,
        onNearbyClick = onNearbyClick,
        lotteriesFiltered = lotteryState?.isFiltered == true,
        lotteriesSheet = if (lotteries != null && lotteryState != null && onLotteryClick != null) { onDismiss ->
            LaunchedEffect(Unit) { lotteries.onRefreshTime() }
            OpenLotteriesSheet(lotteryState, lotteries::onCampsiteSelected, lotteries::onMultiCampsiteOnlyChange,
                lotteries::onRetry, onLotteryClick = { campsiteId, lotteryId ->
                    onDismiss()
                    onLotteryClick(campsiteId, lotteryId)
                }, onDismiss = onDismiss)
        } else null,
        featured = { FeaturedCampsiteCarousel(featured, onCampsiteClick, featuredController::onRetry) },
        status = { camp ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val lottery: LotteryController = viewModel(key = "search-lottery-${camp.id}",
                factory = LotteryController.createFactory(camp.id))
            CampsiteLotteryBadge(lottery)
                // Only shown while a filter is applied, because scores is empty otherwise.
                scored.scores[camp.id]?.let { MatchScoreBadge(it) }
            }
        })
}

/**
 * Stateless search presentation. Draft edits and explicit submission remain separate.
 * @param state current query, submitted query and live results.
 * @param onSearch edits the draft query.
 * @param onRetry retries catalogue loading.
 * @param onCampsiteClick opens the selected campsite.
 * @param onSubmitSearch submits the draft via the button or keyboard.
 * @param onClearSearch clears both draft and submitted query.
 * @param profileName actual profile name, or null for a neutral greeting.
 * @param status optional live status supplied by the screen, never invented by a card.
 * @param filters the applied location, dates and guests, shown on the filter chips and
 * used to start the Filters sheet (US 01.01.02).
 * @param onApplyFilters applies the location, check-in, check-out and guests. Each
 * chip's picker passes the other filters through unchanged.
 * @param onClearFilters clears every filter, so the plain search results show again.
 * @param lotteriesSheet draws the Lotteries sheet, closed with its argument,
 * or `null` to leave out the Lotteries chip.
 * @param lotteriesFiltered whether the Lotteries sheet has a campsite picked or
 * "More than one campsite" on, so its chip shows as selected.
 */
@Composable
fun SearchContent(state: SearchUiState, onSearch: (String) -> Unit, onRetry: () -> Unit,
    onCampsiteClick: (String) -> Unit, onSubmitSearch: () -> Unit = { onSearch(state.query) },
    onClearSearch: () -> Unit = { onSearch("") }, profileName: String? = null,
                  status: @Composable (Campsite) -> Unit = {}, onInbox: (() -> Unit)? = null, unreadCount: Int = 0,
                  filters: CampsiteFilterUiState = CampsiteFilterUiState(),
                  onApplyFilters: (String, LocalDate?, LocalDate?, Int?) -> Unit = { _, _, _, _ -> },
                  onClearFilters: () -> Unit = {}, onRetryCalendars: () -> Unit = onRetry,
                  featured: @Composable () -> Unit = {}, onNearbyClick: (() -> Unit)? = null,
                  lotteriesSheet: (@Composable (onDismiss: () -> Unit) -> Unit)? = null,
                  lotteriesFiltered: Boolean = false) {
    val keyboard = LocalSoftwareKeyboardController.current
    // Which filter's picker is open: "location", "dates", "guests", or null.
    var openFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showLotteries by rememberSaveable { mutableStateOf(false) }
    val submit = { onSubmitSearch(); keyboard?.hide(); Unit }
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = { EntrantSearchHeader(profileName, onInbox, unreadCount) }) { padding ->
        Surface(Modifier.fillMaxSize().padding(padding), color = Mint, contentColor = CampOnSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { featured() }
                item {
                    Text(stringResource(R.string.entrant_campsite_find_title), color = ForestGreen,
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                }
                item {
                    OutlinedTextField(value = state.query, onValueChange = onSearch,
                        label = { Text(stringResource(R.string.entrant_campsite_search_label)) },
                        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = CampSecondaryText) },
                        trailingIcon = { Row(verticalAlignment = Alignment.CenterVertically) {
                            if (state.query.isNotEmpty()) IconButton(onClick = onClearSearch) {
                                Icon(Icons.Default.Close, stringResource(R.string.entrant_campsite_clear_search))
                            }
                            FilledIconButton(onClick = submit, modifier = Modifier.size(48.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.entrant_campsite_search_action))
                            }
                        } },
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = CampField,
                            focusedContainerColor = CampField, unfocusedBorderColor = CampOutline),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }),
                        modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
                item {
                    CampsiteFilterChips(
                        filters.location, filters.checkIn, filters.checkOut, filters.guests,
                        onLocationClick = { keyboard?.hide(); openFilter = "location" },
                        onDatesClick = { keyboard?.hide(); openFilter = "dates" },
                        onGuestsClick = { keyboard?.hide(); openFilter = "guests" },
                        onNearbyClick = onNearbyClick?.let { open -> { keyboard?.hide(); open() } },
                        onLotteriesClick = lotteriesSheet?.let { { keyboard?.hide(); showLotteries = true } },
                        lotteriesSelected = lotteriesFiltered)
                }
                if (filters.failedCalendarCount > 0) item {
                    Text(stringResource(R.string.flow15_availability_partial),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    OutlinedButton(onClick = onRetryCalendars) { Text(stringResource(R.string.flow15_retry_availability)) }
                }
                if (!state.isLoading && filters.pendingCalendarCount > 0) item {
                    Text(stringResource(R.string.flow15_checking_other_availability),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                when {
                    state.isLoading -> item { CircularProgressIndicator(); Text(stringResource(R.string.entrant_campsite_loading)) }
                    state.loadFailed -> item { CampsiteLoadError(onRetry) }
                    state.results.isEmpty() -> item {
                        if (filters.hasDates && filters.failedCalendarCount > 0) {
                            // No confirmed matches: the partial-read notice and retry above explain why.
                        } else if (filters.hasFilters) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.flow15_no_filter_results),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            TextButton(onClick = onClearFilters, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.flow15_clear_filters))
                            }
                        } else if (state.submittedQuery.isBlank()) Text(stringResource(R.string.entrant_campsite_empty),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        else Column(Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
                            Surface(color = CampPositive, shape = CircleShape, modifier = Modifier.size(96.dp)) {
                                Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Search, null, Modifier.size(40.dp)) }
                            }
                            Text(stringResource(R.string.entrant_no_results_title), style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite; heading() })
                            Text(stringResource(R.string.entrant_no_results_body, state.submittedQuery),
                                style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            TextButton(onClick = onClearSearch, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(stringResource(R.string.entrant_campsite_clear_results))
                            }
                        }
                    }
                    else -> {
                        item {
                            Text(if (state.submittedQuery.isBlank()) pluralStringResource(R.plurals.entrant_search_results_count,
                                state.results.size, state.results.size)
                            else pluralStringResource(R.plurals.entrant_search_match_count, state.results.size, state.results.size, state.submittedQuery),
                                style = MaterialTheme.typography.titleSmall, color = CampSecondaryText,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        items(state.results, key = { it.id }) { camp ->
                            CampsiteSummaryCard(camp.name, camp.location, camp.maxOccupancy, camp.averageRating, camp.ratingCount,
                                onDetails = { onCampsiteClick(camp.id) }, status = { status(camp) },
                                photoUrl = camp.imageId?.let { state.photoUrls[it] })
                        }
                    }

                }
            }
        }
    }
        // Each picker changes only its own filter and keeps the others.
        val close = { openFilter = null }
        when (openFilter) {
            "location" -> LocationFilterSheet(filters.locationChoices, filters.location,
                onSelect = { place -> onApplyFilters(place, filters.checkIn, filters.checkOut, filters.guests); close() },
                onDismiss = close)
            "dates" -> DatesFilterSheet(filters.checkIn, filters.checkOut,
                onApply = { checkIn, checkOut -> onApplyFilters(filters.location, checkIn, checkOut, filters.guests); close() },
                onClear = { onApplyFilters(filters.location, null, null, filters.guests); close() },
                onDismiss = close)
            "guests" -> GuestsFilterSheet(filters.guests,
                onSelect = { size -> onApplyFilters(filters.location, filters.checkIn, filters.checkOut, size); close() },
                onDismiss = close)
        }
    if (showLotteries) lotteriesSheet?.invoke { showLotteries = false }
}

/** Existing Home brand artwork with the Figma typography and the actual user's greeting. */
@Composable
private fun EntrantSearchHeader(name: String?, onInbox: (() -> Unit)?, unreadCount: Int) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Image(painterResource(R.drawable.camp_logo), null, Modifier.size(40.dp).clip(CircleShape))
            Text(stringResource(R.string.app_name), style = CampBrandName, color = Color.White, modifier = Modifier.weight(1f))
            if (onInbox != null) IconButton(onClick = onInbox, modifier = Modifier.size(48.dp)) {
                val description = stringResource(R.string.flow8_open_inbox)
                val unread = stringResource(R.string.flow8_count, unreadCount)
                BadgedBox(badge = { if (unreadCount > 0) Badge() }) {
                    Icon(Icons.Outlined.Notifications, description, tint = Color.White,
                        modifier = Modifier.semantics { stateDescription = unread })
                }
            }
        }
        Text(if (name.isNullOrBlank()) stringResource(R.string.entrant_home_greeting_default)
            else stringResource(R.string.entrant_home_greeting, name), style = MaterialTheme.typography.bodyLarge, color = Mint)
    }
}

/** Shared localized load failure and retry action. */
@Composable
internal fun CampsiteLoadError(onRetry: () -> Unit) {
    Text(stringResource(R.string.entrant_campsite_load_failed), color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    OutlinedButton(onClick = onRetry) { Text(stringResource(R.string.entrant_campsite_retry)) }
}
