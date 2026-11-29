package app.stacknotes.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import app.stacknotes.R
import app.stacknotes.ui.CAVEAT_SCALE
import app.stacknotes.ui.needsCaveat
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Home-screen widgets are drawn by the launcher, which can only use the phone's system fonts.
 * To look exactly like the app, widget text is drawn here with the app's own fonts, into a bitmap
 * the widget shows as an image. The text is still given to the image as its content description.
 */
object WidgetText {
    enum class Face { HAND, INTER_SEMIBOLD, INTER_BOLD }

    private val cache = HashMap<Int, Typeface>()

    private fun typeface(context: Context, res: Int): Typeface =
        cache.getOrPut(res) { ResourcesCompat.getFont(context, res) ?: Typeface.DEFAULT }

    /** The font and size that [WidgetText] uses for [text]: Kalam, or Caveat when it has Cyrillic. */
    fun resolve(context: Context, text: String, face: Face, sizeSp: Float): Pair<Typeface, Float> = when (face) {
        Face.HAND -> if (needsCaveat(text)) typeface(context, R.font.caveat_regular) to sizeSp * CAVEAT_SCALE
        else typeface(context, R.font.kalam_regular) to sizeSp
        Face.INTER_SEMIBOLD -> typeface(context, R.font.inter_semibold) to sizeSp
        Face.INTER_BOLD -> typeface(context, R.font.inter_bold) to sizeSp
    }

    /**
     * Draws [text] wrapped to [maxWidthDp] and cut to the lines that fit [maxHeightDp] (with an
     * ellipsis). Single-line labels shrink to the text's width. Returns the bitmap and its size in dp.
     */
    fun render(
        context: Context,
        text: String,
        face: Face,
        sizeSp: Float,
        color: Int,
        maxWidthDp: Float,
        maxHeightDp: Float = Float.MAX_VALUE,
        lineHeightSp: Float = sizeSp * 1.12f,
        letterSpacingEm: Float = 0f,
    ): Rendered {
        val dm = context.resources.displayMetrics
        val (tf, size) = resolve(context, text, face, sizeSp)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG or TextPaint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = tf
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size, dm)
            this.color = color
            letterSpacing = letterSpacingEm
        }
        val lineHeightPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, lineHeightSp, dm)
        val maxW = max(1, (maxWidthDp * dm.density).toInt())
        val maxLines = if (maxHeightDp == Float.MAX_VALUE) Int.MAX_VALUE
        else max(1, ((maxHeightDp * dm.density) / lineHeightPx).toInt())
        val width = min(maxW, ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1))
        val fm = paint.fontMetrics
        // Fixed line height, as in the app: extra spacing = wanted line height - the font's own.
        val extra = lineHeightPx - (fm.descent - fm.ascent)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setMaxLines(maxLines)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(extra, 1f)
            .setIncludePad(false)
            .build()
        val height = max(1, layout.height)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        layout.draw(Canvas(bmp))
        return Rendered(bmp, width / dm.density, height / dm.density)
    }

    class Rendered(val bitmap: Bitmap, val widthDp: Float, val heightDp: Float)
}
