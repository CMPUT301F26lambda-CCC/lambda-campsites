/*
 * Purpose: Loads every profile for the admin's profile browse list (US 03.05.01).
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 24 list controller, following AdminCampsiteListController; human
 * review is pending.
 *
 * Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
 * Addanki list profiles without a name last, on November 29, 2026. Sashreek
 * Addanki reviewed it.
 */
package com.lambda.campsite.controller

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lambda.campsite.LambdaApplication
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.ProfileRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State for the admin's profile list (US 03.05.01).
 *
 * @property profiles every profile, newest last, sorted by name so the list
 *   holds still while Firestore sends it in no particular order.
 * @property isLoading whether the list is still loading.
 * @property loadFailed whether the live listener failed and can be retried.
 */
data class AdminProfileListUiState(
    val profiles: List<Profile> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
)

/**
 * Watches every profile for the admin's profile browse list. The security
 * rules only let an admin read this query, so a non-admin's screen shows the
 * load failure instead of a list.
 */
class AdminProfileListController(
    private val profileRepository: ProfileRepository,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AdminProfileListUiState())
    /** The current list state. The screen reads it with `collectAsStateWithLifecycle()`. */
    val state: StateFlow<AdminProfileListUiState> = mutableState.asStateFlow()
    private var listener: Job? = null

    init { observe() }

    /** Starts the all-profiles listener again after a load failure. */
    fun onRetry() = observe()

    private fun observe() {
        listener?.cancel()
        mutableState.update { it.copy(isLoading = true, loadFailed = false) }
        listener = viewModelScope.launch {
            profileRepository.allProfiles()
                .catch { mutableState.update { it.copy(isLoading = false, loadFailed = true) } }
                .collect { profiles ->
                    mutableState.update {
                        it.copy(
                            // Profiles without a name go last, so real people come first.
                            profiles = profiles.filterNot(Profile::removed).sortedWith(
                                compareBy({ it.name.isBlank() }, { it.name.lowercase() }, { it.deviceId }),
                            ),
                            isLoading = false,
                            loadFailed = false,
                        )
                    }
                }
        }
    }

    companion object {
        /** Supplies the repository for the admin profiles tab. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as LambdaApplication
                AdminProfileListController(app.container.profileRepository)
            }
        }
    }
}
