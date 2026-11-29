/*
 * Purpose: The model-layer interface for reading, posting and removing
 * campsite star ratings.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 rating repository contract; human review is pending.
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add myRating for #111, on November 28, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Rating
import kotlinx.coroutines.flow.Flow

/** Star ratings for one campsite, independent of its written reviews (US 01.13.01). */
interface CampsiteRatingRepository {

    /** Every posted rating for [campsiteId], newest first, updated when one changes. */
    fun ratings(campsiteId: String): Flow<List<Rating>>

    /**
     * This device's own rating for [campsiteId], or `null` if it hasn't rated
     * it yet (US 01.13.01). Sent again whenever it changes, so the rating
     * sheet can show the stars it already gave.
     */
    fun myRating(campsiteId: String): Flow<Rating?>

    /**
     * Rates the campsite with this device's own completed [reservationId],
     * from 1 to 5 stars. The document ID is the rater, so rating again
     * replaces this entrant's earlier stars. Firestore rules enforce the
     * completed stay, the identity and the star bounds.
     *
     * @throws IllegalArgumentException if [stars] isn't from 1 to 5.
     * @throws Exception if the write is denied or the device is offline.
     */
    suspend fun rate(campsiteId: String, reservationId: String, stars: Int)

    /**
     * Removes the rating [raterId] left at this campsite (US 03.09.01). The
     * `updateRatingStats` Cloud Function then takes its stars out of the
     * campsite's average. Firestore rules let only admins delete a rating.
     *
     * @throws Exception if the write is denied or the device is offline.
     */
    suspend fun remove(campsiteId: String, raterId: String)
}
