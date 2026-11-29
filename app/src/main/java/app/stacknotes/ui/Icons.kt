package app.stacknotes.ui

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Stroke icons from the design, as SVG path data on a 24 grid. */
object Paths {
    const val Plus = "M12 6v12M6 12h12"
    const val Check = "M5 12.5l4.5 4.5L19 7.5"
    const val TuckUnder = "M12 4v10M8 10l4 4 4-4M5 20h14"
    const val More = "M12 5h.01M12 12h.01M12 19h.01"
    const val Grip = "M9 6h.01M15 6h.01M9 12h.01M15 12h.01M9 18h.01M15 18h.01"
    const val Trash = "M4 7h16M10 11v6M14 11v6M6 7l1 13h10l1-13M9 7V4h6v3"
    const val Box = "M3 8l9-5 9 5v10l-9 5-9-5zM3 8l9 5 9-5M12 13v10"
    const val Search = "M17.5 11a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0M20 20l-4-4"
    const val Copy = "M9.5 8h9a1.5 1.5 0 0 1 1.5 1.5v9a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 8 18.5v-9A1.5 1.5 0 0 1 9.5 8zM16 8V5.5A1.5 1.5 0 0 0 14.5 4h-9A1.5 1.5 0 0 0 4 5.5v9A1.5 1.5 0 0 0 5.5 16H8"
    const val Pencil = "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4"
    const val Fling = "M4 12h14M13 7l5 5-5 5"
    const val Lift = "M12 3v18M8 7l4-4 4 4M8 17l4 4 4-4"
    const val Mic = "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-3 3a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3zM5.5 11a6.5 6.5 0 0 0 13 0M12 17.5V21"
    const val File = "M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8zM14 3v5h5M9 13h6M9 17h6"
    const val Sync = "M20 11a8 8 0 0 0-14.5-4.5L4 8M4 4v4h4M4 13a8 8 0 0 0 14.5 4.5L20 16M20 20v-4h-4"
    const val PutBack = "M9 14L4 9l5-5M4 9h10a6 6 0 0 1 0 12h-2"
}

/** A decorative stroke icon; pair it with visible text or a contentDescription on its button. */
@Composable
fun StrokeIcon(path: String, color: Color, size: Dp = 18.dp, stroke: Float = 2f, modifier: Modifier = Modifier) {
    val vector = remember(path, stroke) {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
    }
    Image(
        painter = rememberVectorPainter(vector),
        contentDescription = null,
        colorFilter = ColorFilter.tint(color.copy(alpha = color.alpha * LocalContentAlpha.current)),
        modifier = modifier.size(size),
    )
}
