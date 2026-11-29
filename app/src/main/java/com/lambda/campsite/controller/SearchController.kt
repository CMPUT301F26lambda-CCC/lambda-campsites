/*
 * Purpose: live text-search state for Flow 6 (US 01.01.01, 01.01.04).
 * Feature owner: Lalith Valluru. Last updated: 2026-11-03 (#149).
 * Outstanding issues: Flow 15 will add location/date/guest filter controls.
 * AI use: OpenAI GPT-6 through Codex assisted with state/listener logic and KDoc; human review pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki load each result's photo URL for the search cards (US 01.01.04),
 * on November 29, 2026. Sashreek Addanki reviewed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.CampsiteSearch
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.ImageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Search presentation state.
 * @property query user-entered search text, retained across rotation by the controller.
 * @property results published matching sites, ordered by name.
 * @property isLoading waiting for the first repository result.
 * @property loadFailed listener failed; show a retry action, not an empty-results message.
 * @property submittedQuery last explicit Search submission; typing does not replace its results.
 * @property photoUrls download URLs by image ID, filled in as each photo's URL arrives.
 */
data class SearchUiState(
    val query: String = "", val results: List<Campsite> = emptyList(),
    val isLoading: Boolean = true, val loadFailed: Boolean = false,
    val submittedQuery: String = "",
    val photoUrls: Map<String, String> = emptyMap(),
)

/**
 * Observes one published catalogue and searches cached values on explicit submission.
 * @param repository existing campsite data source; no new Firestore query is made per keystroke.
 * @param images looks up photo download URLs, or `null` to show the placeholder.
 */
class SearchController(repository: CampsiteRepository, private val images: ImageRepository? = null) : ViewModel() {
    private val search = CampsiteSearch(repository)
    private var sites = emptyList<Campsite>()
    private var listener: Job? = null
    // Image IDs whose URL was asked for, so a live update doesn't ask again.
    private val requestedPhotos = mutableSetOf<String>()
    private val mutableState = MutableStateFlow(SearchUiState())
    /** State collected by SearchScreen. */
    val state: StateFlow<SearchUiState> = mutableState.asStateFlow()
    init { observe() }

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            search.search("").catch { failure ->
                if (failure is CancellationException) throw failure
                mutableState.update { it.copy(isLoading = false, loadFailed = true) }
            }.collect { loaded ->
                sites = loaded
                mutableState.update { it.copy(results = matching(it.submittedQuery), isLoading = false, loadFailed = false) }
                loadPhotoUrls(loaded)
            }
        }
    }

    private fun loadPhotoUrls(campsites: List<Campsite>) {
        val repository = images ?: return
        campsites.mapNotNull { it.imageId }.filter { requestedPhotos.add(it) }.forEach { imageId ->
            viewModelScope.launch {
                val url = try {
                    repository.downloadUrl(imageId)
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    null
                }
                // Without a URL the card keeps its placeholder. A later update asks again.
                if (url == null) requestedPhotos.remove(imageId)
                else mutableState.update { it.copy(photoUrls = it.photoUrls + (imageId to url)) }
            }
        }
    }

    private fun matching(query: String) = sites.filter { CampsiteSearch.matches(it, query) }

    /** Searches the live catalogue for [query] without discarding the original records. */
    fun onSearch(query: String) {
        mutableState.update { it.copy(query = query, submittedQuery = query, results = matching(query)) }
    }

    /** Edits the draft query without changing the submitted results. */
    fun onQueryChanged(query: String) { mutableState.update { it.copy(query = query) } }

    /** Submits the current query through the Search button or keyboard Search action. */
    fun onSubmitSearch() { onSearch(state.value.query) }

    /** Reattaches the catalogue listener after a load error, preserving the search query. */
    fun onRetry() = observe()

    companion object {
        /** Uses the same shared repository as the owner's campsite screens. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as LambdaApplication
                SearchController(app.container.campsiteRepository, app.container.imageRepository)
            }
        }
    }
}
