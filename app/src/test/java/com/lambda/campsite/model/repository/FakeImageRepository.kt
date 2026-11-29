/*
 * Purpose: an ImageRepository for unit tests. It keeps image records in
 * memory, so controller tests run without Firebase, and can be told to fail
 * like an offline phone would.
 *
 * Outstanding issues: None known.
 *
 * AI use: Coded by Aarush Bhat with the assistance of Claude Sonnet 5
 * (Anthropic), through Claude Code, in November 2026, following the
 * pattern in FakeNotificationRepository. Aarush Bhat reviewed and
 * committed it.
 *
 * Flow 24 (#46): GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi
 * add the in-memory image records behind allImages(), remove() and
 * downloadUrl(); human review is pending.
 */
package com.lambda.campsite.model.repository

import android.graphics.Bitmap
import com.lambda.campsite.model.Image
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/**
 * An [ImageRepository] for unit tests. It keeps image documents in memory,
 * records every upload and removal, and can be told to fail like an offline
 * phone would.
 *
 * @param myUserId the user ID recorded as every upload's owner.
 * @param initial the image documents to start with.
 */
class FakeImageRepository(
    private val myUserId: String = "owner-1",
    initial: List<Image> = emptyList(),
) : ImageRepository {

    private val stored = MutableStateFlow(initial.associateBy { it.id })
    private var nextId = 1

    /** Every photo passed to [upload], in order. */
    val uploaded = mutableListOf<Bitmap>()

    /** Every image ID passed to [remove], in order. */
    val removed = mutableListOf<String>()

    /** When `true`, [upload] throws as if the phone were offline. */
    var failUploads = false

    /** When `true`, [remove] throws as if the phone were offline or not an admin's. */
    var failRemovals = false

    /** Image IDs whose Storage file can't be found, so [downloadUrl] returns `null`. */
    val missingFiles = mutableSetOf<String>()

    override suspend fun upload(photo: Bitmap): String {
        if (failUploads) throw IOException("Offline")
        uploaded += photo
        val id = "image-${nextId++}"
        stored.update { it + (id to Image(id = id, ownerId = myUserId)) }
        return id
    }

    override suspend fun downloadUrl(imageId: String): String? {
        if (stored.value[imageId] == null || imageId in missingFiles) return null
        return "fake://images/$imageId.jpg"
    }

    override fun allImages(): Flow<List<Image>> = stored.map { it.values.toList() }

    override suspend fun remove(imageId: String) {
        if (failRemovals) throw IOException("Offline")
        removed += imageId
        stored.update { it - imageId }
    }

    /** Adds or changes an image document without an upload, like another phone. */
    fun changeElsewhere(image: Image) {
        stored.update { it + (image.id to image) }
    }
}
