/*
 * Purpose: Converts campsite ratings to and from Firestore fields.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 field mapping, following CampsiteReviewFields; human review
 * is pending.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.lambda.campsite.model.Rating

/** Firestore fields for `campsites/{id}/ratings/{raterId}` (US 01.13.01). */
object RatingFields {
    const val RESERVATION_ID = "reservationId"
    const val STARS = "stars"
    const val RATED_AT = "ratedAt"

    /** The lowest and highest stars a rating can hold (US 01.13.01). */
    const val MIN_STARS = 1
    const val MAX_STARS = 5

    /** The server fills in the rating time for a new or replaced rating. */
    fun forRate(reservationId: String, stars: Int): Map<String, Any> = mapOf(
        RESERVATION_ID to reservationId,
        STARS to stars,
        RATED_AT to FieldValue.serverTimestamp(),
    )

    /** Reads a valid rating or returns `null` for an incomplete document. */
    fun fromMap(raterId: String, fields: Map<String, Any?>): Rating? {
        val reservationId = fields[RESERVATION_ID] as? String ?: return null
        val stars = (fields[STARS] as? Number)?.toInt() ?: return null
        val ratedAt = fields[RATED_AT] as? Timestamp ?: return null
        if (reservationId.isBlank() || stars !in MIN_STARS..MAX_STARS) return null
        return Rating(raterId, reservationId, stars, ratedAt)
    }
}
