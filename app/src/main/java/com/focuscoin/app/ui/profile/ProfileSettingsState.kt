package com.focuscoin.app.ui.profile

/**
 * Profile settings (SPEC 13.5). [found] is false until the profile is read, and again once it no
 * longer exists. [renaming] and [confirmingDelete] say which dialog is open. [duplicateName] is the
 * name of the existing profile a rename collided with, shown as "You already have a profile called {name}".
 */
data class ProfileSettingsUiState(
    val found: Boolean = false,
    val name: String = "",
    val allowEmergency: Boolean = true,
    val locked: Boolean = false,
    val onlyProfile: Boolean = false,
    val renaming: Boolean = false,
    val duplicateName: String? = null,
    val confirmingDelete: Boolean = false,
    /** True once the profile has been deleted from this screen. */
    val deleted: Boolean = false,
) {
    /** The switch can always be turned off, but not on while the profile is LOCKED (R6, R14). */
    val switchEnabled: Boolean get() = !(locked && !allowEmergency)

    /** A LOCKED profile and the only profile cannot be deleted (R15). */
    val deleteEnabled: Boolean get() = !locked && !onlyProfile
}

data class ProfileSettingsCallbacks(
    val onBack: () -> Unit,
    val onStartRename: () -> Unit,
    val onRenameTextChange: () -> Unit,
    val onRename: (String) -> Unit,
    val onRenameDismiss: () -> Unit,
    val onAllowEmergencyChange: (Boolean) -> Unit,
    val onDeleteRequest: () -> Unit,
    val onDeleteConfirm: () -> Unit,
    val onDeleteDismiss: () -> Unit,
)
