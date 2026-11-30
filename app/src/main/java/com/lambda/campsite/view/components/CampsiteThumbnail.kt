/*
 * Purpose: a small square campsite photo for lists and cards, with a photo
 * icon until the photo loads or when the campsite has none.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 30, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.view.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lambda.campsite.view.theme.CampField
import com.lambda.campsite.view.theme.CampSecondaryText

/**
 * A campsite's photo, cropped to a rounded square. It's decorative: the
 * campsite's name is always next to it.
 *
 * @param photoUrl the photo's download URL, or `null` for the icon.
 * @param size the square's side.
 */
@Composable
fun CampsiteThumbnail(photoUrl: String?, modifier: Modifier = Modifier, size: Dp = 56.dp) {
    Box(modifier.size(size).clip(RoundedCornerShape(10.dp)).background(CampField), contentAlignment = Alignment.Center) {
        if (photoUrl != null) AsyncImage(photoUrl, contentDescription = null, modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
        else Icon(Icons.Outlined.Photo, contentDescription = null, tint = CampSecondaryText, modifier = Modifier.size(size / 2.4f))
    }
}
