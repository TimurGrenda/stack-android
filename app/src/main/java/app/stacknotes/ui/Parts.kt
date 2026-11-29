package app.stacknotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.BasicText

/** The pill buttons used everywhere: filled yellow, or outlined on the desk. */
@Composable
fun Pill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
    outline: Color = C.Outline,
    height: Dp = 52.dp,
    fill: Color = C.Note,
    contentPadding: PaddingValues = PaddingValues(horizontal = 8.dp),
    gap: Dp = 8.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(height / 2)
    // Disabled = the whole button at 40%, as in the design. Done with colours, not an alpha layer:
    // a layer whose alpha flips when the button enables could be left undrawn on some phones.
    val a = if (enabled) 1f else 0.4f
    Row(
        modifier = modifier
            .height(height)
            .clip(shape)
            .then(if (filled) Modifier.background(fill.copy(alpha = fill.alpha * a)) else Modifier.border(1.5.dp, outline.copy(alpha = outline.alpha * a), shape))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = if (filled) C.Ink else C.Text),
                onClick = onClick,
            )
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentAlpha provides a) { content() }
    }
}

/** Dims labels and icons inside a disabled [Pill]. */
val LocalContentAlpha = compositionLocalOf { 1f }

@Composable
fun PillLabel(text: String, color: Color) {
    BasicText(text, style = ui(15, FontWeight.SemiBold, color.copy(alpha = color.alpha * LocalContentAlpha.current)), maxLines = 1, softWrap = false)
}

/** A dashed rounded outline, for drop slots, zones and the empty desk. */
fun Modifier.dashed(color: Color, radius: Dp, width: Dp = 2.dp): Modifier = drawBehind {
    val w = width.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
        size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        cornerRadius = CornerRadius(radius.toPx()),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * w, 2 * w))),
    )
}

/** A round icon-only tap target, at least 44dp. */
@Composable
fun IconTap(
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .defaultMinSize(size, size)
            .clip(RoundedCornerShape(size / 2))
            .clickable(role = Role.Button, onClick = onClick)
            .semanticsLabel(label),
        contentAlignment = Alignment.Center,
    ) { content() }
}

fun Modifier.semanticsLabel(label: String): Modifier =
    semantics(mergeDescendants = true) { contentDescription = label }
