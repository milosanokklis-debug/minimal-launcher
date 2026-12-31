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

/** What a swipe to the right on home opens. */
sealed interface SwipeApp {
    /** The phone's own camera app, whichever that is. */
    data object Camera : SwipeApp

    data class Chosen(val app: AppEntry) : SwipeApp

    /** The user chose an app that is not on the phone. */
    data object Missing : SwipeApp
}
