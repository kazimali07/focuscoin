package com.focuscoin.app.ui.websites

/** Why the typed website was not added (SPEC 12.7). */
sealed interface WebsiteInputError {
    data object Invalid : WebsiteInputError
    data class Duplicate(val domain: String) : WebsiteInputError
}

/**
 * [sites] are the blocked domains, alphabetical. While [locked], sites can be added but not removed (R14).
 * [profileLabel] is the profile name, shown above the title multi-profile only (SPEC 13.5).
 * [blockAdult] is the profile's "Block adult sites" switch and [adultCount] the size of the built-in
 * list (SPEC 14.4). While [locked] the switch can be turned on but not off.
 */
data class WebsitesUiState(
    val sites: List<String> = emptyList(),
    val locked: Boolean = false,
    val input: String = "",
    val error: WebsiteInputError? = null,
    val profileLabel: String? = null,
    val blockAdult: Boolean = false,
    val adultCount: Int = 0,
) {
    val canAdd: Boolean get() = input.isNotBlank()

    /** SPEC 14.4: disabled when the profile is LOCKED and the switch is on. */
    val adultSwitchEnabled: Boolean get() = !(locked && blockAdult)
}

data class WebsitesCallbacks(
    val onBack: () -> Unit,
    val onInputChange: (String) -> Unit,
    val onAdd: () -> Unit,
    val onRemove: (domain: String) -> Unit,
    val onBlockAdultChange: (Boolean) -> Unit = {},
)
