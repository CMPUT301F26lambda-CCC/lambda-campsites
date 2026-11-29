/*
 * Purpose: Reads, posts and removes star ratings in Firestore for Flow 27.
 * Outstanding issues: None known. clean_up_campsite (#113) deletes the ratings
 * subcollection when a campsite is deleted.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Firestore rating repository, following the review repository; human
 * review is pending.
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki update the outstanding issues after #113 merged, and add myRating
 * for #111, on November 28, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.lambda.campsite.model.Rating
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.tasks.await

/** Firestore version of [CampsiteRatingRepository], one document per entrant and campsite. */
@OptIn(ExperimentalCoroutinesApi::class)
class FirestoreCampsiteRatingRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
) : CampsiteRatingRepository {
    private fun ratingCollection(campsiteId: String) =
        firestore.collection("campsites").document(campsiteId).collection("ratings")

    override fun ratings(campsiteId: String): Flow<List<Rating>> =
        auth.signedInUserId().flatMapLatest {
            ratingCollection(campsiteId).liveSnapshots().map { snapshot ->
                snapshot.documents.mapNotNull { document ->
                    RatingFields.fromMap(document.id, document.data.orEmpty())
                }.sortedByDescending(Rating::ratedAt)
            }
        }

    override fun myRating(campsiteId: String): Flow<Rating?> =
        auth.signedInUserId().flatMapLatest { uid ->
            ratingCollection(campsiteId).document(uid).liveSnapshots(MetadataChanges.INCLUDE)
                .transform { snapshot ->
                    val rating = snapshot.data?.let { RatingFields.fromMap(uid, it) }
                    // The cache can be empty just because it hasn't loaded yet, so
                    // "no rating" only counts once the server has answered.
                    if (rating != null || !snapshot.metadata.isFromCache) emit(rating)
                }
        }.distinctUntilChanged()

    override suspend fun rate(campsiteId: String, reservationId: String, stars: Int) {
        require(stars in RatingFields.MIN_STARS..RatingFields.MAX_STARS) {
            "A rating has to be 1 to 5 stars."
        }
        val uid = auth.signedInUserId().first()
        ratingCollection(campsiteId).document(uid)
            .set(RatingFields.forRate(reservationId, stars)).await()
    }

    override suspend fun remove(campsiteId: String, raterId: String) {
        // A write made before sign-in finishes would never be sent.
        auth.signedInUserId().first()
        ratingCollection(campsiteId).document(raterId).delete().await()
    }
}
