package dev.milo.minimal.apps

/** An app as the home screen and drawer show it: [label] is the app's own name, [customLabel] the user's. */
data class AppEntry(
    val key: AppKey,
    val label: String,
    val customLabel: String?,
    val hidden: Boolean,
    val isWorkProfile: Boolean,
) {
    val displayName get() = customLabel ?: label
}
