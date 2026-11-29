/*
 * Purpose: loads this device's own notifications and marks them read. Only
 * a Cloud Function ever creates one.
 * It also loads every notification for the admin's log (US 03.08.01).
 *
 * Outstanding issues: None known.
 *
 * AI use: Coded by Aarush Bhat with the assistance of Claude Sonnet 5
 * (Anthropic), through Claude Code, in November 2026, following the
 * pattern in CampsiteRepository. Aarush Bhat reviewed and committed it.
 * AI use: Flow 26 Harmanjoth Kaur, November 2026. Claude Opus 5.5
 * (Anthropic), through helped add allNotifications for the admin's notification log.
 */
package com.lambda.campsite.model.repository

import com.lambda.campsite.model.Notification
import kotlinx.coroutines.flow.Flow

/**
 * Loads this device's notifications and marks them read.
 *
 * Controllers depend on this interface, never on a particular version of it.
 * The app uses [FirestoreNotificationRepository], and unit tests use
 * `FakeNotificationRepository`.
 *
 * Only a Cloud Function creates a notification, so this interface has no
 * method for saving one.
 */
interface NotificationRepository {

    /**
     * This device's notifications, newest first, sent again whenever one
     * changes (US 01.03.01, 01.03.02).
     */
    fun myNotifications(): Flow<List<Notification>>

    /**
     * Marks the notification with this [id] as read.
     *
     * @throws Exception if it can't be marked read, for example when it
     *   belongs to someone else.
     */
    suspend fun markAsRead(id: String)


    /**
     * Every notification the app has sent, to every entrant and owner,
     * newest first, sent again whenever one is added or changes (US 03.08.01).
     * Only an admin can read them all.
     */
    fun allNotifications(): Flow<List<Notification>>
}
