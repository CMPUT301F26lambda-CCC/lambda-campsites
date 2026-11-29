/*
 * Purpose: Tests the admin's all-campsites list and its retry.
 * Outstanding issues: None known.
 * AI use: GLM 5.3 Flash (Z.ai), through OpenCode, helped Raghav Sethi write
 * this Flow 27 list controller test; human review is pending.
 */
package com.lambda.campsite.controller

import com.lambda.campsite.model.Campsite
import com.lambda.campsite.model.repository.CampsiteRepository
import com.lambda.campsite.model.repository.FakeCampsiteRepository
import com.lambda.campsite.testutil.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Controller tests for the admin campsite list feeding US 03.09.01 and 03.10.01. */
class AdminCampsiteListControllerTest {
    @get:Rule val dispatcher = MainDispatcherRule()

    private val published = Campsite("site-1", "owner-1", "Moose Lake Campsite", "Alberta")
    private val draft = Campsite("site-2", "owner-2", "Hidden Pines", "Alberta", published = false)

    @Test fun `lists published and unpublished campsites live`() {
        val repository = FakeCampsiteRepository(initial = listOf(published))
        val control = AdminCampsiteListController(repository)

        assertEquals(listOf(published), control.state.value.campsites)
        repository.changeElsewhere(draft)
        assertEquals(listOf(published, draft), control.state.value.campsites)
        assertFalse(control.state.value.isLoading)
    }

    @Test fun `a load failure is reported and a retry recovers`() {
        val base = FakeCampsiteRepository(initial = listOf(published))
        var failing = true
        val repository = object : CampsiteRepository by base {
            override fun allCampsites(): Flow<List<Campsite>> = flow {
                if (failing) throw IOException("Read refused")
                base.allCampsites().collect { emit(it) }
            }
        }
        val control = AdminCampsiteListController(repository)
        assertTrue(control.state.value.loadFailed)
        assertTrue(control.state.value.campsites.isEmpty())

        failing = false
        control.onRetry()
        assertEquals(listOf(published), control.state.value.campsites)
        assertFalse(control.state.value.loadFailed)
    }
}
