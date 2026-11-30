/*
 * Purpose: looks up campsite photo download URLs for the list screens, once
 * per photo, so a live update doesn't ask Storage again (US 01.01.04,
 * 03.04.01). Reservations only keep the campsite's ID, so the reservation
 * screens look the campsite up first (US 01.06.01, 02.07.01).
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped
 * Sashreek Addanki write this file on November 29, 2026, and add
 * CampsitePhotoLoader on November 30, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Asks [images] for each campsite photo's download URL and hands each one to
 * [onLoaded] as it arrives. A photo whose URL can't be found, like while
 * offline, is asked for again on the next [load].
 *
 * @param scope where the lookups run, normally the controller's `viewModelScope`.
 * @param images looks up download URLs, or `null` to look up nothing.
 * @param onLoaded called with each photo's image ID and URL.
 */
internal class PhotoUrlLoader(
    private val scope: CoroutineScope,
    private val images: ImageRepository?,
    private val onLoaded: (imageId: String, url: String) -> Unit,
) {
    private val requested = mutableSetOf<String>()

    /** Looks up the photos of [campsites] that haven't been asked for yet. */
    fun load(campsites: List<Campsite>) {
        val repository = images ?: return
        campsites.mapNotNull { it.imageId }.filter { requested.add(it) }.forEach { imageId ->
            scope.launch {
                val url = try {
                    repository.downloadUrl(imageId)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    null
                }
                if (url == null) requested.remove(imageId) else onLoaded(imageId, url)
            }
        }
    }
}

/**
 * Looks up each campsite's photo URL by campsite ID, for screens that only
 * know the campsite's ID, like a reservation. It reads the campsite once for
 * its photo, then asks [images] for the download URL. A campsite without a
 * photo is never asked for again. A lookup that fails, like while offline,
 * runs again on the next [load].
 *
 * @param scope where the lookups run, normally the controller's `viewModelScope`.
 * @param campsites reads each campsite, or `null` to look up nothing.
 * @param images looks up download URLs, or `null` to look up nothing.
 * @param onLoaded called with each campsite's ID and photo URL.
 */
internal class CampsitePhotoLoader(
    private val scope: CoroutineScope,
    private val campsites: CampsiteRepository?,
    private val images: ImageRepository?,
    private val onLoaded: (campsiteId: String, url: String) -> Unit,
) {
    private val requested = mutableSetOf<String>()

    /** Looks up the photos of the [campsiteIds] that haven't been asked for yet. */
    fun load(campsiteIds: Iterable<String>) {
        val campsiteRepository = campsites ?: return
        val imageRepository = images ?: return
        campsiteIds.filter { it.isNotBlank() && requested.add(it) }.forEach { id ->
            scope.launch {
                val url = try {
                    campsiteRepository.campsite(id).first()?.imageId?.let { imageRepository.downloadUrl(it) }
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    requested.remove(id)
                    null
                }
                if (url != null) onLoaded(id, url)
            }
        }
    }
}
