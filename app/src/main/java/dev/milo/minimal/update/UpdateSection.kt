package dev.milo.minimal.update

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import dev.milo.minimal.BuildConfig
import dev.milo.minimal.R
import dev.milo.minimal.settings.ActionButton
import dev.milo.minimal.widgets.Line

/** One line that tells of a newer version, when a check found one. */
@Composable
internal fun UpdateNotice(viewModel: UpdateViewModel) {
    val version by viewModel.newerVersion.collectAsState()
    version?.let { Line(stringResource(R.string.update_notice, it), MaterialTheme.colorScheme.primary) }
}

/** The installed version, the way to a newer one, and the switch for the daily check. */
@Composable
internal fun UpdateSection(viewModel: UpdateViewModel) {
    val state by viewModel.state.collectAsState()
    val checksDaily by viewModel.checksDaily.collectAsState()

    Line(stringResource(R.string.update_installed, BuildConfig.VERSION_NAME), MaterialTheme.colorScheme.onBackground)
    when (val current = state) {
        UpdateState.Idle -> {}
        UpdateState.Checking -> Status(stringResource(R.string.update_checking))
        UpdateState.UpToDate -> Status(stringResource(R.string.update_none))
        is UpdateState.Available -> {
            Status(stringResource(R.string.update_available, current.release.versionName))
            ActionButton(R.string.update_download) { viewModel.download(current.release) }
        }
        is UpdateState.Downloading -> {
            val text = stringResource(R.string.update_downloading, current.release.versionName, current.percent)
            Line(text, MaterialTheme.colorScheme.onBackground)
            LinearProgressIndicator({ current.percent / 100f }, Modifier.fillMaxWidth())
            ActionButton(R.string.update_cancel) { viewModel.cancel(current) }
        }
        is UpdateState.NeedsPermission -> {
            Status(stringResource(R.string.update_permission, current.versionName))
            ActionButton(R.string.update_permission_open, viewModel::askPermission)
        }
        is UpdateState.Downloaded -> {
            Status(stringResource(R.string.update_downloaded, current.versionName))
            ActionButton(R.string.update_install, viewModel::install)
        }
        is UpdateState.Failed -> Status(stringResource(current.problem.text))
    }
    if (state !is UpdateState.Checking && state !is UpdateState.Downloading) {
        ActionButton(R.string.update_check, viewModel::check)
    }
    DailyCheckSwitch(checksDaily, viewModel::setChecksDaily)
}

@Composable
private fun Status(text: String) = Line(
    text,
    MaterialTheme.colorScheme.onBackground,
    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
)

@Composable
private fun DailyCheckSwitch(isOn: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier
        .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
        .minimumInteractiveComponentSize(),
    verticalAlignment = Alignment.CenterVertically,
) {
    Line(stringResource(R.string.update_daily), MaterialTheme.colorScheme.onBackground, Modifier.weight(1f))
    Switch(isOn, onCheckedChange = null)
}

private val UpdateProblem.text: Int
    @StringRes get() = when (this) {
        UpdateProblem.OFFLINE -> R.string.update_offline
        UpdateProblem.TIMEOUT -> R.string.update_timeout
        UpdateProblem.NO_RELEASE -> R.string.update_no_release
        UpdateProblem.RATE_LIMIT -> R.string.update_rate_limit
        UpdateProblem.SERVER, UpdateProblem.BAD_ANSWER -> R.string.update_bad_answer
        UpdateProblem.NO_APK -> R.string.update_no_apk
        UpdateProblem.CUT_OFF -> R.string.update_cut_off
        UpdateProblem.NOT_SAVED -> R.string.update_not_saved
        UpdateProblem.UNREADABLE_APK -> R.string.update_unreadable
        UpdateProblem.WRONG_PACKAGE -> R.string.update_wrong_package
        UpdateProblem.WRONG_CERTIFICATE, UpdateProblem.NO_CERTIFICATE -> R.string.update_wrong_certificate
        UpdateProblem.NOT_NEWER -> R.string.update_not_newer
        UpdateProblem.NO_INSTALLER -> R.string.update_no_installer
    }
