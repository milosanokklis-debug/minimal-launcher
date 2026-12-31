package dev.milo.minimal.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.milo.minimal.R
import dev.milo.minimal.drawer.rowAlignment
import dev.milo.minimal.theme.BackdropProvider
import dev.milo.minimal.theme.LocalMinimalTheme
import dev.milo.minimal.theme.LocalWallpaperColor
import dev.milo.minimal.theme.MinimalTheme
import dev.milo.minimal.theme.MinimalThemeProvider
import dev.milo.minimal.theme.PLATE_OUTSET
import dev.milo.minimal.theme.ThemeInfo
import dev.milo.minimal.theme.homeBackgroundOf
import dev.milo.minimal.theme.plate
import dev.milo.minimal.theme.previewPage
import dev.milo.minimal.widgets.Line

const val THEME_PREVIEW_TAG = "themePreview"

private val PREVIEW_HEIGHT = 120.dp
private val PREVIEW_SHAPE = RoundedCornerShape(12.dp)
private const val MAX_CLOCK_SP = 40f
private const val MAX_LABEL_SP = 16f

/** The name and preview of a theme; a tap picks it. Only an imported one can be deleted. */
@Composable
internal fun ThemeRow(info: ThemeInfo, isActive: Boolean, onPick: () -> Unit, onDelete: () -> Unit) = Column(
    Modifier.fillMaxWidth(),
    horizontalAlignment = rowAlignment(LocalMinimalTheme.current),
) {
    ThemeChoice(info, isActive, onPick)
    if (info.source == ThemeInfo.Source.IMPORTED) {
        val label = stringResource(R.string.theme_delete_named, info.name)
        TextButton(onDelete, Modifier.semantics { contentDescription = label }) {
            Text(stringResource(R.string.theme_delete_button), Modifier.plate())
        }
    }
}

@Composable
private fun ThemeChoice(info: ThemeInfo, isActive: Boolean, onPick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .selectable(isActive, role = Role.RadioButton, onClick = onPick)
            .padding(vertical = LocalMinimalTheme.current.spacing.rowDp.dp / 2),
    ) {
        Line(info.name, if (isActive) colors.primary else colors.onBackground)
        ThemePreview(info.theme, if (isActive) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outline))
    }
}

/** A small home screen in [theme]. Its text sizes have a maximum, and it only gets higher with a large system font. */
@Composable
private fun ThemePreview(theme: MinimalTheme, frame: BorderStroke) = PreviewTheme(theme) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = PREVIEW_HEIGHT)
            .clip(PREVIEW_SHAPE)
            .previewPage(homeBackgroundOf(theme))
            .border(frame, PREVIEW_SHAPE)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clearAndSetSemantics { testTag = THEME_PREVIEW_TAG },
        horizontalAlignment = rowAlignment(theme),
    ) {
        Sample(R.string.preview_clock, type.displayLarge, MAX_CLOCK_SP, colors.onBackground)
        Sample(R.string.preview_favorite, type.bodyLarge, MAX_LABEL_SP, colors.onBackground)
        Sample(R.string.preview_dim, type.bodyLarge, MAX_LABEL_SP, colors.onSurfaceVariant)
    }
}

/** The colors that home has with [theme] and nothing else chosen. */
@Composable
private fun PreviewTheme(theme: MinimalTheme, content: @Composable () -> Unit) {
    val wallpaper = LocalWallpaperColor.current
    MinimalThemeProvider(theme) { BackdropProvider(ownText = null, wallpaper, content) }
}

@Composable
private fun Sample(text: Int, style: TextStyle, maxSp: Float, color: Color) = Text(
    stringResource(text),
    Modifier.plate(PLATE_OUTSET),
    color = color,
    maxLines = 1,
    style = style.copy(fontSize = minOf(style.fontSize.value, maxSp).sp),
)
