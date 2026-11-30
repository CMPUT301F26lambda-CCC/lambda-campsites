/*
 * Purpose: unit tests for Lottery.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * these tests in November 2026. It helped with the test cases and the Kotlin
 * syntax. Sashreek Addanki reviewed them.
 * #169 follow-up, 2026-11-04: Raghav Sethi. GLM 5.3 Flash (Z.ai), through OpenCode,
 * helped write the [Lottery.lastDayToJoin] tests; human review pending.
 * Issue #194: DeepSeek V4.1 Flash Free (DeepSeek), through OpenCode, helped test
 * multi-owner membership and the co-owner edit lock; human review pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki change the close-during-the-day test to expect that same day, and
 * add the draw-now case, on November 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.model

import com.google.firebase.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for [Lottery]: the registration window, the waiting-list limit and
 * the dates (US 01.02.01, 02.04.03, 02.04.04, 02.04.07).
 */
class LotteryTest {

    // Registration runs from May 1 at 9:00 to June 1 at 9:00, Edmonton time,
    // and winners stay between July 1 and 31.
    private val lottery = Lottery(
        id = "lottery-1",
        ownerId = "owner-1",
        name = "Moose Lake, July 2027",
        campsiteIds = listOf("campsite-1"),
        registrationOpens = time("2027-05-01T09:00"),
        registrationCloses = time("2027-06-01T09:00"),
        stayStart = date("2027-07-01"),
        stayEnd = date("2027-07-31"),
        numberOfWinners = 10,
    )

    @Test
    fun `registration is open between its opening and closing times`() {
        assertTrue(lottery.isRegistrationOpen(time("2027-05-15T12:00")))
    }

    @Test
    fun `registration is open from the moment it opens`() {
        assertTrue(lottery.isRegistrationOpen(time("2027-05-01T09:00")))
    }

    @Test
    fun `registration isn't open before it opens`() {
        assertFalse(lottery.isRegistrationOpen(time("2027-04-30T12:00")))
    }

    @Test
    fun `registration is closed from the moment it closes`() {
        assertFalse(lottery.isRegistrationOpen(time("2027-06-01T09:00")))
    }

    @Test
    fun `registration isn't open once the lottery is cancelled`() {
        val cancelled = lottery.copy(status = LotteryStatus.ENDED)

        assertFalse(cancelled.isRegistrationOpen(time("2027-05-15T12:00")))
    }

    @Test
    fun `a waiting list with no limit always has space`() {
        assertTrue(lottery.copy(entryCount = 500).hasSpace())
    }

    @Test
    fun `a waiting list under its limit has space`() {
        assertTrue(lottery.copy(capacity = 20, entryCount = 19).hasSpace())
    }

    @Test
    fun `a full waiting list has no space`() {
        assertFalse(lottery.copy(capacity = 20, entryCount = 20).hasSpace())
    }

    @Test
    fun `dates in order are valid`() {
        assertTrue(lottery.validateDates(EDMONTON))
    }

    @Test
    fun `registration that closes before it opens is invalid`() {
        val backwards = lottery.copy(registrationCloses = time("2027-04-01T09:00"))

        assertFalse(backwards.validateDates(EDMONTON))
    }

    @Test
    fun `a stay that ends the day it starts is invalid`() {
        assertFalse(lottery.copy(stayEnd = date("2027-07-01")).validateDates(EDMONTON))
    }

    @Test
    fun `registration that closes after the stay starts is invalid`() {
        val late = lottery.copy(registrationCloses = time("2027-07-01T09:00"))

        assertFalse(late.validateDates(EDMONTON))
    }

    @Test
    fun `a lottery shows as upcoming before registration opens`() {
        assertEquals(LotteryStatus.UPCOMING, lottery.statusAt(time("2027-04-30T12:00")))
    }

    @Test
    fun `a lottery shows as open once registration opens`() {
        assertEquals(LotteryStatus.OPEN, lottery.statusAt(time("2027-05-15T12:00")))
    }

    @Test
    fun `a drawn lottery shows as drawn`() {
        val drawn = lottery.copy(status = LotteryStatus.DRAWN)

        assertEquals(LotteryStatus.DRAWN, drawn.statusAt(time("2027-06-01T09:05")))
    }

    @Test
    fun `the last join day is the calendar day before the stored close timestamp`() {
        // The app saves registration as closing at midnight after the final
        // join day, so May 31 is the last day joining stays open (US 01.02.01).
        assertEquals(
            date("2027-05-31"),
            lottery.copy(registrationCloses = time("2027-06-01T00:00")).lastDayToJoin(EDMONTON),
        )
    }

    @Test
    fun `a close during the day reports that day as the last join day`() {
        // Joining stays open until 9 am on June 1, so June 1 is still a day
        // an entrant can join.
        assertEquals(
            date("2027-06-01"),
            lottery.lastDayToJoin(EDMONTON),
        )
    }

    @Test
    fun `closing registration early to draw shows the day it closed, not the day before`() {
        // Draw now stores the moment the owner pressed it. Opened Nov 30 and
        // closed early later that day must never read as closing on Nov 29.
        val drawnEarly = lottery.copy(
            registrationOpens = time("2026-11-30T00:00"),
            registrationCloses = time("2026-11-30T17:10"),
            status = LotteryStatus.DRAWN,
        )
        assertEquals(date("2026-11-30"), drawnEarly.lastDayToJoin(EDMONTON))
    }

    @Test
    fun `the creator owns a lottery saved before owner lists existed`() {
        // Old documents only store ownerId; the model treats the creator as
        // the only owner (US 02.04.08).
        assertTrue(lottery.isOwnedBy("owner-1"))
    }

    @Test
    fun `a listed co-owner owns the lottery`() {
        val shared = lottery.copy(ownerIds = listOf("owner-1", "owner-2"))

        assertTrue(shared.isOwnedBy("owner-2"))
    }

    @Test
    fun `someone who isn't a listed owner doesn't own the lottery`() {
        val shared = lottery.copy(ownerIds = listOf("owner-1", "owner-2"))

        assertFalse(shared.isOwnedBy("entrant-1"))
    }

    @Test
    fun `changing the owner list after entrants joined is locked`() {
        // Entrants joined a lottery covering these owners' campsites, so a
        // co-owner can't be dropped once registration is under way (US 02.04.06).
        val stored = lottery.copy(ownerIds = listOf("owner-1", "owner-2"), entryCount = 3)
        val proposed = stored.copy(ownerIds = listOf("owner-1"))

        assertEquals(LotteryEditRestriction.LOCKED_FIELDS_CHANGED, proposed.editRestriction(stored))
    }

    private fun date(text: String): LocalDate = LocalDate.parse(text)

    /** A time like "2027-05-01T09:00" in Edmonton. */
    private fun time(text: String): Timestamp =
        Timestamp(LocalDateTime.parse(text).atZone(EDMONTON).toInstant())

    private companion object {
        val EDMONTON: ZoneId = ZoneId.of("America/Edmonton")
    }
}
