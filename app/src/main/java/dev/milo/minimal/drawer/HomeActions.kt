package dev.milo.minimal.drawer

import dev.milo.minimal.apps.AppKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** What the app menu asks of the home screen. The favorites and folders section implements it. */
interface HomeActions {
    fun isFavorite(key: AppKey): Flow<Boolean>

    suspend fun toggleFavorite(key: AppKey)

    suspend fun addToFolder(key: AppKey)
}

/** Stands in until the home screen has favorites and folders: nothing is a favorite and the actions do nothing. */
object NoHomeActions : HomeActions {
    override fun isFavorite(key: AppKey) = flowOf(false)

    override suspend fun toggleFavorite(key: AppKey) = Unit

    override suspend fun addToFolder(key: AppKey) = Unit
}
