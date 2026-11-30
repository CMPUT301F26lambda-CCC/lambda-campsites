/*
 * Purpose: entrant campsite details matched to the approved Figma reading layout (#154).
 * Feature owner: Lalith Valluru. Last updated: 2026-11-03.
 * Outstanding issues: owner-section consolidation remains separate work.
 * AI use: OpenAI GPT-6 (OpenAI), through Codex, assisted with Compose layout and shared sections;
 * human review pending.
 * Flow 17 (#192): GPT-6 (OpenAI), through Codex, assisted Sreeman Reddy with
 * the written-review section and sheet entry point. Human review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki show the campsite's photo with a description and hide the
 * placeholder from TalkBack (#76), and show its real location on a Google
 * map instead of the placeholder drawing (US 01.01.05), on November 28,
 * 2026. Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki show the campsite's QR code to entrants on November 30, 2026.
 * Sashreek Addanki reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki show dates as "Dec 14, 2026" on every phone (AppDates), on
 * November 30, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import android.graphics.Bitmap
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.ui.graphics.asImageBitmap
import com.lambda.campsite.R
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.QRCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.lambda.campsite.controller.*
import com.lambda.campsite.view.components.*
import com.lambda.campsite.view.theme.*
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.lambda.campsite.view.components.CampsiteMap
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.aspectRatio

/**
 * Published campsite details with live status and a link to the selected active lottery.
 * @param controller owns the campsite/calendar data and retry action.
 * @param lotteryController owns registration eligibility and live lottery status.
 * @param onBack returns to the retained search.
 * @param onLotteryClick opens the selected active lottery.
 * @param reviewController loads and posts written reviews for this campsite.
 * @param ratingController loads and saves this entrant's star rating.
 * @param onQrCodeClick opens the full-size QR code to share or save, or
 * `null` to leave the QR code section out.
 */
@Composable
fun CampsiteScreen(controller: CampsiteController, lotteryController: LotteryController, onBack: () -> Unit,
    onLotteryClick: (String) -> Unit = {}, reviewController: CampsiteReviewController? = null,
    ratingController: CampsiteRatingController? = null, onQrCodeClick: (() -> Unit)? = null) {
    val state by controller.state.collectAsStateWithLifecycle()
    val reviewState = reviewController?.state?.collectAsStateWithLifecycle()?.value
    val ratingState = ratingController?.state?.collectAsStateWithLifecycle()?.value
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        reviewController?.onResume()
        ratingController?.onResume()
    }
    CampsiteContent(state, controller::onRetry, onBack,
        lotteryStatus = { CampsiteLotteryBadge(lotteryController, showNoActiveHint = true) },
        ratingSection = {
            if (ratingController != null && ratingState != null) {
                CampsiteRatingSection(ratingState, ratingController::onRateRequested,
                    ratingController::onRetry)
            }
        },
        reviewSection = {
            if (reviewController != null && reviewState != null) {
                CampsiteReviewsSection(reviewState, reviewController::onReviewRequested,
                    reviewController::onRetry)
            }
        },
        qrSection = { campsite -> if (onQrCodeClick != null) CampsiteQrSection(campsite, onQrCodeClick) }) {
        CampsiteLotteryLinks(lotteryController, onLotteryClick)
    }
    val campsiteName = state.campsite?.name
    if (reviewController != null && reviewState != null && campsiteName != null) {
        CampsiteReviewSheet(campsiteName, reviewState,
            reviewController::onDraftChanged, reviewController::onDismiss,
            reviewController::onSubmit)
    }
    if (ratingController != null && ratingState != null && campsiteName != null) {
        CampsiteRatingSheet(campsiteName, ratingState,
            ratingController::onStarsSelected, ratingController::onDismiss,
            ratingController::onSubmit)
    }
}

/**
 * Figma photo hero and rounded reading panel. No stock imagery or invented campground data.
 * @param state published campsite/calendar or loading/error state.
 * @param onRetry retries failed reads.
 * @param onBack returns to search.
 * @param lotteryStatus optional live status under the campsite title.
 * @param ratingSection action to rate the campsite after a completed stay.
 * @param reviewSection written reviews after the rating summary.
 * @param qrSection the campsite's QR code, after its location.
 * @param lotterySection active-lottery navigation after the reading sections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampsiteContent(state: CampsiteUiState, onRetry: () -> Unit, onBack: () -> Unit,
    lotteryStatus: @Composable () -> Unit = {},
    ratingSection: @Composable () -> Unit = {},
    reviewSection: @Composable () -> Unit = {}, qrSection: @Composable (Campsite) -> Unit = {},
    lotterySection: @Composable () -> Unit) {
    StatusBarIconStyle(darkIcons = false)
    Scaffold(containerColor = ForestGreen, topBar = {
        TopAppBar(title = { Text(stringResource(R.string.campsite_header_title)) }, navigationIcon = {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.entrant_campsite_back)) }
        }, colors = TopAppBarDefaults.topAppBarColors(containerColor = ForestGreen,
            titleContentColor = Color.White, navigationIconContentColor = Color.White))
    }) { padding ->
        if (state.isLoading || state.error != null || state.campsite == null) {
            Surface(Modifier.fillMaxSize().padding(padding), color = Mint, contentColor = CampOnSurface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when {
                        state.isLoading -> { CircularProgressIndicator(); Text(stringResource(R.string.entrant_campsite_loading)) }
                        state.error == CampsiteDetailsError.LOAD_FAILED -> CampsiteLoadError(onRetry)
                        else -> Text(stringResource(R.string.entrant_campsite_not_available),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            }
        } else BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val minimumPanelHeight = (maxHeight - 168.dp).coerceAtLeast(0.dp)
            val camp = state.campsite
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    val photoUrl = state.photoUrl
                    // TalkBack names the photo's campsite, and skips the
                    // placeholder, which isn't a photo (US 04.03.01).
                    if (photoUrl != null && camp != null) AsyncImage(photoUrl,
                        contentDescription = stringResource(R.string.entrant_campsite_photo, camp.name),
                        modifier = Modifier.fillMaxWidth().height(168.dp), contentScale = ContentScale.Crop)
                    else Column(Modifier.fillMaxWidth().height(168.dp).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                        Icon(Icons.Outlined.Photo, null, Modifier.size(32.dp), tint = Mint)
                        Text(stringResource(R.string.entrant_campsite_photo_placeholder), style = MaterialTheme.typography.labelSmall, color = Mint)
                    }
                }
                item {
                    Surface(color = Mint, contentColor = CampOnSurface,
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)) {
                        Column(Modifier.fillMaxWidth().heightIn(min = minimumPanelHeight).padding(top = 12.dp, bottom = 24.dp)) {
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(camp.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                                CampsiteInfoRow(Icons.Outlined.LocationOn, camp.location)
                                CampsiteRating(camp.averageRating, camp.ratingCount)
                                lotteryStatus()
                            }
                            CampsiteDivider()
                            CampsiteReadingSection(stringResource(R.string.heading_about)) {
                                if (camp.description.isNotBlank()) Text(camp.description, style = MaterialTheme.typography.bodyMedium)
                                CampsiteInfoRow(Icons.Outlined.Person, stringResource(R.string.campsite_guests_details, camp.maxOccupancy))
                                if (camp.amenities.isNotEmpty()) {
                                    Text(stringResource(R.string.heading_amenities), style = MaterialTheme.typography.titleSmall, color = ForestGreen)
                                    CampsiteReadingTags(camp.amenities)
                                }
                            }
                            CampsiteReadingSection(stringResource(R.string.section_availability)) {
                                val dates = state.availability
                                if (dates == null) Text(stringResource(R.string.entrant_campsite_no_season), style = MaterialTheme.typography.bodyMedium)
                                else {
                                    val endFormat = AppDates.medium
                                    val startFormat = if (dates.seasonStart.year == dates.seasonEnd.year)
                                        DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()) else endFormat
                                    val range = stringResource(R.string.campsite_date_range,
                                        dates.seasonStart.format(startFormat), dates.seasonEnd.format(endFormat))
                                    CampsiteInfoRow(Icons.Outlined.Event, stringResource(R.string.campsite_available_dates, range))
                                    Text(stringResource(R.string.campsite_availability_hint), style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                                }
                            }
                            if (camp.pricePerNight != null || camp.rules.isNotBlank()) {
                                CampsiteReadingSection(stringResource(R.string.campsite_price_rules_heading)) {
                                    camp.pricePerNight?.let { Text(stringResource(R.string.price_per_night_format, it), style = MaterialTheme.typography.bodyMedium) }
                                    camp.rules.lineSequence().filter { it.isNotBlank() }.forEach { line ->
                                        Text(stringResource(R.string.campsite_rule_bullet, line.trim()), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                            if (camp.tags.isNotEmpty()) CampsiteReadingSection(stringResource(R.string.section_tags)) { CampsiteReadingTags(camp.tags) }
                            CampsiteDivider()
                            CampsiteReadingSection(stringResource(R.string.heading_location)) {
                                val latitude = camp.latitude
                                val longitude = camp.longitude
                                if (latitude != null && longitude != null) {
                                    CampsiteMap(latitude, longitude, camp.name,
                                        Modifier.fillMaxWidth().aspectRatio(364f / 180f).clip(RoundedCornerShape(12.dp)))
                                } else {
                                    Text(stringResource(R.string.entrant_no_map_location),
                                        style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                                }
                                Text(camp.location, style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
                            }
                            qrSection(camp)
                            CampsiteDivider()
                            CampsiteReadingSection(stringResource(R.string.campsite_ratings_heading)) {
                                CampsiteRating(camp.averageRating, camp.ratingCount)
                                ratingSection()
                            }
                            reviewSection()
                            Column(Modifier.padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { lotterySection() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CampsiteDivider() { HorizontalDivider(color = CampOutline) }

/**
 * The campsite's QR code, the same one the owner prints, drawn from its ID
 * (US 01.12.01, 02.02.01). An entrant can show it to a friend, who scans it
 * to open the campsite, or open it full size to share or save it.
 */
@Composable
private fun CampsiteQrSection(campsite: Campsite, onViewQrCode: () -> Unit) {
    val qr by produceState<Bitmap?>(null, campsite.id) {
        value = withContext(Dispatchers.Default) { QRCode.generate(campsite.id, 256) }
    }
    CampsiteReadingSection(stringResource(R.string.campsite_qr_title)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            qr?.let { bitmap ->
                Image(bitmap.asImageBitmap(), contentDescription = stringResource(R.string.owner_qr_preview, campsite.name),
                    modifier = Modifier.size(120.dp))
            }
            Text(stringResource(R.string.qr_scan_prompt), style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedButton(onClick = onViewQrCode, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.QrCode, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_view_qr_code))
        }
    }
}
