package app.stacknotes.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.stacknotes.R

/** Colour tokens taken from the design. */
object C {
    val Desk = Color(0xFF1E2320)
    val Tray = Color(0xFF262C28)
    val Raised = Color(0xFF2A302C)
    val Line = Color(0xFF333A35)
    val Outline = Color(0xFF4A524C)
    val ZoneIdle = Color(0xFF5E665F)
    val Text = Color(0xFFEDEAE0)
    val Muted = Color(0xFFA9AFA6)

    val Note = Color(0xFFF7E27A)
    val Ink = Color(0xFF2B2618)
    val InkSoft = Color(0xFF5C5230)
    val NoteBand = Color(0x0F3C2D00)
    val Under = listOf(Color(0xFFECD873), Color(0xFFE0CC6A), Color(0xFFD4C061), Color(0xFFC8B458))
    val Pad1 = Color(0xFFE8D570)
    val Pad2 = Color(0xFFD9C766)
    val Pad3 = Color(0xFFCBB95E)
    val Done1 = Color(0xFFB8AC62)
    val Done2 = Color(0xFFA39858)
    val Done3 = Color(0xFF8F8550)

    val Box = Color(0xFFB48A5E)
    val BoxRim = Color(0xFFA57C51)
    val BoxWell = Color(0xFF3A2A1A)
    val BoxInk = Color(0xFF2E2010)
    val BoxEmpty = Color(0xFFCDBFA8)
    val BoxHold = Color(0xFF5A4430)
    val BoxDesk = Color(0xFF2A241D)

    val Trash = Color(0xFFE7B4A6)
    val Snack = Color(0xFFEDEAE0)
    val SnackAction = Color(0xFF6B4E00)
}

object Fonts {
    val Kalam = FontFamily(
        Font(R.font.kalam_regular, FontWeight.Normal),
        Font(R.font.kalam_bold, FontWeight.Bold),
    )
    /** Kalam has no Cyrillic. Caveat is the closest handwriting face that does, so it stands in for it. */
    val Caveat = FontFamily(
        Font(R.font.caveat_regular, FontWeight.Normal),
        Font(R.font.caveat_bold, FontWeight.Bold),
    )
    val Inter = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
    )
}

fun hand(size: Int, color: Color = Color.Unspecified, weight: FontWeight = FontWeight.Normal, lineHeight: Float = 1.12f) =
    TextStyle(fontFamily = Fonts.Kalam, fontSize = size.sp, fontWeight = weight, color = color, lineHeight = lineHeight.em)

private val NeedsCaveat = Regex("[\u0400-\u052F\u1C80-\u1C8F\u2DE0-\u2DFF\uA640-\uA69F]")

/** Caveat is drawn smaller than Kalam; this brings its x-height close to Kalam's. */
const val CAVEAT_SCALE = 1.25f

/** True when [text] has letters Kalam can't draw (Cyrillic), so the note is written in Caveat. */
fun needsCaveat(text: String) = NeedsCaveat.containsMatchIn(text)

/**
 * Handwriting for what people write on notes. Latin text keeps the design's Kalam; text with
 * Cyrillic is written wholly in Caveat, so one note never mixes two hands. Line height is fixed in sp
 * so a note keeps its layout whichever face it uses.
 */
fun noteHand(text: String, size: Float, color: Color = Color.Unspecified, lineHeight: Float = 1.12f): TextStyle {
    val caveat = needsCaveat(text)
    return TextStyle(
        fontFamily = if (caveat) Fonts.Caveat else Fonts.Kalam,
        fontSize = (if (caveat) size * CAVEAT_SCALE else size).sp,
        lineHeight = (size * lineHeight).sp,
        color = color,
    )
}

fun ui(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, tracking: TextUnit = TextUnit.Unspecified, lineHeight: Float = 1.35f) =
    TextStyle(fontFamily = Fonts.Inter, fontSize = size.sp, fontWeight = weight, color = color, letterSpacing = tracking, lineHeight = lineHeight.em)
