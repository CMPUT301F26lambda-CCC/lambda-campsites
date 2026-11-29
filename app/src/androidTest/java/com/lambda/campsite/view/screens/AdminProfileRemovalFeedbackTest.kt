/*
 * Purpose: Checks that successful admin profile removal is announced on the list.
 * Outstanding issues: None known.
 */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.lambda.campsite.R
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.FirestoreProfileRepository
import com.lambda.campsite.model.repository.ProfileFields
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.signInAsNewUser
import com.lambda.campsite.view.LambdaCampsiteApp
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Navigation regression for US 04.06.01 after an admin removes a profile. */
class AdminProfileRemovalFeedbackTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db get() = Firebase.firestore
    private val store = ViewModelStore()

    @Before fun seedProfiles() {
        check(db.firestoreSettings.host == "10.0.2.2:8080")
        FirestoreEmulator.clear()
        val adminId = runBlocking { withTimeout(15_000) { signInAsNewUser() } }
        FirestoreEmulator.setIgnoringRules("profiles/$adminId", ProfileFields.toMap(
            Profile(adminId, "Ada Admin", "ada@example.com",
                roles = setOf(Role.ENTRANT, Role.ADMIN), policyVersionAgreed = 1)))
        FirestoreEmulator.setIgnoringRules("profiles/target", ProfileFields.toMap(
            Profile("target", "Avery Stone", "avery@example.com")))
    }

    @After fun release() { compose.runOnUiThread { store.clear() } }

    @Test fun successfulRemovalReturnsToListWithConfirmation() {
        lateinit var controller: ProfileController
        compose.runOnUiThread {
            controller = ProfileController(FirestoreProfileRepository(Firebase.auth, db, context))
            store.put("profile", controller)
        }
        compose.waitUntil(15_000) { controller.state.value.profile?.hasRole(Role.ADMIN) == true }
        compose.runOnUiThread { controller.onSwitchRole(Role.ADMIN) }
        compose.setContent { LambdaCampsiteTheme { LambdaCampsiteApp(controller) } }

        compose.onNode(hasText(context.getString(R.string.tab_profiles)) and hasClickAction())
            .performClick()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("Avery Stone").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText("Avery Stone", substring = true) and hasClickAction())
            .performClick()
        compose.onNodeWithText(context.getString(R.string.admin_profile_remove_profile))
            .performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.admin_profile_confirm_remove))
            .performClick()

        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(context.getString(R.string.admin_profile_removed))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.admin_profile_list_title))
            .assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.admin_profile_removed))
            .assertIsDisplayed()
    }
}
