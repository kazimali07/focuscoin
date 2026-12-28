package com.focuscoin.app.robo

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.focuscoin.app.domain.EndReason
import com.focuscoin.app.ui.apps.AppsViewModel
import com.focuscoin.app.ui.emergency.EmergencyPhase
import com.focuscoin.app.ui.emergency.EmergencyViewModel
import com.focuscoin.app.ui.history.HistoryViewModel
import com.focuscoin.app.ui.home.HomeAlert
import com.focuscoin.app.ui.home.HomeViewModel
import com.focuscoin.app.ui.navigation.Routes
import com.focuscoin.app.ui.profile.ProfileSettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

/** The SPEC 13.5 screen logic in the ViewModels, on the real container and Room database (`seed2` data shape). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileViewModelsTest {
    private val container get() = RoboSupport.container
    private val focus = RoboSupport.FOCUS
    private val scope = CoroutineScope(Job() + Dispatchers.Main)

    private val store = ViewModelStore()

    @After
    fun tearDown() {
        scope.cancel()
        // Clears every ViewModel, so no ticker of this test outlives it.
        store.clear()
    }

    /** Creates [create]'s ViewModel in this test's store; the store is cleared after the test. */
    private inline fun <reified VM : ViewModel> held(crossinline create: () -> VM): VM =
        ViewModelProvider(store, viewModelFactory { initializer { create() } })[java.util.UUID.randomUUID().toString(), VM::class.java]

    private fun <T> observe(flow: StateFlow<T>): AtomicReference<T> {
        val latest = AtomicReference(flow.value)
        scope.launch { flow.collect { latest.set(it) } }
        return latest
    }

    private fun <T> AtomicReference<T>.await(what: String, condition: (T) -> Boolean): T {
        RoboSupport.pumpUntil(what = what) { condition(get()) }
        return get()
    }

    /** Focus with a coin and an app; Night (switch off) with a coin and two websites, as `seed2`. */
    private fun twoProfiles(): Long = runBlocking {
        container.coinRepository.add("04A1B2C3D4E5F6", "Desk coin", true, focus)
        container.blockedAppRepository.add(focus, "com.google.android.youtube")
        val night = container.coinRepository.addToNewProfile("04AABBCCDDEEFF", "Night coin", true, "Night").coin!!.profileId
        container.profileRepository.setAllowEmergency(night, false)
        container.blockedSiteRepository.add(night, "example.com")
        container.blockedSiteRepository.add(night, "example.org")
        night
    }

    private fun lock(profileId: Long) = runBlocking { container.sessionRepository.start(profileId, null) }

    // ---- Profile settings ----

    @Test
    fun renamingToAnotherProfilesNameKeepsTheDialogOpenWithThatName() {
        val night = twoProfiles()
        val vm = held { ProfileSettingsViewModel(container, SavedStateHandle(mapOf(Routes.ARG_PROFILE_ID to night))) }
        val state = observe(vm.state)
        vm.startRename()
        state.await("dialog open") { it.renaming }
        vm.rename("  FOCUS ")
        val refused = state.await("duplicate error") { it.duplicateName != null }
        assertEquals("Focus", refused.duplicateName)
        assertTrue(refused.renaming)
        assertEquals("Night", container.profileRepository.find(night)!!.name)

        vm.onRenameTextChange()
        state.await("error cleared") { it.duplicateName == null }
        vm.rename("Late night wind-down")
        val renamed = state.await("renamed and closed") { !it.renaming && it.name == "Late night wind-down" }
        assertNull(renamed.duplicateName)
    }

    @Test
    fun profileSettingsStateFollowsTheLockAndTheOnlyProfileRule() {
        val night = twoProfiles()
        val vm = held { ProfileSettingsViewModel(container, SavedStateHandle(mapOf(Routes.ARG_PROFILE_ID to night))) }
        val state = observe(vm.state)
        assertTrue(state.await("loaded") { it.found }.deleteEnabled)
        lock(night)
        val locked = state.await("locked") { it.locked }
        assertFalse(locked.switchEnabled)
        assertFalse(locked.deleteEnabled)
        vm.setAllowEmergency(true)
        RoboSupport.pumpUntil { true }
        assertFalse("R6: cannot be turned on while LOCKED", container.profileRepository.find(night)!!.allowEmergency)

        val only = held { ProfileSettingsViewModel(container, SavedStateHandle(mapOf(Routes.ARG_PROFILE_ID to focus))) }
        runBlocking { container.sessionRepository.end(night, EndReason.COIN, null) }
        runBlocking { container.profileRepository.delete(night) }
        val onlyState = observe(only.state).await("only profile") { it.onlyProfile }
        assertFalse(onlyState.deleteEnabled)
    }

    // ---- Apps selection ----

    @Test
    fun appsSelectionIsKeptInSavedStateAndFallsBackToTheFirstProfile() {
        val night = twoProfiles()
        val saved = SavedStateHandle()
        val vm = held { AppsViewModel(RoboSupport.app, container, saved) }
        val state = observe(vm.state)
        assertEquals(focus, state.await("first by default") { it.selectedProfileId != 0L }.selectedProfileId)
        vm.select(night)
        assertEquals(2, state.await("Night selected") { it.selectedProfileId == night }.blockedSiteCount)

        // A recreated ViewModel restores the selection from the saved state.
        val restored = observe(held { AppsViewModel(RoboSupport.app, container, saved) }.state)
        assertEquals("Night", restored.await("restored") { it.selectedProfileId == night }.selectedProfileName)

        runBlocking { container.profileRepository.delete(night) }
        val fallback = state.await("fallback to first") { it.selectedProfileId == focus }
        assertFalse(fallback.multiProfile)
    }

    // ---- Home ----

    @Test
    fun homeCardsAndTheNothingToBlockAlertFollowEachProfile() {
        val night = twoProfiles()
        runBlocking {
            container.blockedSiteRepository.remove(night, "example.com")
            container.blockedSiteRepository.remove(night, "example.org")
        }
        lock(focus)
        val state = observe(held { HomeViewModel(RoboSupport.app, container) }.state)
        val home = state.await("two cards") { it.profiles.size == 2 && it.nothingToBlock != null }
        assertTrue(home.multiProfile)
        assertTrue(home.locked)
        assertEquals(listOf(true, false), home.profiles.map { it.locked })
        assertEquals("Night", home.nothingToBlock!!.name)
        assertTrue(HomeAlert.NOTHING_TO_BLOCK in home.alerts)
        assertEquals(1 to 4, home.profiles.first().let { it.apps to it.sites })
        assertFalse(home.profiles.last().allowEmergency)
    }

    // ---- History ----

    @Test
    fun historyShowsProfileChipsWhileTheSessionsCarryTwoNamesEvenAfterADelete() {
        val night = twoProfiles()
        runBlocking {
            container.sessionRepository.start(night, null)
            container.sessionRepository.end(night, EndReason.COIN, null)
            container.sessionRepository.start(focus, null)
            container.sessionRepository.end(focus, EndReason.COIN, null)
            container.profileRepository.delete(night)
        }
        val state = observe(held { HistoryViewModel(RoboSupport.app, container) }.state)
        val history = state.await("two sessions") { s -> s.groups.sumOf { it.rows.size } == 2 }
        assertFalse(container.profileRepository.isMultiProfile)
        assertTrue("two profile names in the list", history.showProfile)
        assertEquals(setOf("Focus", "Night"), history.groups.flatMap { g -> g.rows.map { it.profileName } }.toSet())
    }

    @Test
    fun historyHidesProfileChipsWithOneProfileAndOneName() {
        runBlocking {
            container.sessionRepository.start(focus, null)
            container.sessionRepository.end(focus, EndReason.COIN, null)
        }
        val state = observe(held { HistoryViewModel(RoboSupport.app, container) }.state)
        assertFalse(state.await("one session") { s -> s.groups.isNotEmpty() }.showProfile)
    }

    // ---- Emergency unlock chooser ----

    @Test
    fun theChooserPreselectsTheFirstCandidateThatAllowsItAndIgnoresASwitchedOffOne() {
        val night = twoProfiles()
        runBlocking {
            container.profileRepository.setAllowEmergency(focus, false)
            container.profileRepository.setAllowEmergency(night, true)
        }
        lock(focus)
        lock(night)
        val vm = held { EmergencyViewModel(RoboSupport.app, container, listOf(focus, night), SavedStateHandle()) }
        val state = observe(vm.state)
        val ready = state.await("two candidates") { it.candidates.size == 2 }
        assertTrue(ready.choosing)
        assertEquals(night, ready.selectedId)
        assertEquals(listOf(false, true), ready.candidates.map { it.allowEmergency })
        vm.select(focus)
        RoboSupport.pumpUntil { true }
        assertEquals("a switched-off candidate cannot be chosen", night, state.get().selectedId)
    }

    @Test
    fun aCoinUnlockOfTheChosenProfileDuringTheWaitReturnsToTheChoiceWithoutUsingAnAllowance() {
        val night = twoProfiles()
        runBlocking { container.profileRepository.setAllowEmergency(night, true) }
        lock(focus)
        lock(night)
        val vm = held { EmergencyViewModel(RoboSupport.app, container, listOf(focus, night), SavedStateHandle()) }
        val state = observe(vm.state)
        state.await("ready") { it.candidates.size == 2 && it.selectedId == focus }
        vm.start()
        state.await("counting") { it.phase == EmergencyPhase.COUNTING }
        assertFalse(state.get().choiceEnabled)
        assertFalse("two candidates: keep returns to the choice", vm.keepLocked())
        state.await("ready again") { it.phase == EmergencyPhase.READY }

        vm.select(night)
        vm.start()
        state.await("counting for Night") { it.phase == EmergencyPhase.COUNTING && it.selectedId == night }
        runBlocking { container.sessionRepository.end(night, EndReason.COIN, null) }
        val back = state.await("back to the choice") { it.phase == EmergencyPhase.READY && it.candidates.size == 1 }
        assertEquals(focus, back.selectedId)
        assertFalse(back.finished)
        assertEquals(0, runBlocking { container.sessionRepository.emergencyStatus.first() }.used)
        assertTrue("one candidate left: keep closes", vm.keepLocked())
    }

    @Test
    fun theScreenClosesOnceNoCandidateThatAllowsItIsLeft() {
        val night = twoProfiles()
        lock(focus)
        lock(night)
        val vm = held { EmergencyViewModel(RoboSupport.app, container, listOf(focus, night), SavedStateHandle()) }
        val state = observe(vm.state)
        state.await("ready") { it.candidates.size == 2 }
        runBlocking { container.sessionRepository.end(focus, EndReason.COIN, null) }
        assertTrue("Night is LOCKED but its switch is off", state.await("closed") { it.finished }.finished)
        assertTrue(container.sessionRepository.isLocked(night))
    }
}
