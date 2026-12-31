package dev.milo.minimal.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import java.io.File
import kotlinx.coroutines.CoroutineScope

/** The app's settings store with another [file]. */
fun settingsStore(scope: CoroutineScope, file: () -> File): DataStore<Preferences> =
    SettingsStore(PreferenceDataStoreFactory.create(scope = scope, produceFile = file))
