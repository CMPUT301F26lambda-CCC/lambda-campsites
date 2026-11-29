/*
 * Purpose: Stores and retrieves campsite images in Firebase Storage.
 * Outstanding issues: None known.
 */
// AI use: For issue #150, GPT-6 (OpenAI), through Codex, assisted me with this follow-up.
/*
 * AI use: Coded by Aarush Bhat with the assistance of Claude Sonnet 5
 * (Anthropic), through Claude Code, in November 2026, following the
 * pattern in FirestoreNotificationRepository. Aarush Bhat reviewed and
 * committed it.
 *
 * Flow 24 (#46): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add the all-images listener and the admins' image removal for US 03.06.01;
 * human review is pending.
 */
package com.lambda.campsite.model.repository

import android.graphics.Bitmap
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.lambda.campsite.model.Image
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Uploads campsite photos to Firebase Storage, and records each one at
 * `images/{id}` in Firestore. [ImageFields] decides how the record is
 * stored.
 *
 * @param auth gives the signed-in user's ID. `LambdaApplication` signs in when
 *   the app starts.
 * @param firestore the database.
 * @param storage where photo files are kept.
 */
class FirestoreImageRepository(
    private val auth: FirebaseAuth,
    firestore: FirebaseFirestore,
    storage: FirebaseStorage,
) : ImageRepository {

    private val images = firestore.collection(COLLECTION)
    private val photos = storage.reference.child(COLLECTION)

    /**
     * Returns once the server accepts both the photo and its document.
     * Offline, the upload fails right away instead of queuing, since a
     * Storage upload isn't kept for later the way a Firestore write is.
     */
    override suspend fun upload(photo: Bitmap): String {
        val uid = auth.signedInUserId().first()
        val id = images.document().id
        val bytes = photo.shrunkToWidth(MAX_WIDTH).toJpegBytes()
        // storage.rules checks the content type, so it has to be set here:
        // putBytes with no metadata leaves it unset.
        photos.child("$id.jpg").putBytes(bytes, JPEG_METADATA).await()
        images.document(id).set(ImageFields.toMap(Image(id = id, ownerId = uid))).await()
        return id
    }

    override suspend fun downloadUrl(imageId: String): String? =
        photos.child("$imageId.jpg").downloadUrl.await().toString()

    // Any signed-in user may read image documents, so this listener works for
    // the admin image browse screen without extra rules.
    override fun allImages(): Flow<List<Image>> =
        auth.signedInUserId().flatMapLatest {
            images.liveSnapshots().map { it.toImages() }
        }

    /**
     * Returns once the server accepts the delete. The `cleanUpImage` Cloud
     * Function then deletes the file from Storage and clears `imageId` on the
     * campsite or profile that used it.
     *
     * @throws com.google.firebase.firestore.FirebaseFirestoreException if the
     *   server refuses the delete, for example when this device's profile
     *   isn't an admin's.
     */
    override suspend fun remove(imageId: String) {
        // A write made before sign-in finishes would never be sent.
        auth.signedInUserId().first()
        images.document(imageId).delete().await()
    }

    private fun QuerySnapshot.toImages(): List<Image> =
        documents.map { ImageFields.fromMap(it.id, it.data.orEmpty()) }

    private fun Bitmap.shrunkToWidth(maxWidth: Int): Bitmap {
        if (width <= maxWidth) return this
        val scaledHeight = height * maxWidth / width
        return Bitmap.createScaledBitmap(this, maxWidth, scaledHeight, true)
    }

    private fun Bitmap.toJpegBytes(): ByteArray = ByteArrayOutputStream().use { stream ->
        compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
        stream.toByteArray()
    }

    private companion object {
        const val COLLECTION = "images"
        const val MAX_WIDTH = 800
        const val JPEG_QUALITY = 80
        val JPEG_METADATA: StorageMetadata = StorageMetadata.Builder().setContentType("image/jpeg").build()
    }
}
