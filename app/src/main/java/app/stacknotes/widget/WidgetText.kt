package app.stacknotes.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.core.content.res.ResourcesCompat
import app.stacknotes.R
import app.stacknotes.ui.HAND_SCALE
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

    /** The font and size [WidgetText] draws with: the same as the app's [app.stacknotes.ui.hand]. */
    fun resolve(context: Context, face: Face, sizeSp: Float): Pair<Typeface, Float> = when (face) {
        Face.HAND -> typeface(context, R.font.caveat_regular) to sizeSp * HAND_SCALE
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
        fadeOverflow: Boolean = false,
    ): Rendered {
        val dm = context.resources.displayMetrics
        val (tf, size) = resolve(context, face, sizeSp)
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
        val desired = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1)
        if (fadeOverflow) return renderFaded(text, paint, desired, maxW, lineHeightPx, dm.density)
        val width = min(maxW, desired)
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

    /** One line; if it is too long it runs to the edge and fades out over the last 28dp. */
    private fun renderFaded(text: String, paint: TextPaint, desired: Int, maxW: Int, lineHeightPx: Float, density: Float): Rendered {
        val width = min(maxW, desired)
        val height = ceil(lineHeightPx).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val fm = paint.fontMetrics
        val baseline = (height - (fm.descent - fm.ascent)) / 2f - fm.ascent
        canvas.drawText(text, 0f, baseline, paint)
        if (desired > maxW) {
            val fade = 28f * density
            val mask = Paint().apply {
                shader = LinearGradient(width - fade, 0f, width.toFloat(), 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            canvas.drawRect(width - fade, 0f, width.toFloat(), height.toFloat(), mask)
        }
        return Rendered(bmp, width / density, height / density)
    }

    class Rendered(val bitmap: Bitmap, val widthDp: Float, val heightDp: Float)
}
