/*
 * Purpose: Checks the admin's profile and owner removal confirmations in Compose.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.lambda.campsite.R
import com.lambda.campsite.controller.AdminProfileAction
import com.lambda.campsite.controller.AdminProfileDetailsUiState
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Main UI paths for US 03.02.01 and US 03.07.01. */
class AdminProfileModerationScreenTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private val owner = Profile("owner", "Avery Stone", "avery@example.com",
        roles = setOf(Role.ENTRANT, Role.OWNER))

    @Test fun removingProfileShowsActiveCampsiteWarningAndCanBeCancelled() {
        val state = mutableStateOf(AdminProfileDetailsUiState(profile = owner,
            isLoading = false, activeCampsiteCount = 2))
        var confirmed = false
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(state.value, onRetry = {}, onBack = {},
                onRemoveProfile = { state.value = state.value.copy(
                    pendingAction = AdminProfileAction.REMOVE_PROFILE) },
                onActionConfirmed = { confirmed = true },
                onActionDismissed = { state.value = state.value.copy(pendingAction = null) })
        } }

        compose.onNodeWithText(text(R.string.admin_profile_remove_profile))
            .performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.admin_profile_remove_title, owner.name)).assertIsDisplayed()
        compose.onNodeWithText("2 active campsites", substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_profile_cancel)).performClick()
        compose.onNodeWithText(text(R.string.admin_profile_remove_title, owner.name)).assertDoesNotExist()
        compose.runOnIdle { assertEquals(false, confirmed) }
    }

    @Test fun ownerBanConfirmsThatEntrantAccessRemains() {
        val state = mutableStateOf(AdminProfileDetailsUiState(profile = owner,
            isLoading = false, activeCampsiteCount = 2))
        var confirmed = false
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(state.value, onRetry = {}, onBack = {},
                onBanOwner = { state.value = state.value.copy(
                    pendingAction = AdminProfileAction.BAN_OWNER) },
                onActionConfirmed = { confirmed = true })
        } }

        compose.onNodeWithText(text(R.string.admin_profile_remove_owner))
            .performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.admin_profile_ban_title, owner.name)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_profile_ban_body)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.admin_profile_confirm_remove)).performClick()
        compose.runOnIdle { assertEquals(true, confirmed) }
    }

    @Test fun adminCannotRemoveTheirOwnProfile() {
        compose.setContent { LambdaCampsiteTheme {
            AdminProfileDetailsContent(AdminProfileDetailsUiState(profile = owner,
                isLoading = false, isCurrentUser = true), onRetry = {}, onBack = {})
        } }

        compose.onNodeWithText(text(R.string.admin_profile_remove_profile)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.admin_profile_remove_owner)).assertDoesNotExist()
    }
}
