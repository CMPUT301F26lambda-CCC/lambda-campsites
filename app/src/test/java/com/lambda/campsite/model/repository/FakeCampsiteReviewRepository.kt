/*
 * Purpose: In-memory campsite reviews for controller tests.
 * Outstanding issues: None known.
 * AI use: GPT-6 (OpenAI), through Codex, assisted Sreeman Reddy with this
 * Flow 17 test fake. Human review is pending.
 * Flow 27 (#196): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add the admin's removal recording; human review is pending.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.Timestamp
import com.lambda.campsite.model.CampsiteReview
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Sends live review lists and can simulate an offline post or removal (US 01.13.02). */
class FakeCampsiteReviewRepository(private val myUserId: String = "entrant-1") : CampsiteReviewRepository {
    private val stored = MutableStateFlow<Map<String, List<CampsiteReview>>>(emptyMap())
    /** Simulates a temporary save failure. */
    var failSaves = false

    /** When `true`, [remove] throws as if the phone were offline. */
    var failRemovals = false

    /** Every (campsiteId, reviewerId) pair passed to [remove], in order. */
    val removed = mutableListOf<Pair<String, String>>()

    override fun reviews(campsiteId: String): Flow<List<CampsiteReview>> =
        stored.map { it[campsiteId].orEmpty().sortedByDescending(CampsiteReview::postedAt) }

    override suspend fun post(campsiteId: String, reservationId: String, text: String) {
        if (failSaves) throw IOException("Offline")
        val review = CampsiteReview(myUserId, reservationId, text.trim(), Timestamp.now())
        stored.update { all ->
            val forSite = all[campsiteId].orEmpty().filterNot { it.reviewerId == myUserId } + review
            all + (campsiteId to forSite)
        }
    }

    override suspend fun remove(campsiteId: String, reviewerId: String) {
        if (failRemovals) throw IOException("Offline")
        removed += campsiteId to reviewerId
        removeElsewhere(campsiteId, reviewerId)
    }

    /** Adds or changes a review as though another device posted it. */
    fun changeElsewhere(campsiteId: String, review: CampsiteReview) {
        stored.update { all ->
            all + (campsiteId to (all[campsiteId].orEmpty().filterNot {
                it.reviewerId == review.reviewerId
            } + review))
        }
    }

    /** Removes a review as though an admin removed it on another device. */
    fun removeElsewhere(campsiteId: String, reviewerId: String) {
        stored.update { all ->
            all + (campsiteId to all[campsiteId].orEmpty().filterNot { it.reviewerId == reviewerId })
        }
    }
}
