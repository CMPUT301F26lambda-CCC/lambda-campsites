/*
 * Purpose: the model layer's interface for lotteries and their waiting lists.
 * Controllers depend on it instead of Firestore, so tests can use
 * FakeLotteryRepository.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in November 2026, following the pattern in CampsiteRepository. It
 * helped with the Kotlin code, syntax and KDoc. Sashreek Addanki reviewed it.
 */
// Follow-up #172: Lalith Valluru, 2026-11-04. OpenAI GPT-6 (OpenAI), through Codex,
// assisted with edit guards, race handling and merge preservation. Human review pending.
// Issue #194: DeepSeek V4.1 Flash Free (DeepSeek), through OpenCode, helped document
// multi-owner lotteries; human review pending.
// Outstanding issues: manual TalkBack review and rules deployment remain pending.
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek Addanki
// add openLotteries for the Home Lotteries list on November 30, 2026. Sashreek
// Addanki reviewed it.
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryEntry
import kotlinx.coroutines.flow.Flow

/**
 * Loads and saves lotteries and their waiting lists.
 *
 * Controllers depend on this interface, never on a particular version of it.
 * The app uses [FirestoreLotteryRepository], and unit tests use
 * `FakeLotteryRepository`.
 */
interface LotteryRepository {

    /**
     * The lottery with this [id], sent again whenever it changes, like when
     * someone joins (US 01.01.06). Sends `null` if there's no such lottery.
     */
    fun lottery(id: String): Flow<Lottery?>

    /**
     * Every lottery that includes the campsite with this [campsiteId], drawn
     * or not, in no particular order, sent again whenever one changes
     * (US 01.01.06).
     */
    fun lotteriesFor(campsiteId: String): Flow<List<Lottery>>

    /**
     * Every lottery that hasn't been drawn or ended, in no particular order,
     * sent again whenever one changes (US 01.01.06). The Home Lotteries list
     * shows the ones whose registration is open.
     */
    fun openLotteries(): Flow<List<Lottery>>

    /**
     * The lotteries this device's profile helps run, in no particular order,
     * sent again whenever one changes (US 02.04.06, 02.04.08). That includes
     * lotteries another owner created for one of this profile's campsites.
     */
    fun myLotteries(): Flow<List<Lottery>>

    /** A new, unused ID for a lottery being set up (US 02.04.01). */
    fun newLotteryId(): String

    /**
     * Saves [lottery], creating it or replacing its details. The stored
     * entry count stays as it is. Existing lotteries are validated atomically
     * against joined-entrant locks and draw status; edits require a connection.
     *
     * @throws LotteryEditException if the latest stored lottery refuses the edit.
     * @throws Exception if the lottery can't be saved, for example when it
     *   includes a campsite whose owner isn't in [Lottery.ownerIds].
     */
    suspend fun save(lottery: Lottery)

    /**
     * The waiting list of the lottery with this [lotteryId], first to join
     * first, sent again whenever someone joins or leaves (US 02.09.01). Only
     * the lottery's owner can read it.
     */
    fun waitingList(lotteryId: String): Flow<List<LotteryEntry>>

    /**
     * This device's entries on every waiting list it has joined, in no
     * particular order, sent again whenever one changes, like when the draw
     * sets the result.
     */
    fun myEntries(): Flow<List<LotteryEntry>>

    /**
     * Adds this device's profile to the waiting list of the lottery with this
     * [lotteryId] (US 01.02.01). It runs as a transaction on the server's
     * latest copy of the lottery, so if two people take the last spot at the
     * same moment, only one of them gets it.
     *
     * @throws WaitingListException if the lottery doesn't exist, registration
     *   isn't open, the list is full, or this device has already joined.
     * @throws Exception if the server can't be reached. A transaction can't
     *   wait for the connection to come back.
     */
    suspend fun join(lotteryId: String)

    /**
     * Takes this device's profile off the waiting list of the lottery with
     * this [lotteryId], while registration is still open (US 01.02.02).
     *
     * @throws WaitingListException if the lottery doesn't exist, registration
     *   has closed, or this device isn't on the list.
     * @throws Exception if the server can't be reached.
     */
    suspend fun leave(lotteryId: String)
}

/**
 * Thrown when [LotteryRepository.join] or [LotteryRepository.leave] isn't
 * allowed. [reason] says why, so the screen can show the right message.
 */
class WaitingListException(val reason: Reason) : Exception("Can't join or leave the waiting list: $reason") {

    /** Why joining or leaving was refused. */
    enum class Reason {

        /** There's no such lottery, or the app can't read it. */
        NO_SUCH_LOTTERY,

        /** Registration hasn't opened yet, has closed, or the lottery has been drawn. */
        REGISTRATION_CLOSED,

        /** The waiting list has reached its limit (US 02.04.07). */
        FULL,

        /** This device is already on the waiting list. */
        ALREADY_JOINED,

        /** This device isn't on the waiting list, so it can't leave it. */
        NOT_JOINED,
    }
}

/** A transaction rejected an edit against the latest lottery, without writing any fields. */
class LotteryEditException(val restriction: com.lambda.campsite.model.LotteryEditRestriction) :
    IllegalStateException("Lottery edit refused: $restriction")

/**
 * Firestore's security rules refused to save the lottery, without writing any
 * fields (US 02.04.08). The repository translates Firestore's permission
 * refusal into this, so controllers can tell it apart from an offline save
 * without touching Firebase's own exception classes.
 */
class LotteryNotAllowedException(cause: Throwable) :
    Exception("The security rules refused this lottery.", cause)
