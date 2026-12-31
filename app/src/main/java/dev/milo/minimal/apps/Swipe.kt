package dev.milo.minimal.apps

import androidx.annotation.StringRes
import dev.milo.minimal.R

/**
 * A swipe on home that opens an app the user can choose. The choice is stored as [storedName]; without one the swipe
 * does what [defaultName] says.
 */
enum class Swipe(val storedName: String, @StringRes val label: Int, @StringRes val defaultName: Int) {
    RIGHT("swipe_app", R.string.option_swipe_right, R.string.swipe_camera),
    DOWN("swipe_down_app", R.string.option_swipe_down, R.string.swipe_notifications),
    UP("swipe_up_app", R.string.option_swipe_up, R.string.swipe_nothing),
}
