package file.manager.app.ui

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import file.manager.app.R

/** True on Android TV / devices without a touchscreen. */
val LocalIsTv = staticCompositionLocalOf { false }

/** Colour used for everything related to deleting (configurable in settings). */
val LocalDeleteColor = compositionLocalOf { Color(0xFFE53935) }

/** Shared Coil loader (images, GIF, SVG, video frames) used for thumbnails. */
val LocalThumbLoader = staticCompositionLocalOf<coil.ImageLoader?> { null }

/** Animation speed multiplier from settings: 0 = animations disabled, 1 = normal, 2 = twice as fast. */
val LocalAnimScale = compositionLocalOf { 1f }

fun <T> animSpec(scale: Float, ms: Int = 300): FiniteAnimationSpec<T> =
    if (scale <= 0f) snap() else tween((ms / scale).toInt().coerceAtLeast(1))

/** True when a custom background is shown, so panels become slightly translucent. */
val LocalBackdrop = compositionLocalOf { false }

@Composable
fun panelColor(): Color =
    MaterialTheme.colorScheme.surface.copy(alpha = if (LocalBackdrop.current) 0.84f else 1f)

@Composable
fun cardColor(): Color =
    if (LocalBackdrop.current) MaterialTheme.colorScheme.surface.copy(alpha = 0.62f) else Color.Transparent

/** Visible focus ring for D-pad / keyboard navigation. Must be placed BEFORE clickable(). */
fun Modifier.tvFocus(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.primary
    this
        .onFocusChanged { focused = it.hasFocus }
        .then(if (focused) Modifier.border(2.dp, color, shape) else Modifier)
}

val AccentPalette: List<Int> = listOf(
    0xFF2F6BFF, 0xFF00897B, 0xFF2E9E5B, 0xFF7CB342, 0xFFF9A825, 0xFFF57C00,
    0xFFD32F2F, 0xFFE91E63, 0xFF7B3FE4, 0xFF5C6BC0, 0xFF546E7A, 0xFF8D6E63,
).map { it.toInt() }

fun parseHex(s: String): Int? {
    val h = s.removePrefix("#")
    if (h.length != 6) return null
    return h.toLongOrNull(16)?.let { (0xFF000000L or it).toInt() }
}

@Composable
fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .tvFocus(CircleShape)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            val tint = if (color.luminanceSafe() > 0.5f) Color.Black else Color.White
            Icon(Icons.Filled.Check, contentDescription = null, tint = tint)
        }
    }
}

private fun Color.luminanceSafe(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** Palette of colours plus a "custom colour" swatch that opens a hex dialog. [leading] is drawn first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPalette(
    selected: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    colors: List<Int> = AccentPalette,
    leading: (@Composable () -> Unit)? = null,
) {
    var showHex by remember { mutableStateOf(false) }
    FlowRow(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leading?.invoke()
        colors.forEach { c -> Swatch(Color(c), selected == c) { onPick(c) } }
        val custom = selected != 0 && selected !in colors
        Box(
            Modifier
                .size(40.dp)
                .tvFocus(CircleShape)
                .clip(CircleShape)
                .background(if (custom) Color(selected) else MaterialTheme.colorScheme.surfaceVariant)
                .clickable { showHex = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Palette,
                contentDescription = stringResource(R.string.custom_color),
                tint = if (custom) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (showHex) {
        HexDialog(
            initial = if (selected != 0) selected else AccentPalette[0],
            onDismiss = { showHex = false },
            onConfirm = {
                showHex = false
                onPick(it)
            },
        )
    }
}

@Composable
fun HexDialog(initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var text by remember { mutableStateOf(String.format("%06X", initial and 0xFFFFFF)) }
    val parsed = parseHex(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.custom_color)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isLetterOrDigit() || it == '#' }.take(7) },
                    singleLine = true,
                    label = { Text("#RRGGBB") },
                    isError = parsed == null,
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(parsed ?: initial)),
                )
            }
        },
        confirmButton = {
            TextButton(enabled = parsed != null, onClick = { parsed?.let(onConfirm) }) {
                Text(stringResource(R.string.ok))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
