/*
 * Purpose: Blocks a removed account from using the app and lets its owner
 * start a new anonymous profile (Flow 25, US 03.02.01).
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.lambda.campsite.R

/** Shown instead of navigation while the signed-in profile is removed. */
@Composable
fun RemovedProfileScreen(
    isDeleting: Boolean,
    deleteFailed: Boolean,
    onStartNewProfile: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(stringResource(R.string.removed_profile_title),
            style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.removed_profile_message),
            modifier = Modifier.padding(top = 16.dp, bottom = 24.dp),
            style = MaterialTheme.typography.bodyLarge)
        if (deleteFailed) {
            Text(stringResource(R.string.removed_profile_retry),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 16.dp))
        }
        Button(onClick = onStartNewProfile, enabled = !isDeleting) {
            if (isDeleting) CircularProgressIndicator()
            else Text(stringResource(R.string.removed_profile_start_new))
        }
    }
}
