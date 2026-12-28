package com.focuscoin.app.ui.coins

import android.app.Application
import android.nfc.Tag
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focuscoin.app.AppContainer
import com.focuscoin.app.R
import com.focuscoin.app.data.Profile
import com.focuscoin.app.domain.ActiveBlock
import com.focuscoin.app.domain.Profiles
import com.focuscoin.app.domain.WriteResult
import com.focuscoin.app.nfc.ScannedTag
import com.focuscoin.app.ui.common.SystemStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The add-coin flow (SPEC 6.4, 13.5), used by the full-screen route and by onboarding step 3
 * ([inOnboarding]: no profile group, the coin goes to the first profile).
 *
 * On the name step the coin goes to the chosen profile, or to a new one created with it in one
 * transaction. The default choice is the first IDLE profile, or "New profile" when none is idle; a
 * chosen profile that becomes LOCKED falls back to that default. The step, the names, the scanned UID
 * and the choice are kept in [saved], so the flow survives process recreation.
 */
class AddCoinViewModel(
    private val app: Application,
    private val container: AppContainer,
    private val saved: SavedStateHandle = SavedStateHandle(),
    private val inOnboarding: Boolean = false,
) : ViewModel() {
    private val system = SystemStatus(app)
    private val _state = MutableStateFlow(restore())
    private val choice = saved.getStateFlow(KEY_CHOICE, CHOICE_DEFAULT)

    private var pendingUid: String? = saved[KEY_UID]
    private var pendingWritten: Boolean = saved[KEY_WRITTEN] ?: false
    private var pendingTag: Tag? = null
    private var busy = false

    val state: StateFlow<AddCoinUiState> = combine(
        _state, choice, container.profileRepository.profiles, container.activeBlocks,
    ) { s, c, profiles, active -> withProfiles(s, c, profiles, active) }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            withProfiles(_state.value, choice.value, container.profileRepository.profiles.value, container.activeBlocks.value),
        )

    private fun withProfiles(s: AddCoinUiState, c: Long, profiles: List<Profile>, active: List<ActiveBlock>): AddCoinUiState {
        if (inOnboarding) return s.copy(showProfileGroup = false)
        val locked = active.map { it.profileId }.toSet()
        val options = profiles.map { ProfileOption(it.id, it.name, it.id in locked) }
        return s.copy(showProfileGroup = true, profileOptions = options, selectedProfileId = effectiveChoice(c, options))
    }

    /** The profile a save would use now; null means "New profile". */
    private fun effectiveChoice(c: Long, options: List<ProfileOption>): Long? {
        if (c == CHOICE_NEW) return null
        val explicit = options.firstOrNull { it.id == c && !it.locked }
        return explicit?.id ?: options.firstOrNull { !it.locked }?.id
    }

    private fun restore() = AddCoinUiState(
        step = if (saved.get<String>(KEY_UID) != null && saved.get<Boolean>(KEY_NAME_STEP) == true) AddCoinStep.NAME else AddCoinStep.SCAN,
        setupAnyScreen = saved[KEY_SETUP] ?: true,
        nfc = system.nfc(),
        name = saved[KEY_NAME] ?: "",
        writeFailed = saved[KEY_WRITE_FAILED] ?: false,
        newProfileName = saved[KEY_NEW_NAME] ?: "",
    )

    /** Start receiving scanned tags; close the handle when the screen pauses. */
    fun registerScanner(): AutoCloseable = container.nfcRouter.registerScanner(::onScanned)

    fun refreshNfc() {
        val now = system.nfc()
        _state.update { it.copy(nfc = now) }
    }

    fun onSetupChange(value: Boolean) {
        saved[KEY_SETUP] = value
        _state.update { it.copy(setupAnyScreen = value) }
    }

    fun onNameChange(value: String) {
        val name = value.take(CoinName.MAX_LENGTH)
        saved[KEY_NAME] = name
        _state.update { it.copy(name = name) }
    }

    /** Chooses an existing profile, or "New profile" for null. A LOCKED profile cannot be chosen (R6). */
    fun onSelectProfile(profileId: Long?) {
        if (profileId != null && container.sessionRepository.isLocked(profileId)) return
        saved[KEY_CHOICE] = profileId ?: CHOICE_NEW
        _state.update { it.copy(profileNameError = null) }
    }

    /** Editing the new profile's name clears a previous error. */
    fun onNewProfileNameChange(value: String) {
        val name = value.take(Profiles.MAX_NAME_LENGTH)
        saved[KEY_NEW_NAME] = name
        _state.update { it.copy(newProfileName = name, profileNameError = null) }
    }

    /** A tag arrived while the add-coin screen is waiting for one. Ignored outside the scan step. */
    fun onScanned(tag: ScannedTag) {
        if (_state.value.step != AddCoinStep.SCAN || busy) return
        busy = true
        viewModelScope.launch {
            try {
                val existing = container.coinRepository.findByUid(tag.uidHex)
                if (existing != null) {
                    _state.update { it.copy(duplicateName = existing.name) }
                    return@launch
                }
                val requested = _state.value.setupAnyScreen
                val written = requested && container.coinWriter.write(tag.tag)
                val count = container.coinRepository.coins.first().size
                val name = app.getString(R.string.add_coin_default_name, count + 1)
                pendingUid = tag.uidHex
                pendingTag = tag.tag
                pendingWritten = written
                saved[KEY_UID] = tag.uidHex
                saved[KEY_WRITTEN] = written
                saved[KEY_NAME] = name
                saved[KEY_WRITE_FAILED] = requested && !written
                saved[KEY_NAME_STEP] = true
                _state.update {
                    it.copy(step = AddCoinStep.NAME, duplicateName = null, name = name, writeFailed = requested && !written)
                }
            } finally {
                busy = false
            }
        }
    }

    fun save() {
        val uid = pendingUid ?: return
        val current = state.value
        if (current.saving || !CoinName.isValid(current.name)) return
        when {
            inOnboarding -> saveToExisting(uid, current, container.profileRepository.first()?.id ?: return)
            current.selectedProfileId == null -> saveToNewProfile(uid, current)
            else -> saveToExisting(uid, current, current.selectedProfileId)
        }
    }

    private fun saveToExisting(uid: String, current: AddCoinUiState, profileId: Long) {
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = container.coinRepository.add(uid, current.name, pendingWritten, profileId)
            when (result.result) {
                WriteResult.OK -> {
                    container.nfcRouter.hold(pendingTag)
                    _state.update { it.copy(saving = false, finished = true) }
                }
                // Onboarding has no other profile to offer; elsewhere the LOCKED profile's row is now disabled.
                WriteResult.SESSION_ACTIVE -> _state.update { it.copy(saving = false, finished = inOnboarding) }
                WriteResult.DUPLICATE -> backToScan(result.coin?.name)
                else -> _state.update { it.copy(saving = false) }
            }
        }
    }

    private fun saveToNewProfile(uid: String, current: AddCoinUiState) {
        if (Profiles.cleanName(current.newProfileName) == null) {
            _state.update { it.copy(profileNameError = ProfileNameError.Empty) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = container.coinRepository.addToNewProfile(uid, current.name, pendingWritten, current.newProfileName)
            when (result.result) {
                WriteResult.OK -> {
                    container.nfcRouter.hold(pendingTag)
                    _state.update { it.copy(saving = false, finished = true, savedNewProfileId = result.coin?.profileId) }
                }
                WriteResult.INVALID_PROFILE_NAME -> _state.update { it.copy(saving = false, profileNameError = ProfileNameError.Empty) }
                WriteResult.DUPLICATE_PROFILE_NAME -> {
                    val taken = container.profileRepository.profiles.value
                        .firstOrNull { Profiles.sameName(it.name, current.newProfileName) }?.name
                        ?: Profiles.cleanName(current.newProfileName).orEmpty()
                    _state.update { it.copy(saving = false, profileNameError = ProfileNameError.Duplicate(taken)) }
                }
                WriteResult.DUPLICATE -> backToScan(result.coin?.name)
                else -> _state.update { it.copy(saving = false) }
            }
        }
    }

    private fun backToScan(duplicateName: String?) {
        saved[KEY_NAME_STEP] = false
        _state.update { it.copy(saving = false, step = AddCoinStep.SCAN, duplicateName = duplicateName) }
    }

    /** Back to a fresh scan step, keeping the switch and NFC state. */
    fun reset() {
        pendingUid = null
        pendingWritten = false
        pendingTag = null
        listOf(KEY_UID, KEY_WRITTEN, KEY_NAME, KEY_WRITE_FAILED, KEY_NAME_STEP, KEY_NEW_NAME).forEach { saved.remove<Any>(it) }
        // Set, not removed: removing a key detaches the StateFlow that [choice] reads.
        saved[KEY_CHOICE] = CHOICE_DEFAULT
        _state.update { AddCoinUiState(setupAnyScreen = it.setupAnyScreen, nfc = it.nfc) }
    }

    private companion object {
        const val KEY_UID = "uid"
        const val KEY_WRITTEN = "written"
        const val KEY_NAME = "name"
        const val KEY_WRITE_FAILED = "writeFailed"
        const val KEY_NAME_STEP = "nameStep"
        const val KEY_SETUP = "setupAnyScreen"
        const val KEY_NEW_NAME = "newProfileName"
        const val KEY_CHOICE = "profileChoice"

        /** No explicit choice: the first IDLE profile, or "New profile" when none is idle. */
        const val CHOICE_DEFAULT = 0L
        const val CHOICE_NEW = -1L
    }
}
