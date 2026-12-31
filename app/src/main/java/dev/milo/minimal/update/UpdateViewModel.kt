package dev.milo.minimal.update

import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.milo.minimal.settings.UserPrefs
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val PERMISSION_ASKED = "update_permission_asked"

sealed interface UpdateState {
    data object Idle : UpdateState

    data object Checking : UpdateState

    data object UpToDate : UpdateState

    data class Available(val versionName: String) : UpdateState

    data class Downloading(val versionName: String, val percent: Int) : UpdateState

    /** The APK is downloaded, but Android does not let this app install it yet. */
    data class NeedsPermission(val versionName: String) : UpdateState

    data class Downloaded(val versionName: String) : UpdateState

    data class Failed(val problem: UpdateProblem) : UpdateState
}

/** The way from a check to Android's installer. */
class UpdateViewModel(
    private val updater: Updater,
    private val prefs: UserPrefs,
    private val installer: Installer,
    private val saved: SavedStateHandle,
    private val now: () -> Long,
) : ViewModel() {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var work: Job? = null

    val checksDaily: StateFlow<Boolean> = prefs.checksForUpdates
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** The newest version that a check found, null when the installed one is not older. */
    val newerVersion: StateFlow<String?> = prefs.foundUpdate
        .map { it?.takeIf(updater::isNewer) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Shows an update that is already downloaded, and makes the daily check when it is due. Its failures stay quiet. */
    fun onSettingsOpened() {
        viewModelScope.launch {
            if (_state.value == UpdateState.Idle) {
                updater.downloaded()?.let { showWhenIdle(UpdateState.Downloaded(it.versionName)) }
            }
            try {
                if (!saving { prefs.claimDailyCheck(now()) }) return@launch
                find()?.let { showWhenIdle(UpdateState.Available(it.versionName)) }
            } catch (error: UpdateException) {
                Log.i("Updates", "the daily check failed", error)
            }
        }
    }

    /** Goes all the way from the check to Android's installer. A version that is already downloaded is not fetched again. */
    fun update() = work {
        _state.value = UpdateState.Checking
        val release = find()
        if (release == null) {
            _state.value = UpdateState.UpToDate
            return@work
        }
        if (updater.downloaded()?.versionName != release.versionName) download(release)
        openInstaller()
    }

    /** Stops [update] at any point before the installer opens. */
    fun cancel() {
        work?.cancel()
        _state.update { if (it is UpdateState.Downloading) UpdateState.Available(it.versionName) else UpdateState.Idle }
    }

    fun install() = work { openInstaller() }

    /** Opens Android's screen for the permission; [onResume] goes on from there. */
    fun askPermission() = work {
        saved[PERMISSION_ASKED] = true
        installer.askPermission()
    }

    fun onResume() {
        if (saved.remove<Boolean>(PERMISSION_ASKED) == true) install()
    }

    fun setChecksDaily(on: Boolean) {
        viewModelScope.launch { prefs.setChecksForUpdates(on) }
    }

    private suspend fun find(): Release? =
        updater.findNewer().also { saving { prefs.setFoundUpdate(it?.versionName) } }

    private suspend fun download(release: Release) {
        _state.value = UpdateState.Downloading(release.versionName, 0)
        updater.download(release) { percent ->
            _state.update { if (it is UpdateState.Downloading) it.copy(percent = percent) else it }
        }
    }

    private suspend fun openInstaller() {
        val version = updater.downloaded()?.versionName ?: throw UpdateException(UpdateProblem.UNREADABLE_APK)
        if (installer.isAllowed()) {
            _state.value = UpdateState.Downloaded(version)
            installer.open(updater.apk)
        } else {
            _state.value = UpdateState.NeedsPermission(version)
        }
    }

    private fun showWhenIdle(state: UpdateState) {
        _state.compareAndSet(UpdateState.Idle, state)
    }

    /** Runs [action] in place of the one before it, whose blocked network read can take until its timeout to end. */
    private fun work(action: suspend () -> Unit) {
        work?.cancel()
        work = viewModelScope.launch {
            try {
                action()
            } catch (error: UpdateException) {
                ensureActive()
                Log.w("Updates", "no update", error)
                _state.value = UpdateState.Failed(error.problem)
            }
        }
    }
}
