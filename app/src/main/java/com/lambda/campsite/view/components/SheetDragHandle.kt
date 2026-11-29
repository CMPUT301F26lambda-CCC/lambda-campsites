/*
 * Purpose: the drag handle for the app's bottom sheets. It looks like
 * Material's default handle, but the area you can tap is 48dp wide, the
 * minimum touch target size (US 04.01.01).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 28, 2026, after the Compose
 * accessibility checks flagged Material's 32dp-wide handle. It helped with
 * the Kotlin code and KDoc. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.view.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Material's sheet drag handle with 8dp of space on each side. The handle
 * still looks 32dp wide, but the sheet's expand, collapse and close actions
 * sit on an area 48dp wide, so TalkBack and touch can reach them.
 *
 * @param color the handle's colour, or `null` for Material's default.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetDragHandle(color: Color? = null) {
    val wider = Modifier.padding(horizontal = 8.dp)
    if (color == null) BottomSheetDefaults.DragHandle(modifier = wider)
    else BottomSheetDefaults.DragHandle(modifier = wider, color = color)
}
