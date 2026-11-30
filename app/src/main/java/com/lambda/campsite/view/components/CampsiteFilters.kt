/*
 * Purpose: This file contains the filter UI and is connected to
 * CampsiteFilterController through SearchScreen.kt.
 * The selections in filter are not applied until the user presses Apply filter.
 * Only then are the search results updated. Clear removes all applied filters.
 * This file does not filter the campsites itself. But there is also some additional
 * date validation in this file, besides the  validation in CampsiteFilterController.
 * Users cannot select a past date for check-in, and check-out must be at least one day
 * after check-in.(US 01.01.02), (US 01.01.03)
 * If the user changes check-in to the same date as check-out or a later date,
 * the check-out date is cleared.
 * It also contains MatchScoreBadge for the WOW factor match score (#71). It shows
 * a campsite's score, like "100% match", next to its lottery status on the search
 * results. The color shows how good the match is: dark green from 90%, light
 * green from 70%, and gray below that. The badge only displays the score;
 * MatchScore calculates it.
 * Outstanding issue- None
 */

/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, assisted Harmanjoth Kaur with improving code reusability by suggesting
 * an approach to reuse the same components across all three filters (Location,
 * Dates and Guests). It also helped with Kotlin code, syntax, refining KDoc comments,
 * and help in adding more validation checks including check-in & check-out date rules.
 * Harmanjoth Kaur reviewed the suggestion and implemented them.
*/

// Follow-up #174: Lalith Valluru, 2026-11-04. OpenAI GPT-6 through Codex assisted
// with the first allowed picker month; human review pending.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki read out the guest count as it changes and widen the sheet's drag
// handle touch target (#74, #80), and add the Nearby chip that opens the
// nearby map (WOW factor: map view), on November 28, 2026. Sashreek Addanki
// reviewed it.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki add the Lotteries chip on November 30, 2026. Sashreek Addanki
// reviewed it.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki give each chip its own picker on November 30, 2026: Location picks
// from the places the campsites are in instead of typing, Dates opens only the
// check-in and check-out days, and Guests picks a group size. Each one changes
// only its own filter. Sashreek Addanki reviewed it.
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki show dates as "Dec 14, 2026" on every phone (AppDates), on
// November 30, 2026. Sashreek Addanki reviewed it.
package com.lambda.campsite.view.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.RadioButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.lambda.campsite.controller.LocationChoice
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lambda.campsite.R
import com.lambda.campsite.view.theme.CampField
import com.lambda.campsite.view.theme.CampOutline
import com.lambda.campsite.view.theme.CampPositive
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.DeepGreen
import com.lambda.campsite.view.theme.ForestGreen
import com.lambda.campsite.view.theme.Mint
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material.icons.filled.Map


/**
 * The Location, Dates and Guests chips under the search bar (US 01.01.02).
 * A chip in use is highlighted and shows its value, like "Banff" or
 * "4 guests". Each chip opens its own picker.
 *
 * @param location the applied location filter, or blank for any location.
 * @param checkIn the applied check-in day, or `null` for any dates.
 * @param checkOut the applied check-out day, or `null` for any dates.
 * @param guests the applied number of guests, or `null` for any group size.
 * @param onLocationClick opens the Location picker.
 * @param onDatesClick opens the Dates picker.
 * @param onGuestsClick opens the Guests picker.
 * @param onNearbyClick opens the nearby map from a Nearby chip before the
 *   filters, or `null` for no Nearby chip (WOW factor: map view).
 */
@Composable
fun CampsiteFilterChips(
    location: String,
    checkIn: LocalDate?,
    checkOut: LocalDate?,
    guests: Int?,
    onLocationClick: () -> Unit,
    onDatesClick: () -> Unit,
    onGuestsClick: () -> Unit,
    modifier: Modifier = Modifier,
    onNearbyClick: (() -> Unit)? = null,
    onLotteriesClick: (() -> Unit)? = null,
    lotteriesSelected: Boolean = false,
) {
    val shortDate = remember { DateTimeFormatter.ofPattern("MMM d") }
    val locationLabel = stringResource(R.string.flow15_location)
    val datesLabel = stringResource(R.string.flow15_dates)
    val guestsLabel = stringResource(R.string.flow15_guests)
    Row(
        modifier = modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onNearbyClick != null) NearbyChip(onNearbyClick)
        FilterDropDownChip(
            text = location.ifBlank { locationLabel },
            name = locationLabel,
            selected = location.isNotBlank(),
            onClick = onLocationClick,
        )
        FilterDropDownChip(
            text = when {
                checkIn != null && checkOut != null ->
                    stringResource(R.string.flow15_date_range, checkIn.format(shortDate), checkOut.format(shortDate))
                checkIn != null -> stringResource(R.string.flow15_from_date, checkIn.format(shortDate))
                checkOut != null -> stringResource(R.string.flow15_until_date, checkOut.format(shortDate))
                else -> datesLabel
            },
            name = datesLabel,
            selected = checkIn != null || checkOut != null,
            onClick = onDatesClick,
        )
        FilterDropDownChip(
            text = guests?.let { pluralStringResource(R.plurals.flow15_guest_count, it, it) } ?: guestsLabel,
            name = guestsLabel,
            selected = guests != null,
            onClick = onGuestsClick,
        )
        // Opens its own list of lotteries, not the Filters sheet.
        if (onLotteriesClick != null) {
            val lotteriesLabel = stringResource(R.string.entrant_lotteries_chip)
            FilterDropDownChip(
                text = lotteriesLabel,
                name = lotteriesLabel,
                selected = lotteriesSelected,
                onClick = onLotteriesClick,
                description = stringResource(R.string.entrant_lotteries_chip_description),
            )
        }
    }
}
/** The chip that opens the nearby map. It's a button, not a filter, so it has no drop-down arrow. */
@Composable
private fun NearbyChip(onClick: () -> Unit) {
    val description = stringResource(R.string.nearby_chip_description)
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(R.string.nearby_chip)) },
        leadingIcon = { Icon(Icons.Default.Map, null, Modifier.size(18.dp)) },
        shape = RoundedCornerShape(8.dp),
        colors = AssistChipDefaults.assistChipColors(
            containerColor = CampPositive,
            labelColor = DeepGreen,
            leadingIconContentColor = DeepGreen,
        ),
        border = AssistChipDefaults.assistChipBorder(enabled = true, borderColor = ForestGreen),
        modifier = Modifier.semantics { contentDescription = description },
    )
}

// Draws one filter chip. All three chips (Location, Dates and Guests) look and
// behave the same, with only the text and selected state changing, so this
// function will be reused 3 times(Code Reusability
/**
 * One chip with a drop-down arrow. [name] tells TalkBack which filter it
 * opens, unless [description] says what it opens instead.
 */
@Composable
private fun FilterDropDownChip(text: String, name: String, selected: Boolean, onClick: () -> Unit,
    description: String? = null) {
    // TalkBack reads "Open filters, Location" or "Open filters, Location: Banff".
    val spoken = description ?: stringResource(R.string.flow15_open_filters, if (selected) "$name: $text" else name)
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp)) },
        shape = RoundedCornerShape(8.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = CampField,
            labelColor = DeepGreen,
            iconColor = DeepGreen,
            selectedContainerColor = CampPositive,
            selectedLabelColor = DeepGreen,
            selectedTrailingIconColor = DeepGreen,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = CampOutline,
            selectedBorderColor = ForestGreen,
        ),
        modifier = Modifier
            .semantics { contentDescription = spoken },
    )
}

/**
 * A filter picker's bottom sheet: its title, then [content].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { SheetDragHandle() },
        containerColor = CampSurfaceHigh,
        contentColor = DeepGreen,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}

/**
 * The Location picker (US 01.01.02): every place the search results are
 * in, with how many campsites are there. Tapping a place applies it straight
 * away, and Any location clears it, so the entrant never has to type one.
 *
 * @param choices the places to pick from, by name.
 * @param selected the applied location, or blank for any location.
 * @param onSelect called with the picked place, or blank for any location.
 * @param onDismiss called when the sheet closes without a pick.
 */
@Composable
fun LocationFilterSheet(choices: List<LocationChoice>, selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    FilterSheet(stringResource(R.string.flow15_location), onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.selectableGroup()) {
            PickerRow(stringResource(R.string.flow15_any_location), null, selected.isBlank()) { onSelect("") }
            choices.forEach { choice ->
                PickerRow(choice.location, pluralStringResource(R.plurals.flow15_location_count, choice.count, choice.count),
                    choice.location.equals(selected, ignoreCase = true)) { onSelect(choice.location) }
            }
        }
        if (choices.isEmpty()) Text(stringResource(R.string.flow15_no_locations),
            style = MaterialTheme.typography.bodyMedium, color = CampSecondaryText)
    }
}

/** One radio-button row: a choice and an optional detail under it. */
@Composable
private fun PickerRow(title: String, detail: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) CampPositive else CampField)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.labelMedium, color = CampSecondaryText)
        }
    }
}

/**
 * The Dates picker (US 01.01.02): check-in and check-out days, each from a
 * calendar. The days stay a draft until Apply filter, and Clear empties
 * them. Check-in can't be in the past, and check-out must come after it.
 *
 * @param checkIn the applied check-in day, or `null` for any dates.
 * @param checkOut the applied check-out day, or `null` for any dates.
 * @param onApply called with the picked check-in and check-out days.
 * @param onClear called when the entrant presses Clear.
 * @param onDismiss called when the sheet closes without applying.
 */
@Composable
fun DatesFilterSheet(
    checkIn: LocalDate?,
    checkOut: LocalDate?,
    onApply: (checkIn: LocalDate?, checkOut: LocalDate?) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var checkInDay by rememberSaveable { mutableStateOf(checkIn?.toEpochDay()) }
    var checkOutDay by rememberSaveable { mutableStateOf(checkOut?.toEpochDay()) }
    var pickingCheckIn by rememberSaveable { mutableStateOf(false) }
    var pickingCheckOut by rememberSaveable { mutableStateOf(false) }
    val draftCheckIn = checkInDay?.let(LocalDate::ofEpochDay)
    val draftCheckOut = checkOutDay?.let(LocalDate::ofEpochDay)
    val formatter = remember { AppDates.medium }

    FilterSheet(stringResource(R.string.flow15_dates), onDismiss) {
        DateField(
            label = stringResource(R.string.flow15_check_in),
            value = draftCheckIn?.format(formatter),
            onClick = { pickingCheckIn = true },
        )
        DateField(
            label = stringResource(R.string.flow15_check_out),
            value = draftCheckOut?.format(formatter),
            onClick = { pickingCheckOut = true },
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TextButton(
                onClick = {
                    checkInDay = null
                    checkOutDay = null
                    onClear()
                },
                modifier = Modifier.heightIn(min = 52.dp),
            ) {
                Text(stringResource(R.string.flow15_clear), color = DeepGreen)
            }
            Button(
                onClick = { onApply(draftCheckIn, draftCheckOut) },
                colors = ButtonDefaults.buttonColors(containerColor = ForestGreen, contentColor = Mint),
                shape = RoundedCornerShape(50),
                modifier = Modifier.weight(1f).heightIn(min = 52.dp),
            ) {
                Text(stringResource(R.string.flow15_apply))
            }
        }
    }
    // To prevent users from choosing a check-in date in the past
    // and to ensure that the check-in date comes before the check-out date.
    if (pickingCheckIn) {
        StayDateDialog(
            initial = draftCheckIn,
            earliest = LocalDate.now(),
            onDismiss = { pickingCheckIn = false },
            onConfirm = { day ->
                checkInDay = day.toEpochDay()
                if (draftCheckOut != null && !draftCheckOut.isAfter(day)) checkOutDay = null
                pickingCheckIn = false
            },
        )
    }
    // To prevent users from selecting the same check-in and check-out date.
    // The check-out date must be at least one day after the check-in date.
    if (pickingCheckOut) {
        StayDateDialog(
            initial = draftCheckOut,
            earliest = (draftCheckIn ?: LocalDate.now()).plusDays(1),
            onDismiss = { pickingCheckOut = false },
            onConfirm = { day ->
                checkOutDay = day.toEpochDay()
                pickingCheckOut = false
            },
        )
    }
}

/** The group sizes the Guests picker offers before "10+". */
private const val GUEST_CHOICES = 10

/**
 * The Guests picker (US 01.01.02): Any, or a group size from 1 to 9, or
 * 10+. Tapping one applies it straight away. A size shows campsites that
 * hold at least that many people.
 *
 * @param guests the applied number of guests, or `null` for any group size.
 * @param onSelect called with the picked group size, or `null` for any.
 * @param onDismiss called when the sheet closes without a pick.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GuestsFilterSheet(guests: Int?, onSelect: (Int?) -> Unit, onDismiss: () -> Unit) {
    FilterSheet(stringResource(R.string.flow15_guests), onDismiss) {
        Text(stringResource(R.string.flow15_guests_question), style = MaterialTheme.typography.bodyMedium,
            color = CampSecondaryText)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.selectableGroup(),
        ) {
            GuestChoice(stringResource(R.string.flow15_any_guests), stringResource(R.string.flow15_any_guests_description),
                guests == null) { onSelect(null) }
            (1 until GUEST_CHOICES).forEach { size ->
                GuestChoice(size.toString(), pluralStringResource(R.plurals.flow15_guest_count, size, size),
                    guests == size) { onSelect(size) }
            }
            GuestChoice(stringResource(R.string.flow15_guests_or_more, GUEST_CHOICES),
                pluralStringResource(R.plurals.flow15_guest_count, GUEST_CHOICES, GUEST_CHOICES),
                guests != null && guests >= GUEST_CHOICES) { onSelect(GUEST_CHOICES) }
        }
    }
}

/** One group size: a selectable chip TalkBack reads as, say, "4 guests". */
@Composable
private fun GuestChoice(label: String, spoken: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.titleMedium) },
        shape = RoundedCornerShape(12.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = CampField,
            labelColor = DeepGreen,
            selectedContainerColor = CampPositive,
            selectedLabelColor = DeepGreen,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = CampOutline,
            selectedBorderColor = ForestGreen,
        ),
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken },
    )
}

/** The rounded box the date and guests fields share, matching the text field above them. */
@Composable
private fun FieldBox(onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val border = BorderStroke(1.dp, CampOutline)
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 64.dp)
        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = CampField, border = border) {
            Row(rowModifier, verticalAlignment = Alignment.CenterVertically, content = content)
        }
    } else {
        Surface(shape = shape, color = CampField, border = border) {
            Row(rowModifier, verticalAlignment = Alignment.CenterVertically, content = content)
        }
    }
}

@Composable
private fun DateField(label: String, value: String?, onClick: () -> Unit) {
    val selectDate = stringResource(R.string.flow15_select_date)
    FieldBox(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = CampSecondaryText)
            Text(
                text = value ?: selectDate,
                style = MaterialTheme.typography.bodyLarge,
                color = if (value == null) CampSecondaryText else DeepGreen,
            )
        }
        Icon(Icons.Outlined.CalendarMonth, null, tint = DeepGreen, modifier = Modifier.padding(end = 8.dp))
    }
}

/**
 * Picks one day in a calendar pop-up. Days before [earliest] are greyed out,
 * which is how check-in stays from today onwards and check-out stays after
 * check-in. OK is disabled until a day is picked, and [initial] is only
 * pre-selected if it's still allowed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StayDateDialog(
    initial: LocalDate?,
    earliest: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val earliestMillis = remember(earliest) { earliest.toUtcMillis() }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial?.takeIf { !it.isBefore(earliest) }?.toUtcMillis(),
        initialDisplayedMonthMillis = (initial?.takeIf { !it.isBefore(earliest) } ?: earliest).toUtcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= earliestMillis
        },
    )
    val picked = pickerState.selectedDateMillis?.toLocalDate()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picked?.let(onConfirm) }, enabled = picked != null) {
                Text(stringResource(R.string.flow15_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.flow15_cancel)) }
        },
    ) {
        DatePicker(state = pickerState, showModeToggle = false)
    }
}


// UTC is used as a consistent reference when converting dates
// it prevents date shifts across time zones.
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/**
 * The match score pill shown next to a campsite's lottery status (#71),
 * like "100% match". Its colour shows how good the match is: dark green from
 * 90%, light green from 70%, and grey below that.
 *
 * @param score the campsite's match score, from 0 to 100.
 */
@Composable
fun MatchScoreBadge(score: Int) {
    val (background, text) = when {
        score >= 90 -> ForestGreen to Mint
        score >= 70 -> CampPositive to DeepGreen
        else -> CampField to CampSecondaryText
    }
    Surface(
        color = background,
        contentColor = text,
        shape = RoundedCornerShape(8.dp),
    ) {
        Text(
            text = stringResource(R.string.match_score, score),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
}
