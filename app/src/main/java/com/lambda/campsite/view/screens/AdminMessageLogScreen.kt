/*
 * Purpose: shows every message across every conversation for the admin,
 * with each one's sender, recipient, text and time, and a search box to
 * filter by sender or recipient name (US 03.12.01, #50).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Sonnet 5 (Anthropic), used through Claude Code, helped
 * write this file in November 2026, following AdminCampsiteListScreen's
 * pattern.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminMessageLogController
import com.lambda.campsite.controller.MessageLogRow
import com.lambda.campsite.view.theme.CampSecondaryText

@Composable
fun AdminMessageLogScreen(
    controller: AdminMessageLogController,
    modifier: Modifier = Modifier,
) {
    val state by controller.state.collectAsStateWithLifecycle()
    AdminMessageLogScreen(
        rows = state.rows,
        query = state.query,
        onQueryChanged = controller::onQueryChanged,
        isLoading = state.isLoading,
        loadFailed = state.loadFailed,
        modifier = modifier,
    )
}

@Composable
fun AdminMessageLogScreen(
    rows: List<MessageLogRow>,
    query: String,
    onQueryChanged: (String) -> Unit,
    isLoading: Boolean = false,
    loadFailed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.admin_message_log_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(16.dp).semantics { heading() },
        )
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChanged,
            label = { Text(stringResource(R.string.admin_message_log_search_label)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        when {
            isLoading && rows.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            loadFailed && rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.admin_message_log_load_failed),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            rows.isEmpty() -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.admin_message_log_empty),
                    color = CampSecondaryText,
                )
            }
            else -> LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                items(rows, key = { it.id }) { row -> MessageLogRowItem(row) }
            }
        }
    }
}

@Composable
private fun MessageLogRowItem(row: MessageLogRow) {
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.admin_message_log_from, row.senderName),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                stringResource(R.string.admin_message_log_to, row.recipientName),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(row.text, style = MaterialTheme.typography.bodyMedium)
            Text(
                row.sentAt.toDate().toString(),
                style = MaterialTheme.typography.labelSmall,
                color = CampSecondaryText,
            )
        }
    }
}
