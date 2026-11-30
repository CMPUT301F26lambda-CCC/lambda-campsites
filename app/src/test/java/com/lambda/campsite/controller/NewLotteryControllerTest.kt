/*
 * AI use: GLM 5.3 Flash (Z.ai) helped write these tests in November 2026, through
 * OpenCode, at Raghav Sethi's request. It helped with the test cases for the
 * wizard's campsites, steps, date validation and saving, and the coroutines
 * rule, following the OwnerCampsiteListControllerTest pattern.
 * Raghav Sethi reviewed, ran, and committed them.
 * #169 follow-up, 2026-11-04: GLM 5.3 Flash (Z.ai), through OpenCode, helped
 * write the edit-lock tests for joined entrants (US 02.04.06); human review pending.
 * Issue #194: DeepSeek V4.1 Flash Free (DeepSeek), through OpenCode, helped test
 * multi-owner campsite choices, owner-list derivation, the owner-name copy, the
 * rules-refusal error and a legacy-campsite success path; human review pending.
 */
// Follow-up #172: Lalith Valluru, 2026-11-04. OpenAI GPT-6 through Codex assisted
// with race/refusal and access-rule regression tests; human review pending.
//
// Claude Opus 5.5 (Anthropic), used through Claude Code, helped Sashreek
// Addanki write the campsite season tests on November 29, 2026. Sashreek
// Addanki reviewed them.
package com.lambda.campsite.controller

import com.google.firebase.Timestamp
import com.lambda.campsite.model.Availability
import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.Lottery
import com.lambda.campsite.model.LotteryStatus
import com.lambda.campsite.model.Profile
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.model.repository.FakeLotteryRepository
import com.lambda.campsite.model.repository.FakeProfileRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tests for [NewLotteryController]: the four-step "New lottery" wizard (US 02.04.01 to 02.04.07). */
class NewLotteryControllerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val aspen = Campsite(id = "c1", ownerId = "user-1", name = "Aspen Hollow", location = "Hinton, AB")
    private val cedar = Campsite(id = "c2", ownerId = "user-1", name = "Cedar Point", location = "Jasper, AB")

    /** Builds a controller whose owner's profile is "user-1" and whose campsites are [campsites]. */
    private fun newController(vararg campsites: Campsite): Pair<NewLotteryController, FakeLotteryRepository> {
        val lotteryRepository = FakeLotteryRepository(myUserId = "user-1")
        val controller = NewLotteryController(
            lotteryRepository = lotteryRepository,
            campsiteRepository = FakeCampsiteRepository(myUserId = "user-1", initial = campsites.toList()),
            profileRepository = FakeProfileRepository(
                Profile(deviceId = "user-1", name = "Owner", email = "owner@example.com"),
            ),
        )
        return controller to lotteryRepository
    }

    /** Selects the first campsite and moves to the dates step. */
    private fun toDatesStep(controller: NewLotteryController) {
        controller.onCampsiteToggled("c1")
        controller.onNext()
    }

    /** Sets the registration and booking periods step 2 asks for. */
    private fun setValidDates(controller: NewLotteryController) {
        controller.onRegistrationOpensChange(LocalDate.of(2026, 10, 6))
        controller.onRegistrationClosesChange(LocalDate.of(2026, 10, 18))
        controller.onStayStartChange(LocalDate.of(2027, 5, 15))
        controller.onStayEndChange(LocalDate.of(2027, 9, 30))
    }

    /** Steps 1 to 3 filled in, reaching the review step. */
    private fun toReviewStep(controller: NewLotteryController) {
        toDatesStep(controller)
        setValidDates(controller)
        controller.onNext()
        controller.onNameChange("Aspen Hollow summer lottery")
        controller.onNext()
    }

    @Test
    fun `the owner's campsites are the choices on step 1`() {
        val (controller, _) = newController(aspen, cedar)

        assertEquals(listOf(aspen, cedar), controller.state.value.campsites)
        assertFalse(controller.state.value.isLoadingCampsites)
    }

    @Test
    fun `toggling a campsite selects and unselects it`() {
        val (controller, _) = newController(aspen, cedar)

        controller.onCampsiteToggled("c1")
        assertEquals(listOf("c1"), controller.state.value.selectedCampsiteIds)
        controller.onCampsiteToggled("c1")
        assertTrue(controller.state.value.selectedCampsiteIds.isEmpty())
    }

    @Test
    fun `a sixth campsite is refused`() {
        val numbered = (1..6).map { n ->
            Campsite(id = "c$n", ownerId = "user-1", name = "Campsite $n", location = "loc")
        }
        val (controller, _) = newController(*numbered.toTypedArray())
        numbered.take(5).forEach { controller.onCampsiteToggled(it.id) }

        controller.onCampsiteToggled("c6")

        assertEquals(NewLotteryError.TOO_MANY_CAMPSITES, controller.state.value.error)
        assertEquals(5, controller.state.value.selectedCampsiteIds.size)
    }

    @Test
    fun `continue is refused without a selected campsite`() {
        val (controller, _) = newController(aspen)

        controller.onNext()

        assertEquals(1, controller.state.value.step)
        assertEquals(NewLotteryError.NO_CAMPSITES_SELECTED, controller.state.value.error)
    }

    @Test
    fun `continue with a campsite moves to the dates step`() {
        val (controller, _) = newController(aspen, cedar)

        controller.onCampsiteToggled("c1")
        controller.onNext()

        assertEquals(2, controller.state.value.step)
        assertNull(controller.state.value.error)
    }

    @Test
    fun `continue from dates is refused while dates are missing`() {
        val (controller, _) = newController(aspen)
        toDatesStep(controller)

        controller.onNext()

        assertEquals(2, controller.state.value.step)
        assertEquals(NewLotteryError.MISSING_DATES, controller.state.value.error)
    }

    @Test
    fun `continue with every date moves to the settings step`() {
        val (controller, _) = newController(aspen)
        toDatesStep(controller)
        setValidDates(controller)

        controller.onNext()

        assertEquals(3, controller.state.value.step)
        assertNull(controller.state.value.error)
    }

    @Test
    fun `continue without a name is refused`() {
        val (controller, _) = newController(aspen)
        toDatesStep(controller)
        setValidDates(controller)
        controller.onNext()

        controller.onNext()

        assertEquals(3, controller.state.value.step)
        assertEquals(NewLotteryError.MISSING_NAME, controller.state.value.error)
    }

    @Test
    fun `continue with a name moves to the review step`() {
        val (controller, _) = newController(aspen)
        toDatesStep(controller)
        setValidDates(controller)
        controller.onNext()
        controller.onNameChange("Aspen Hollow summer lottery")

        controller.onNext()

        assertEquals(4, controller.state.value.step)
        assertNull(controller.state.value.error)
    }

    @Test
    fun `the Edit buttons on review return to earlier steps`() {
        val (controller, _) = newController(aspen)
        toReviewStep(controller)

        controller.onStepSelected(2)

        assertEquals(2, controller.state.value.step)
    }

    @Test
    fun `back moves one step and never past the first`() {
        val (controller, _) = newController(aspen)
        toDatesStep(controller)

        controller.onBack()
        assertEquals(1, controller.state.value.step)
        controller.onBack()
        assertEquals(1, controller.state.value.step)
    }

    @Test
    fun `creating the lottery saves it for the owner with a waiting-list cap`() {
        val (controller, repository) = newController(aspen, cedar)
        toReviewStep(controller)
        var created: Lottery? = null

        controller.onCreateLottery { created = it }

        val saved = repository.saved.single()
        assertEquals("user-1", saved.ownerId)
        assertEquals("Aspen Hollow summer lottery", saved.name)
        assertEquals(listOf("c1"), saved.campsiteIds)
        assertEquals(LotteryStatus.OPEN, saved.status)
        assertEquals(20, saved.numberOfWinners)
        assertEquals(150, saved.capacity)
        assertEquals(created?.id, saved.id)
    }

    @Test
    fun `creating with the limit off saves a lottery without a capacity`() {
        val (controller, repository) = newController(aspen)
        toReviewStep(controller)

        controller.onLimitWaitingListChange(false)
        controller.onCreateLottery { }

        assertNull(repository.saved.single().capacity)
    }

    @Test
    fun `another owner's published campsite can join the lottery`() {
        val shared = Campsite(
            id = "c3", ownerId = "user-2", name = "Birch Bay", location = "Slave Lake, AB", ownerName = "Priya Sharma",
        )
        val (controller, repository) = newController(aspen, shared)
        assertEquals("user-1", controller.state.value.myUserId)
        controller.onCampsiteToggled("c1")
        controller.onCampsiteToggled("c3")
        controller.onNext()
        setValidDates(controller)
        controller.onNext()
        controller.onNameChange("Two owners, one lottery")
        controller.onNext()

        controller.onCreateLottery { }

        val saved = repository.saved.single()
        assertEquals(listOf("c1", "c3"), saved.campsiteIds)
        assertEquals(listOf("user-1", "user-2"), saved.ownerIds)
        assertEquals("user-1", saved.ownerId)
    }

    @Test
    fun `old campsites without owner names still form a multi-owner lottery`() {
        // Campsites saved before the ownerName copy existed carry no name, but
        // a lottery covering them works end to end (US 02.04.08).
        val legacyOwn = Campsite(
            id = "c1", ownerId = "user-1", name = "Aspen Hollow", location = "Hinton, AB", ownerName = "",
        )
        val legacyOther = Campsite(
            id = "c3", ownerId = "user-2", name = "Birch Bay", location = "Slave Lake, AB", ownerName = "",
        )
        val (controller, repository) = newController(legacyOwn, legacyOther)

        controller.onCampsiteToggled("c1")
        controller.onCampsiteToggled("c3")
        controller.onNext()
        setValidDates(controller)
        controller.onNext()
        controller.onNameChange("Legacy campsites lottery")
        controller.onNext()

        var created: Lottery? = null
        controller.onCreateLottery { created = it }

        // The save succeeded and carries every owner.
        assertFalse(controller.state.value.saveFailed)
        assertNull(controller.state.value.error)
        val saved = repository.saved.single()
        assertEquals(created?.id, saved.id)
        assertEquals(listOf("c1", "c3"), saved.campsiteIds)
        assertEquals(listOf("user-1", "user-2"), saved.ownerIds)
        assertEquals("user-1", saved.ownerId)
        assertEquals(LotteryStatus.OPEN, saved.status)

        // Every owner whose campsite is included sees the lottery in their
        // own lotteries list.
        val coOwnerView = FakeLotteryRepository(myUserId = "user-2", initial = listOf(saved))
        val seen = runBlocking { coOwnerView.myLotteries().first() }
        assertEquals(listOf(saved.id), seen.map { it.id })

        // An entrant browsing the co-owner's campsite finds the lottery too.
        val entrantView = FakeLotteryRepository(myUserId = "entrant-1", initial = listOf(saved))
        val forCampsite = runBlocking { entrantView.lotteriesFor("c3").first() }
        assertEquals(listOf(saved.id), forCampsite.map { it.id })
    }

    @Test
    fun `a co-owner's unpublished campsite shows while editing`() {
        val unpublished = Campsite(
            id = "c3", ownerId = "user-2", name = "Birch Bay", location = "Slave Lake, AB",
            published = false, ownerName = "Priya Sharma",
        )
        val shared = joinedLottery.copy(
            ownerIds = listOf("user-1", "user-2"),
            campsiteIds = listOf("c1", "c3"),
            entryCount = 0,
        )
        val (controller, _) = editController(shared, listOf(aspen, unpublished))

        assertTrue(controller.state.value.campsites.any { it.id == "c3" })
        assertEquals(listOf("c1", "c3"), controller.state.value.selectedCampsiteIds)
    }

    @Test
    fun `saving an edited lottery keeps every co-owner`() {
        val shared = joinedLottery.copy(
            ownerIds = listOf("user-1", "user-2"),
            campsiteIds = listOf("c1", "c3"),
            entryCount = 0,
        )
        val coOwnerSite = Campsite(
            id = "c3", ownerId = "user-2", name = "Birch Bay", location = "Slave Lake, AB", ownerName = "Priya Sharma",
        )
        val (controller, repository) = editController(shared, listOf(aspen, coOwnerSite))

        controller.onNameChange("Renamed lottery")
        controller.onCreateLottery { }

        val saved = repository.saved.single()
        assertEquals(listOf("user-1", "user-2"), saved.ownerIds)
        assertEquals(listOf("c1", "c3"), saved.campsiteIds)
    }

    @Test
    fun `creating is refused when the dates don't fit`() {
        val (controller, repository) = newController(aspen)
        toDatesStep(controller)
        // Registration closes before it opens.
        controller.onRegistrationOpensChange(LocalDate.of(2026, 10, 18))
        controller.onRegistrationClosesChange(LocalDate.of(2026, 10, 6))
        controller.onStayStartChange(LocalDate.of(2027, 5, 15))
        controller.onStayEndChange(LocalDate.of(2027, 9, 30))
        controller.onNext()
        controller.onNameChange("Aspen Hollow summer lottery")
        controller.onNext()

        controller.onCreateLottery { }

        assertEquals(NewLotteryError.INVALID_DATES, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `a failed save shows the create failed error`() {
        val (controller, repository) = newController(aspen)
        toReviewStep(controller)
        repository.failSaves = true

        controller.onCreateLottery { }

        assertTrue(controller.state.value.saveFailed)
        assertFalse(controller.state.value.isSaving)
    }

    @Test
    fun `a rules refusal says so instead of blaming the connection`() {
        // The repository translates Firestore's permission refusal into
        // LotteryNotAllowedException, so the screen can say the rules, not
        // the connection, refused the save (US 02.04.08).
        val (controller, repository) = newController(aspen)
        toReviewStep(controller)
        repository.failSaves = false
        val rulesRepository = object : com.lambda.campsite.model.repository.LotteryRepository by repository {
            override suspend fun save(lottery: Lottery) {
                throw com.lambda.campsite.model.repository.LotteryNotAllowedException(
                    IllegalStateException("Missing or insufficient permissions"),
                )
            }
        }
        val rulesController = NewLotteryController(
            rulesRepository,
            com.lambda.campsite.model.repository.FakeCampsiteRepository(myUserId = "user-1", initial = listOf(aspen)),
            com.lambda.campsite.model.repository.FakeProfileRepository(
                com.lambda.campsite.model.Profile("user-1", "Owner", "owner@example.com"),
            ),
        )
        toReviewStep(rulesController)

        rulesController.onCreateLottery { }

        assertEquals(NewLotteryError.SAVE_NOT_ALLOWED, rulesController.state.value.error)
        assertFalse(rulesController.state.value.saveFailed)
        assertFalse(rulesController.state.value.isSaving)
    }

    // #169 follow-up: editing a lottery whose waiting list already took
    // entrants locks the campsites and registration dates, and keeps the
    // capacity above everyone already joined (US 02.04.06).

    /**
     * Builds a controller editing [savedLottery], whose repositories hold it.
     * The stored close timestamp is midnight after the form's close day, the
     * way [NewLotteryController] saves one.
     */
    private fun editController(
        savedLottery: Lottery,
        campsites: List<Campsite> = listOf(aspen, cedar),
    ): Pair<NewLotteryController, FakeLotteryRepository> {
        val lotteryRepository = FakeLotteryRepository(
            myUserId = "user-1",
            initial = listOf(savedLottery),
        )
        val controller = NewLotteryController(
            lotteryRepository = lotteryRepository,
            campsiteRepository = FakeCampsiteRepository(myUserId = "user-1", initial = campsites),
            profileRepository = FakeProfileRepository(
                Profile(deviceId = "user-1", name = "Owner", email = "owner@example.com"),
            ),
            lotteryIdToEdit = savedLottery.id,
        )
        return controller to lotteryRepository
    }

    /** A lottery on one campsite with three entrants already joined. */
    private val joinedLottery = Lottery(
        id = "lottery-9",
        ownerId = "user-1",
        name = "Aspen Hollow summer lottery",
        campsiteIds = listOf("c1"),
        registrationOpens = midnightAfter(LocalDate.of(2026, 10, 5)),
        registrationCloses = midnightAfter(LocalDate.of(2026, 10, 18)),
        stayStart = LocalDate.of(2027, 5, 15),
        stayEnd = LocalDate.of(2027, 9, 30),
        numberOfWinners = 20,
        capacity = 150,
        entryCount = 3,
    )

    /** The Firestore timestamp for midnight immediately after [date], in this device's timezone. */
    private fun midnightAfter(date: LocalDate): Timestamp =
        Timestamp(java.util.Date.from(date.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()))

    @Test
    fun `editing pre-fills the form and the joined-entrant count`() {
        val (controller, _) = editController(joinedLottery)

        assertTrue(controller.state.value.isEditing)
        assertTrue(controller.state.value.hasJoinedEntrants())
        assertEquals(3, controller.state.value.joinedEntrants)
        assertEquals(LocalDate.of(2026, 10, 18), controller.state.value.registrationCloses)
        assertEquals(150, controller.state.value.capacity)
    }

    @Test
    fun `campsites are locked once entrants have joined`() {
        val (controller, _) = editController(joinedLottery)

        controller.onCampsiteToggled("c1")
        controller.onCampsiteToggled("c2")

        assertEquals(listOf("c1"), controller.state.value.selectedCampsiteIds)
    }

    @Test
    fun `registration dates are locked once entrants have joined`() {
        val (controller, _) = editController(joinedLottery)

        controller.onRegistrationOpensChange(LocalDate.of(2026, 9, 1))
        controller.onRegistrationClosesChange(LocalDate.of(2026, 12, 1))

        assertEquals(LocalDate.of(2026, 10, 6), controller.state.value.registrationOpens)
        assertEquals(LocalDate.of(2026, 10, 18), controller.state.value.registrationCloses)
    }

    @Test
    fun `the capacity can't go below the entrants already joined`() {
        val (controller, _) = editController(joinedLottery)

        controller.onCapacityChange(1)

        assertEquals(3, controller.state.value.capacity)
    }

    @Test
    fun `saving an edited lottery keeps the locked campsites and registration dates`() {
        val (controller, repository) = editController(joinedLottery)

        controller.onNameChange("Renamed lottery")
        controller.onCapacityChange(200)
        controller.onCreateLottery { }

        val saved = repository.saved.single()
        assertEquals("Renamed lottery", saved.name)
        assertEquals(200, saved.capacity)
        assertEquals("c1", saved.campsiteIds.single())
        assertEquals(joinedLottery.registrationOpens, saved.registrationOpens)
        assertEquals(joinedLottery.registrationCloses, saved.registrationCloses)
    }

    @Test
    fun `saving is refused when entrants joined past the capacity while the form sat open`() {
        val (controller, repository) = editController(joinedLottery)
        // Entrants join from another phone while the wizard is open.
        repository.changeElsewhere(joinedLottery.copy(entryCount = 300))

        controller.onCreateLottery { }

        assertEquals(NewLotteryError.CAPACITY_BELOW_JOINED, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
    }

    @Test
    fun `saving is refused when the draw ran while the edit sat open`() {
        val (controller, repository) = editController(joinedLottery)
        // Only Cloud Functions draw a lottery (docs/architecture.md), but an
        // owner's edit can still be open when one runs.
        repository.changeElsewhere(joinedLottery.copy(status = LotteryStatus.DRAWN))

        controller.onCreateLottery { }

        assertEquals(NewLotteryError.NOT_DRAWABLE, controller.state.value.error)
        assertTrue(repository.saved.isEmpty())
    }

    @Test fun `a new entrant rejects changed campsites and refreshes locks without success`() {
        val original = joinedLottery.copy(entryCount = 0)
        val (controller, repository) = editController(original)
        controller.onCampsiteToggled("c2")
        controller.onRegistrationClosesChange(LocalDate.of(2026, 10, 20))
        repository.changeElsewhere(original.copy(entryCount = 1))
        var successes = 0
        controller.onCreateLottery { successes++ }
        assertEquals(0, successes)
        assertTrue(repository.saved.isEmpty())
        assertEquals(NewLotteryError.LOCKED_FIELDS_CHANGED, controller.state.value.error)
        assertEquals(1, controller.state.value.joinedEntrants)
        assertEquals(original.campsiteIds, controller.state.value.selectedCampsiteIds)
        assertEquals(LocalDate.of(2026, 10, 18), controller.state.value.registrationCloses)
        controller.onErrorShown()
        controller.onCreateLottery { successes++ }
        assertEquals(1, successes)
        assertEquals(original.campsiteIds, repository.saved.single().campsiteIds)
    }

    @Test fun `a new entrant still allows an unlocked name edit without dropping changes`() {
        val original = joinedLottery.copy(entryCount = 0)
        val (controller, repository) = editController(original)
        controller.onNameChange("Updated name")
        repository.changeElsewhere(original.copy(entryCount = 1))
        controller.onCreateLottery { }
        assertEquals("Updated name", repository.saved.single().name)
        assertEquals(original.registrationCloses, repository.saved.single().registrationCloses)
    }

    @Test fun `transaction refusal after the initial check refreshes the joined count without success`() {
        val original = joinedLottery.copy(entryCount = 0)
        val base = FakeLotteryRepository(myUserId = "user-1", initial = listOf(original))
        val repository = object : com.lambda.campsite.model.repository.LotteryRepository by base {
            override suspend fun save(lottery: Lottery) {
                base.changeElsewhere(original.copy(entryCount = 1))
                throw com.lambda.campsite.model.repository.LotteryEditException(
                    com.lambda.campsite.model.LotteryEditRestriction.LOCKED_FIELDS_CHANGED)
            }
        }
        val controller = NewLotteryController(repository,
            FakeCampsiteRepository(myUserId = "user-1", initial = listOf(aspen, cedar)),
            FakeProfileRepository(Profile("user-1", "Owner", "owner@example.com")), original.id)
        controller.onCampsiteToggled("c2")
        var successes = 0
        controller.onCreateLottery { successes++ }
        assertEquals(0, successes)
        assertEquals(1, controller.state.value.joinedEntrants)
        assertEquals(NewLotteryError.LOCKED_FIELDS_CHANGED, controller.state.value.error)
        assertEquals(original.campsiteIds, controller.state.value.selectedCampsiteIds)
        assertFalse(controller.state.value.isSaving)
    }

    /** A controller whose campsite c1 is open for the 2027 summer season only. */
    private fun controllerWithSummerSeason(): NewLotteryController = NewLotteryController(
        lotteryRepository = FakeLotteryRepository(myUserId = "user-1"),
        campsiteRepository = FakeCampsiteRepository(myUserId = "user-1", initial = listOf(aspen),
            initialCalendars = mapOf("c1" to Availability(LocalDate.of(2027, 5, 14), LocalDate.of(2027, 10, 11)))),
        profileRepository = FakeProfileRepository(Profile(deviceId = "user-1", name = "Owner", email = "owner@example.com")),
    )

    @Test
    fun `a stay outside the campsite's season is refused and names the campsite and its season`() {
        val controller = controllerWithSummerSeason()
        toDatesStep(controller)
        controller.onRegistrationOpensChange(LocalDate.of(2026, 11, 29))
        controller.onRegistrationClosesChange(LocalDate.of(2026, 12, 1))
        controller.onStayStartChange(LocalDate.of(2026, 12, 3))
        controller.onStayEndChange(LocalDate.of(2026, 12, 4))

        controller.onNext()

        val state = controller.state.value
        assertEquals(2, state.step)
        assertEquals(NewLotteryError.OUTSIDE_SEASON, state.error)
        assertEquals(OffSeasonCampsite("Aspen Hollow", LocalDate.of(2027, 5, 14), LocalDate.of(2027, 10, 11)),
            state.offSeason)
    }

    @Test
    fun `a stay with at least one night in season moves on, and new dates clear the season error`() {
        val controller = controllerWithSummerSeason()
        toDatesStep(controller)
        controller.onRegistrationOpensChange(LocalDate.of(2027, 4, 1))
        controller.onRegistrationClosesChange(LocalDate.of(2027, 4, 15))
        controller.onStayStartChange(LocalDate.of(2027, 5, 1))
        controller.onStayEndChange(LocalDate.of(2027, 5, 14))
        controller.onNext()
        assertEquals(NewLotteryError.OUTSIDE_SEASON, controller.state.value.error)

        // Ending a day later adds May 14, the season's first night.
        controller.onStayEndChange(LocalDate.of(2027, 5, 15))
        assertNull(controller.state.value.error)
        assertNull(controller.state.value.offSeason)
        controller.onNext()
        assertEquals(3, controller.state.value.step)
    }
}
