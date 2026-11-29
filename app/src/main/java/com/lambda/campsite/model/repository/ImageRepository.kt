/*
 * Purpose: Defines campsite image storage operations for the model layer.
 * Outstanding issues: None known.
 */
// AI use: For issue #150, GPT-6 (OpenAI), through Codex, assisted me with this follow-up.
/*
 * AI use: Coded by Aarush Bhat with the assistance of Claude Sonnet 5
 * (Anthropic), through Claude Code, in November 2026, following the
 * pattern in NotificationRepository. Aarush Bhat reviewed and committed it.
 *
 * Flow 24 (#46): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add allImages() and remove() for the admin's image browse screen
 * (US 03.06.01); human review is pending.
 */
package com.lambda.campsite.model.repository

import android.graphics.Bitmap
import com.lambda.campsite.model.Image
import com.lambda.campsite.model.ImageOwner
import kotlinx.coroutines.flow.Flow

/**
 * Uploads campsite photos, lists every uploaded image for the admin, and
 * removes one on an admin's behalf.
 *
 * Controllers depend on this interface, never on a particular version of it.
 * The app uses [FirestoreImageRepository], and unit tests use
 * `FakeImageRepository`.
 */
interface ImageRepository {

    /**
     * Shrinks [photo] to about 800 pixels wide, uploads it to Storage at
     * `images/{id}.jpg`, creates its Firestore document, and returns the new
     * image's ID (US 02.01.02). Save it as an [ImageOwner]'s `imageId`.
     *
     * @throws Exception if the upload fails, for example when the phone is offline.
     */
    suspend fun upload(photo: Bitmap): String

    /** Resolves an existing photo for display; returns null when it is unavailable. */
    suspend fun downloadUrl(imageId: String): String? = null

    /**
     * Every uploaded image, campsite promo photos and profile photos alike,
     * in no particular order, sent again whenever one is uploaded or removed
     * (US 03.06.01). Any signed-in user may read image documents, so only the
     * admin image browse screen calls this.
     */
    fun allImages(): Flow<List<Image>>

    /**
     * Removes the image with this [imageId] (US 03.06.01). The security rules
     * let only admins delete an image document. The `cleanUpImage` Cloud
     * Function then deletes the photo file from Storage and clears `imageId`
     * on the campsite or profile that used it, which falls back to its
     * placeholder.
     *
     * @throws Exception if the removal fails, for example when the phone is
     *   offline or the profile isn't an admin's.
     */
    suspend fun remove(imageId: String)
}
