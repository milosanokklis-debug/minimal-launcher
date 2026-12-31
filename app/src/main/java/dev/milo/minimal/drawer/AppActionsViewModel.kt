package dev.milo.minimal.drawer

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.R
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import dev.milo.minimal.apps.Swipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What an [AppRow] and its menu do, for each screen that shows apps. */
abstract class AppActionsViewModel(
    protected val repository: AppRepository,
    private val home: HomeActions,
) : ViewModel() {
    /** False when the app is gone. */
    fun launch(key: AppKey) = repository.launch(key)

    /**
     * Opens the app chosen for [swipe]. When none is, a swipe to the right opens the camera and the others call
     * [nothingChosen]. When the app does not open, [tell] gets the text that says why.
     */
    fun openSwipeApp(swipe: Swipe, tell: (Int) -> Unit, nothingChosen: () -> Unit = {}) {
        viewModelScope.launch {
            // Read here, because [AppRepository.swipeApps] may not have the stored choice yet right after a start.
            val key = repository.prefs.swipeApp(swipe).first()
            when {
                key != null -> if (!launch(key)) tell(R.string.swipe_app_gone)
                swipe == Swipe.RIGHT -> if (!repository.launchCamera()) tell(R.string.swipe_no_camera)
                else -> nothingChosen()
            }
        }
    }

    fun isFavorite(key: AppKey) = home.isFavorite(key)

    fun toggleFavorite(key: AppKey) {
        viewModelScope.launch { home.toggleFavorite(key) }
    }

    fun addToFolder(key: AppKey) {
        viewModelScope.launch { home.addToFolder(key) }
    }

    /** A blank [name] brings the app's own label back. */
    fun rename(key: AppKey, name: String) {
        viewModelScope.launch { repository.prefs.rename(key, name) }
    }

    fun hide(key: AppKey) {
        viewModelScope.launch { repository.prefs.setHidden(key, true) }
    }

    fun appInfo(key: AppKey) = repository.appInfo(key)

    fun uninstall(key: AppKey) = repository.uninstall(key)

    suspend fun icon(key: AppKey, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        repository.icon(key)?.toBitmap(sizePx, sizePx)?.asImageBitmap()
    }
}
