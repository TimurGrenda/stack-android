package app.stacknotes

import java.io.File
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The one handwriting font must draw English and Russian notes itself, never via the system fallback.
 * Reads each font file's own character map (Android's Paint.hasGlyph counts fallback fonts too).
 */
class HandFontTest {
    private val latin = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
    private val cyrillic = "АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя"
    private val punctuation = ".,:;!?'\"()-–—…«»“”‘’№%&@#/+=*"

    private fun missing(font: String, text: String): String {
        val chars = cmap(File("src/main/res/font/$font.ttf").readBytes())
        return text.filterNot { it.code in chars }
    }

    /** The characters a TrueType font itself maps (its Unicode BMP cmap, format 4). */
    private fun cmap(bytes: ByteArray): Set<Int> {
        val b = ByteBuffer.wrap(bytes)
        val tables = b.getShort(4).toInt()
        val cmapAt = (0 until tables).map { 12 + it * 16 }.first { String(bytes, it, 4) == "cmap" }.let { b.getInt(it + 8) }
        val subtables = b.getShort(cmapAt + 2).toInt()
        val sub = (0 until subtables).map { cmapAt + 4 + it * 8 }
            .first { b.getShort(it).toInt() == 3 && b.getShort(it + 2).toInt() == 1 }
            .let { cmapAt + b.getInt(it + 4) }
        check(b.getShort(sub).toInt() == 4) { "expected a format 4 cmap" }
        val segs = (b.getShort(sub + 6).toInt() and 0xFFFF) / 2
        val ends = sub + 14
        val starts = ends + segs * 2 + 2
        val deltas = starts + segs * 2
        val offsets = deltas + segs * 2
        val out = HashSet<Int>()
        for (i in 0 until segs) {
            val end = b.getShort(ends + i * 2).toInt() and 0xFFFF
            val start = b.getShort(starts + i * 2).toInt() and 0xFFFF
            val delta = b.getShort(deltas + i * 2).toInt()
            val ro = b.getShort(offsets + i * 2).toInt() and 0xFFFF
            for (c in start..end) {
                if (c == 0xFFFF) continue
                val glyph = if (ro == 0) (c + delta) and 0xFFFF
                else (b.getShort(offsets + i * 2 + ro + (c - start) * 2).toInt() and 0xFFFF).let { if (it == 0) 0 else (it + delta) and 0xFFFF }
                if (glyph != 0) out.add(c)
            }
        }
        return out
    }

    @Test fun handwritingHasEnglishRussianAndPunctuation() {
        for (w in listOf("regular", "bold")) {
            assertEquals("", missing("caveat_$w", latin + cyrillic + punctuation))
        }
    }

    @Test fun interCoversRussianForTheInterface() {
        for (w in listOf("regular", "medium", "semibold", "bold")) assertEquals("", missing("inter_$w", latin + cyrillic))
    }

    @Test fun onlyOneHandwritingFontIsBundled() {
        val fonts = File("src/main/res/font").list()!!.sorted()
        assertEquals(listOf("caveat_bold.ttf", "caveat_regular.ttf"), fonts.filterNot { it.startsWith("inter_") })
    }
}
