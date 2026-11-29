/* Purpose: Exercise Flow 23 through the real navigation and Firebase repositories (#203).
 * Outstanding issues: Real-device TalkBack output is not covered by this test.
 * AI use: GPT-6 through Codex assisted Lalith Valluru with these local emulator tests. */
package com.lambda.campsite.view.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelStore
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestore
import com.lambda.campsite.R
import com.lambda.campsite.controller.ProfileController
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.Role
import com.lambda.campsite.model.repository.CampsiteFields
import com.lambda.campsite.model.repository.FirestoreProfileRepository
import com.lambda.campsite.model.repository.ProfileFields
import com.lambda.campsite.testutil.FirestoreEmulator
import com.lambda.campsite.testutil.signInAsNewUser
import com.lambda.campsite.view.LambdaCampsiteApp
import com.lambda.campsite.view.theme.LambdaCampsiteTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AdminRoleNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val db get() = Firebase.firestore
    private lateinit var uid: String
    private lateinit var profile: Profile
    private lateinit var controller: ProfileController
    private val store = ViewModelStore()

    @Before fun seed() {
        check(db.firestoreSettings.host == "10.0.2.2:8080")
        FirestoreEmulator.clear()
        uid = runBlocking { withTimeout(15_000) { signInAsNewUser() } }
        profile = Profile(uid, "Flow 23 Admin", "admin@example.com",
            roles = Role.entries.toSet(), policyVersionAgreed = 1)
        FirestoreEmulator.setIgnoringRules("profiles/$uid", ProfileFields.toMap(profile))
        val site = Campsite("flow23-own-site", uid, "Flow 23 private campsite", "Fictional location",
            published = false, ownerName = profile.name)
        FirestoreEmulator.setIgnoringRules("campsites/${site.id}", CampsiteFields.toMap(site))
    }

    @After fun release() { compose.runOnUiThread { store.clear() } }

    private fun text(id: Int) = context.getString(id)
    private fun awaitText(value: String) {
        compose.waitUntil(20_000) { compose.onAllNodesWithText(value, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun choose(role: Role) {
        val id = when (role) {
            Role.ADMIN -> R.string.role_admin
            Role.OWNER -> R.string.role_owner
            Role.ENTRANT -> R.string.role_entrant
        }
        compose.onNode(hasText(text(id)) and hasClickAction()).performScrollTo().performClick()
        compose.waitUntil(10_000) { controller.state.value.activeRole == role }
    }
    private fun openProfile() {
        if (controller.state.value.activeRole == Role.ADMIN) {
            compose.onNodeWithContentDescription(text(R.string.open_profile)).performClick()
        } else compose.onNode(hasText(text(R.string.tab_profile)) and hasClickAction()).performClick()
        awaitText(text(R.string.role_entrant))
    }
    private fun launch() {
        compose.runOnUiThread {
            controller = ProfileController(FirestoreProfileRepository(Firebase.auth, db, context))
            store.put("profile", controller)
        }
        compose.waitUntil(10_000) { controller.state.value.profile != null }
        compose.setContent { LambdaCampsiteTheme { LambdaCampsiteApp(controller) } }
    }

    @Test fun adminUsesEachNavigationAndReturnsToModerationWithSameIdentity() {
        launch()
        openProfile()
        choose(Role.ADMIN)
        compose.onNode(hasText(text(R.string.tab_profiles)) and hasClickAction()).assertIsDisplayed()
        openProfile()
        choose(Role.OWNER)
        compose.onNode(hasText(text(R.string.tab_lotteries)) and hasClickAction()).assertIsDisplayed()
        compose.onNode(hasText(text(R.string.tab_campsites)) and hasClickAction()).performClick()
        awaitText("Flow 23 private campsite")
        openProfile()
        choose(Role.ENTRANT)
        awaitText(text(R.string.entrant_campsite_search_label))
        compose.onNode(hasText(text(R.string.tab_reservations)) and hasClickAction()).assertIsDisplayed()
        openProfile()
        choose(Role.ADMIN)
        compose.onNode(hasText(text(R.string.tab_profiles)) and hasClickAction()).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tab_reservations)).assertDoesNotExist()
        val persisted = runBlocking { withTimeout(15_000) {
            db.document("profiles/$uid").get(Source.SERVER).await()
        } }
        assertEquals(Role.entries.map { it.name }.toSet(), (persisted.get("roles") as List<*>).toSet())
        assertEquals(uid, Firebase.auth.currentUser!!.uid)
    }

    @Test fun liveAdminRevocationRemovesAdminNavigationAndOption() {
        launch()
        openProfile()
        choose(Role.ADMIN)
        FirestoreEmulator.setIgnoringRules("profiles/$uid",
            ProfileFields.toMap(profile.copy(roles = setOf(Role.ENTRANT, Role.OWNER))))
        compose.waitUntil(15_000) { controller.state.value.activeRole == Role.ENTRANT }
        awaitText(text(R.string.entrant_campsite_search_label))
        compose.onNodeWithText(text(R.string.tab_profiles)).assertDoesNotExist()
        openProfile()
        compose.onNodeWithText(text(R.string.role_admin)).assertDoesNotExist()
        choose(Role.OWNER)
        compose.onNode(hasText(text(R.string.tab_lotteries)) and hasClickAction()).assertIsDisplayed()
    }
}
