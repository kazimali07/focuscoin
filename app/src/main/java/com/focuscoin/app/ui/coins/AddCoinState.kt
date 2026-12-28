package com.focuscoin.app.ui.coins

import com.focuscoin.app.nfc.NfcState

enum class AddCoinStep { SCAN, NAME }

/** One radio row of the add-coin "Profile" group (SPEC 13.5). A LOCKED profile is disabled. */
data class ProfileOption(val id: Long, val name: String, val locked: Boolean)

/** Why the "New profile" name was refused on save (SPEC 13.5). */
sealed interface ProfileNameError {
    data object Empty : ProfileNameError
    data class Duplicate(val name: String) : ProfileNameError
}

data class AddCoinUiState(
    val step: AddCoinStep = AddCoinStep.SCAN,
    val setupAnyScreen: Boolean = true,
    val nfc: NfcState = NfcState.ON,
    /** Name of the coin that was just scanned and is already registered. */
    val duplicateName: String? = null,
    val name: String = "",
    val writeFailed: Boolean = false,
    val saving: Boolean = false,
    /** True once the coin has been saved (or the flow has to end). */
    val finished: Boolean = false,
    /** The "Profile" group on the name step; hidden in onboarding, where the coin goes to the first profile. */
    val showProfileGroup: Boolean = false,
    /** Every profile in profile order. */
    val profileOptions: List<ProfileOption> = emptyList(),
    /** The chosen profile; null means "New profile". */
    val selectedProfileId: Long? = null,
    val newProfileName: String = "",
    val profileNameError: ProfileNameError? = null,
    /** The profile created by the save, when the coin went to a new profile. */
    val savedNewProfileId: Long? = null,
) {
    val newProfileChosen: Boolean get() = showProfileGroup && selectedProfileId == null
}

data class AddCoinCallbacks(
    val onSetupChange: (Boolean) -> Unit,
    val onNameChange: (String) -> Unit,
    val onSave: () -> Unit,
    val onClose: () -> Unit,
    val onTurnOnNfc: () -> Unit,
    /** Chooses a profile; null chooses "New profile". */
    val onSelectProfile: (Long?) -> Unit = {},
    val onNewProfileNameChange: (String) -> Unit = {},
)
