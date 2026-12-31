package dev.milo.minimal.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import dev.milo.minimal.R
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.ThemeAlignment
import dev.milo.minimal.theme.plate

/** What the Home button sends. */
fun homeIntent(): Intent =
    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Whether the Home button opens Minimal. While Android would ask which app to use, it does not. */
fun Context.isHomeApp(): Boolean =
    packageManager.resolveActivity(homeIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName == packageName

/** Opens Android's choice of the home app, or of all default apps on a phone without a screen of its own for that. */
fun Context.openHomeAppChoice() {
    val opened = listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).any(::opens)
    if (!opened) Toast.makeText(this, R.string.home_app_no_settings, Toast.LENGTH_LONG).show()
}

private fun Context.opens(settings: String) = try {
    startActivity(Intent(settings))
    true
} catch (error: ActivityNotFoundException) {
    Log.w("HomeApp", "no screen for $settings", error)
    false
} catch (error: SecurityException) {
    Log.w("HomeApp", "not allowed to open $settings", error)
    false
}

@Composable
internal fun HomeAppHint(onClick: () -> Unit) {
    val theme = LocalMinimalTheme.current
    Text(
        stringResource(R.string.home_app_choose),
        Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .wrapContentHeight()
            .padding(vertical = theme.spacing.rowDp.dp / 2)
            .plate(),
        color = MaterialTheme.colorScheme.onBackground,
        textAlign = when (theme.alignment) {
            ThemeAlignment.START -> TextAlign.Start
            ThemeAlignment.CENTER -> TextAlign.Center
            ThemeAlignment.END -> TextAlign.End
        },
        textDecoration = TextDecoration.Underline,
        style = MaterialTheme.typography.bodyLarge,
    )
}
