package app.stacknotes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import app.stacknotes.widget.WidgetText
import app.stacknotes.widget.WidgetText.Face
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Widget text must be drawn with the app's fonts, never the launcher's system fonts. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "xhdpi", application = android.app.Application::class)
class WidgetTextTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun font(res: Int) = ResourcesCompat.getFont(ctx, res)!!
    private fun render(text: String, face: Face = Face.HAND) =
        WidgetText.render(ctx, text, face, 23f, 0xFF2B2618.toInt(), maxWidthDp = 139f, maxHeightDp = 79f, lineHeightSp = 25f).bitmap

    /** The same text drawn with the system's default face, to show it differs. */
    private fun renderWithSystemFont(text: String): Bitmap {
        val ours = render(text)
        val bmp = Bitmap.createBitmap(ours.width, ours.height, Bitmap.Config.ARGB_8888)
        val p = android.text.TextPaint(android.text.TextPaint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT; textSize = 46f; color = 0xFF2B2618.toInt() }
        android.text.StaticLayout.Builder.obtain(text, 0, text.length, p, ours.width).build().draw(Canvas(bmp))
        return bmp
    }

    @Test fun picksTheAppsHandwriting() {
        assertEquals(font(R.font.caveat_regular) to 23f * 1.25f, WidgetText.resolve(ctx, Face.HAND, 23f))
        assertEquals(font(R.font.inter_bold), WidgetText.resolve(ctx, Face.INTER_BOLD, 10f).first)
    }

    @Test fun drawsWithThemNotTheSystemFont() {
        for (t in listOf("Buy wall anchors", "Купить дюбели для полки")) {
            assertFalse("“$t” looks like the system font", render(t).sameAs(renderWithSystemFont(t)))
        }
    }

    /** Pixel-for-pixel the same as drawing with the font file itself. */
    @Test fun matchesTheFontFiles() {
        fun direct(text: String, file: String, sizeSp: Float): Bitmap {
            val ours = render(text)
            val bmp = Bitmap.createBitmap(ours.width, ours.height, Bitmap.Config.ARGB_8888)
            val (_, size) = WidgetText.resolve(ctx, Face.HAND, 23f)
            val p = android.text.TextPaint(android.text.TextPaint.ANTI_ALIAS_FLAG or android.text.TextPaint.SUBPIXEL_TEXT_FLAG).apply {
                typeface = Typeface.createFromFile(File("src/main/res/font/$file.ttf"))
                textSize = size * ctx.resources.displayMetrics.scaledDensity
                color = 0xFF2B2618.toInt()
            }
            val fm = p.fontMetrics
            val extra = 25f * ctx.resources.displayMetrics.scaledDensity - (fm.descent - fm.ascent)
            android.text.StaticLayout.Builder.obtain(text, 0, text.length, p, ours.width)
                .setMaxLines(3).setEllipsize(android.text.TextUtils.TruncateAt.END).setLineSpacing(extra, 1f).setIncludePad(false)
                .build().draw(Canvas(bmp))
            return bmp
        }
        assertEquals(true, render("Buy wall anchors").sameAs(direct("Buy wall anchors", "caveat_regular", 23f)))
        assertEquals(true, render("Купить дюбели для полки").sameAs(direct("Купить дюбели для полки", "caveat_regular", 23f)))
    }

    @Test fun longProjectNamesFadeOutInsteadOfWrapping() {
        val long = WidgetText.render(ctx, "Write a tiny Forth interpreter and a bootloader for it", Face.HAND, 18f,
            0xFF2B2618.toInt(), maxWidthDp = 119f, lineHeightSp = 23.4f, fadeOverflow = true)
        assertEquals(119f, long.widthDp, 0.5f)
        assertEquals(23.4f, long.heightDp, 1f) // one line
        val b = long.bitmap
        val lastColumnInk = (0 until b.height).maxOf { android.graphics.Color.alpha(b.getPixel(b.width - 1, it)) }
        val midInk = (0 until b.height).maxOf { y -> (b.width / 3 until b.width / 2).maxOf { x -> android.graphics.Color.alpha(b.getPixel(x, y)) } }
        assertEquals(true, lastColumnInk <= 8) // faded out at the edge (to within a pixel)
        assertEquals(255, midInk)           // solid ink before the fade

        val short = WidgetText.render(ctx, "Forth", Face.HAND, 18f, 0xFF2B2618.toInt(), maxWidthDp = 119f, lineHeightSp = 23.4f, fadeOverflow = true)
        assertEquals(true, short.widthDp < 60f) // fits: no fade, no padding
    }

    /** The two 1×1 quick-add widgets, on the design's home-screen green, at 76dp cells. */
    @Test fun quickNoteWidgets() {
        val d = ctx.resources.displayMetrics.density
        val cell = (76 * d).toInt()
        val out = Bitmap.createBitmap(cell * 2 + (13 * d).toInt() + 2 * (20 * d).toInt(), cell + 2 * (20 * d).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(out).apply { drawColor(0xFF33413B.toInt()) }
        listOf(R.drawable.quick_note_write, R.drawable.quick_note_dictate).forEachIndexed { i, res ->
            val x = (20 * d).toInt() + i * (cell + (13 * d).toInt())
            val y = (20 * d).toInt()
            androidx.core.content.ContextCompat.getDrawable(ctx, res)!!.apply { setBounds(x, y, x + cell, y + cell) }.draw(c)
        }
        // The sticky's yellow is there, not just the shadow.
        assertEquals(0xFFF7E27A.toInt(), out.getPixel((20 * d + 38 * d).toInt(), (20 * d + 20 * d).toInt()))
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "9b-quick-note-widgets.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun sample() {
        val samples = listOf("Buy wall anchors", "Купить дюбели для полки", "Reply to the landlord about Friday and the rent")
        val bmps = samples.map { render(it) }
        val out = Bitmap.createBitmap(bmps.sumOf { it.width + 40 } + 40, bmps.maxOf { it.height } + 80, Bitmap.Config.ARGB_8888)
        val c = Canvas(out).apply { drawColor(0xFFF7E27A.toInt()) }
        var x = 40f
        bmps.forEach { c.drawBitmap(it, x, 40f, null); x += it.width + 40 }
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        File(dir, "9-widget-text.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
