package dev.milo.minimal.drawer

import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.flow.Flow

/** What the app menu asks of the home screen. */
interface HomeActions {
    fun isFavorite(key: AppKey): Flow<Boolean>

    suspend fun toggleFavorite(key: AppKey)

    suspend fun addToFolder(key: AppKey)
}
