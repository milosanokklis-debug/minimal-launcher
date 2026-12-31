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

/** What a [Swipe] opens. */
sealed interface SwipeApp {
    /** The user chose no app, so the swipe does what its [Swipe.defaultName] says. */
    data object Default : SwipeApp

    data class Chosen(val app: AppEntry) : SwipeApp

    /** The user chose an app that is not on the phone. */
    data object Missing : SwipeApp
}
