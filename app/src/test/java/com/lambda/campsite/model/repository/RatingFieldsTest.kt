/*
 * Purpose: Checks the Firestore field mapping for star ratings.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * these Flow 27 field-mapping tests; human review is pending.
 */
package com.lambda.campsite.model.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Model-layer tests for the rating fields used by US 01.13.01 and 03.09.01. */
class RatingFieldsTest {
    @Test fun `rate uses server time and the completed reservation reference`() {
        val fields = RatingFields.forRate("stay-1", 4)
        assertEquals("stay-1", fields[RatingFields.RESERVATION_ID])
        assertEquals(4, fields[RatingFields.STARS])
        assertTrue(fields[RatingFields.RATED_AT] is FieldValue)
    }

    @Test fun `valid rating document is read back`() {
        val rating = RatingFields.fromMap("entrant-1", mapOf(
            "reservationId" to "stay-1", "stars" to 5L, "ratedAt" to Timestamp(1, 0)))
        assertEquals("entrant-1", rating?.raterId)
        assertEquals("stay-1", rating?.reservationId)
        assertEquals(5, rating?.stars)
        assertEquals(Timestamp(1, 0), rating?.ratedAt)
    }

    @Test fun `stars outside one to five are refused`() {
        for (stars in listOf(0L, 6L)) {
            assertNull(RatingFields.fromMap("entrant-1", mapOf(
                "reservationId" to "stay-1", "stars" to stars, "ratedAt" to Timestamp(1, 0))))
        }
    }

    @Test fun `incomplete rating document is ignored`() {
        assertNull(RatingFields.fromMap("entrant-1", mapOf(
            "reservationId" to "stay-1", "stars" to 3L)))
        assertNull(RatingFields.fromMap("entrant-1", mapOf(
            "reservationId" to "", "stars" to 3L, "ratedAt" to Timestamp(1, 0))))
        assertNull(RatingFields.fromMap("entrant-1", mapOf(
            "stars" to 3L, "ratedAt" to Timestamp(1, 0))))
    }
}
