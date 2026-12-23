package dev.milo.minimal.drawer

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.apps.AppKey
import dev.milo.minimal.apps.AppRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What an [AppRow] and its menu do, for each screen that shows apps. */
abstract class AppActionsViewModel(
    protected val repository: AppRepository,
    private val home: HomeActions,
) : ViewModel() {
    /** False when the app is gone. */
    fun launch(key: AppKey) = repository.launch(key)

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
