/*
 * Purpose: one entrant's star rating for a campsite they stayed at.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 rating model and its KDoc; human review is pending.
 */
package com.lambda.campsite.model

import com.google.firebase.Timestamp

/**
 * One entrant's star rating for a campsite (US 01.13.01).
 *
 * Only an entrant with a completed stay at the campsite can rate it, and only
 * an admin removes a rating that breaks the app's policy (US 03.09.01). The
 * rater's ID is the rating document ID, so rating again replaces the old
 * stars and each entrant holds at most one rating per campsite.
 *
 * @property raterId the entrant's Firebase Auth user ID.
 * @property reservationId the completed stay at this campsite that permits
 *   the rating.
 * @property stars the stars given, from 1 to 5.
 * @property ratedAt the server time of the latest rating.
 */
data class Rating(
    val raterId: String,
    val reservationId: String,
    val stars: Int,
    val ratedAt: Timestamp,
)
