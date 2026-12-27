package dev.milo.minimal.update

import androidx.compose.runtime.Composable

/** One line that tells of a newer version, when a check found one. */
@Composable
internal fun UpdateNotice(viewModel: UpdateViewModel) = Unit

/** The installed version, the way to a newer one, and the switch for the daily check. */
@Composable
internal fun UpdateSection(viewModel: UpdateViewModel) = Unit
