/*
 * Purpose: the Home "Lotteries" sheet. It lists every lottery an entrant can
 * join now with its campsites, and lets them pick one campsite to see only
 * its lotteries, or show only lotteries with more than one campsite
 * (US 01.01.06, 02.04.02).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 30, 2026. Sashreek Addanki
 * reviewed it.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki show dates as "Dec 14, 2026" on every phone (AppDates), on
 * November 30, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.lambda.campsite.R
import com.lambda.campsite.controller.OpenLotteriesUiState
import com.lambda.campsite.controller.OpenLotteryItem
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.view.theme.CampField
import com.lambda.campsite.view.theme.CampSecondaryText
import com.lambda.campsite.view.theme.CampSurfaceHigh
import com.lambda.campsite.view.theme.DeepGreen
import com.lambda.campsite.view.theme.ForestGreen
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * The Lotteries sheet over Home.
 *
 * @param state the lotteries and the entrant's choices.
 * @param onCampsiteSelected picks a campsite, or `null` for any campsite.
 * @param onMultiCampsiteOnlyChange turns "More than one campsite" on or off.
 * @param onRetry loads the lotteries again after a failure.
 * @param onLotteryClick opens a lottery, under one of its campsites.
 * @param onDismiss closes the sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenLotteriesSheet(
    state: OpenLotteriesUiState,
    onCampsiteSelected: (String?) -> Unit,
    onMultiCampsiteOnlyChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onLotteryClick: (campsiteId: String, lotteryId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { SheetDragHandle() },
        containerColor = CampSurfaceHigh,
        contentColor = DeepGreen,
    ) {
        OpenLotteriesContent(state, onCampsiteSelected, onMultiCampsiteOnlyChange, onRetry, onLotteryClick)
    }
}

/** The sheet's content, split out so UI tests can show it without a sheet. */
@Composable
fun OpenLotteriesContent(
    state: OpenLotteriesUiState,
    onCampsiteSelected: (String?) -> Unit,
    onMultiCampsiteOnlyChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onLotteryClick: (campsiteId: String, lotteryId: String) -> Unit,
) {
    val lastDay = remember { AppDates.medium }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
        contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(stringResource(R.string.entrant_lotteries_title), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() })
        }
        item { CampsitePicker(state.campsiteChoices, state.selectedCampsite, onCampsiteSelected) }
        item {
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(state.multiCampsiteOnly, role = Role.Switch, onValueChange = onMultiCampsiteOnlyChange)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.entrant_lotteries_multi_only), Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge)
                Switch(checked = state.multiCampsiteOnly, onCheckedChange = null)
            }
        }
        when {
            state.isLoading -> item { CircularProgressIndicator(color = ForestGreen) }
            state.loadFailed -> item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.entrant_lotteries_load_failed),
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    Button(onClick = onRetry) { Text(stringResource(R.string.retry_button)) }
                }
            }
            state.visible.isEmpty() -> item {
                Text(stringResource(R.string.entrant_lotteries_empty), color = CampSecondaryText,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            else -> items(state.visible, key = { it.lottery.id }) { item ->
                LotteryRow(item, item.lottery.lastDayToJoin().format(lastDay)) {
                    onLotteryClick(state.campsiteToOpen(item), item.lottery.id)
                }
            }
        }
    }
}

/** The campsite drop-down: "Any campsite", then every campsite in an open lottery. */
@Composable
private fun CampsitePicker(choices: List<Campsite>, selected: Campsite?, onSelected: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val any = stringResource(R.string.entrant_lotteries_any_campsite)
    Box {
        OutlinedCard(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp), colors = CardDefaults.outlinedCardColors(containerColor = CampField)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.entrant_lotteries_campsite_label), style = MaterialTheme.typography.labelMedium)
                    Text(selected?.name ?: any, style = MaterialTheme.typography.bodyLarge)
                }
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(any) }, onClick = { onSelected(null); expanded = false })
            choices.forEach { campsite ->
                DropdownMenuItem(text = { Text(campsite.name) }, onClick = { onSelected(campsite.id); expanded = false })
            }
        }
    }
}

/** One lottery: its name, its campsites and the last day to join. */
@Composable
private fun LotteryRow(item: OpenLotteryItem, lastDay: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CampField)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(item.lottery.name, style = MaterialTheme.typography.titleMedium)
                Text(item.campsites.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodyMedium,
                    color = CampSecondaryText)
                Text(stringResource(R.string.entrant_lotteries_join_until, lastDay),
                    style = MaterialTheme.typography.labelMedium)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}
