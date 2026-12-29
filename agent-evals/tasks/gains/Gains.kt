package app

import androidx.compose.ui.Modifier

/** Dims each third of the content by its own factor. */
fun Modifier.gains(left: () -> Float, middle: () -> Float, right: () -> Float): Modifier = this // TODO
