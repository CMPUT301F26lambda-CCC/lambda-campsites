/*
 * Purpose: Loads every campsite for the admin's moderation list.
 * Outstanding issues: The full admin browse screens come with Flow 24 (#44);
 * this list only feeds the ratings and reviews moderation screen (US 03.09.01,
 * 03.10.01).
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 list controller, following OwnerCampsiteListController; human
 * review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki load each campsite's photo URL for the list (US 03.04.01), on
 * November 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State for the admin's campsite list (US 03.09.01, 03.10.01).
 *
 * @property campsites every campsite, published or not, newest last.
 * @property isLoading whether the list is still loading.
 * @property loadFailed whether the live listener failed and can be retried.
 * @property photoUrls download URLs by image ID, filled in as each photo's URL arrives.
 */
data class AdminCampsiteListUiState(
    val campsites: List<Campsite> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val photoUrls: Map<String, String> = emptyMap(),
)

/**
 * Watches every campsite for the admin's moderation list. The security rules
 * only let an admin read this query, so a non-admin's screen shows the load
 * failure instead of a list.
 *
 * @param images looks up photo download URLs, or `null` to show the placeholder.
 */
class AdminCampsiteListController(
    private val campsiteRepository: CampsiteRepository,
    images: ImageRepository? = null,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdminCampsiteListUiState())
    /** The current list state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<AdminCampsiteListUiState> = mutableState.asStateFlow()
    private var listener: Job? = null
    private val photos = PhotoUrlLoader(viewModelScope, images) { imageId, url ->
        mutableState.update { it.copy(photoUrls = it.photoUrls + (imageId to url)) }
    }

    init { observe() }

    /** Starts the all-campsites listener again after a load failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            campsiteRepository.allCampsites()
                .catch { mutableState.update { it.copy(isLoading = false, loadFailed = true) } }
                .collect { campsites ->
                    mutableState.update {
                        it.copy(campsites = campsites, isLoading = false, loadFailed = false)
                    }
                    photos.load(campsites)
                }
        }
    }

    companion object {
        /** Supplies the repositories for the admin campsites tab. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                AdminCampsiteListController(app.container.campsiteRepository, app.container.imageRepository)
            }
        }
    }
}
