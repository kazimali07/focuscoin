package com.focuscoin.app.ui.websites

/** Why the typed website was not added (SPEC 12.7). */
sealed interface WebsiteInputError {
    data object Invalid : WebsiteInputError
    data class Duplicate(val domain: String) : WebsiteInputError
}

/**
 * [sites] are the blocked domains, alphabetical. While [locked], sites can be added but not removed (R14).
 * [profileLabel] is the profile name, shown above the title multi-profile only (SPEC 13.5).
 */
data class WebsitesUiState(
    val sites: List<String> = emptyList(),
    val locked: Boolean = false,
    val input: String = "",
    val error: WebsiteInputError? = null,
    val profileLabel: String? = null,
) {
    val canAdd: Boolean get() = input.isNotBlank()
}

data class WebsitesCallbacks(
    val onBack: () -> Unit,
    val onInputChange: (String) -> Unit,
    val onAdd: () -> Unit,
    val onRemove: (domain: String) -> Unit,
)
