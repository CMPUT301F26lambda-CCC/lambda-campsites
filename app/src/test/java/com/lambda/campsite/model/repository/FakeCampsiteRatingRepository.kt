/*
 * Purpose: In-memory campsite ratings for controller tests.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 test fake, following the review fake; human review is pending.
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki add myRating for #111, on November 28, 2026. Sashreek Addanki
 * reviewed it.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Rating
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Sends live rating lists and can simulate an offline removal (US 01.13.01). */
class FakeCampsiteRatingRepository : CampsiteRatingRepository {
    private val stored = MutableStateFlow<Map<String, List<Rating>>>(emptyMap())

    /** When `true`, [remove] and [rate] throw as if the phone were offline. */
    var failWrites = false

    /** Every (campsiteId, raterId) pair passed to [remove], in order. */
    val removed = mutableListOf<Pair<String, String>>()

    /** The signed-in user, who [rate] rates as and [myRating] reads. */
    var myId = "entrant-1"

    override fun ratings(campsiteId: String): Flow<List<Rating>> =
        stored.map { it[campsiteId].orEmpty().sortedByDescending(Rating::ratedAt) }

    override fun myRating(campsiteId: String): Flow<Rating?> =
        stored.map { all -> all[campsiteId].orEmpty().firstOrNull { it.raterId == myId } }

    override suspend fun rate(campsiteId: String, reservationId: String, stars: Int) {
        require(stars in RatingFields.MIN_STARS..RatingFields.MAX_STARS) {
            "A rating has to be 1 to 5 stars."
        }
        if (failWrites) throw IOException("Offline")
        changeElsewhere(campsiteId, Rating(myId, reservationId, stars, Timestamp.now()))
    }

    override suspend fun remove(campsiteId: String, raterId: String) {
        if (failWrites) throw IOException("Offline")
        removed += campsiteId to raterId
        removeElsewhere(campsiteId, raterId)
    }

    /** Adds or changes a rating as though another device posted it. */
    fun changeElsewhere(campsiteId: String, rating: Rating) {
        stored.update { all ->
            val forSite = all[campsiteId].orEmpty()
                .filterNot { it.raterId == rating.raterId } + rating
            all + (campsiteId to forSite)
        }
    }

    /** Removes a rating as though an admin removed it on another device. */
    fun removeElsewhere(campsiteId: String, raterId: String) {
        stored.update { all ->
            all + (campsiteId to all[campsiteId].orEmpty().filterNot { it.raterId == raterId })
        }
    }
}
