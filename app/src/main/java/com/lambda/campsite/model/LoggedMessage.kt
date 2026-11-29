/*
 * Purpose: one message in the admin's message log (US 03.12.01, Flow 26),
 * with the conversation it belongs to, so the log can show who it was
 * between.
 * Outstanding issues: none.
 */
/*
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code in November
 * 2026, helped Harmanjoth Kaur write this class and its KDoc. Harmanjoth Kaur
 * reviewed and committed it.
 */
package com.lambda.campsite.model

/**
 * A [message] together with the conversation it was sent in (US 03.12.01).
 * [Message] doesn't store its conversation, because a conversation only reads
 * its own messages, but the admin's log reads every conversation's at once.
 *
 * @property reservationId the conversation's ID, which is its reservation's ID.
 * @property message the message itself.
 */
data class LoggedMessage(
    val reservationId: String,
    val message: Message,
)