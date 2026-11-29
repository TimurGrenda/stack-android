package app.stacknotes

import android.graphics.Bitmap
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import app.stacknotes.data.MemoryStore
import app.stacknotes.data.SampleData
import app.stacknotes.ui.StackApp
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Stick on top" must be drawn, dimmed while the note is empty and in full yellow once there is text.
 * The screen is 470dp tall: a phone with the keyboard up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h470dp-xhdpi", application = android.app.Application::class)
class WriteButtonTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun pixelAtStickOnTop(): Int {
        rule.waitForIdle()
        val b = rule.onNode(hasText("Stick on top") or (hasClickAction() and hasText("Stick on top", substring = true)), useUnmergedTree = false)
            .fetchSemanticsNode().boundsInRoot
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        return bmp.getPixel((b.left + 14).toInt(), b.center.y.toInt()) // inside the pill, left of the label
    }

    private fun near(c: Int, r: Int, g: Int, b: Int) =
        abs(Color.red(c) - r) < 12 && abs(Color.green(c) - g) < 12 && abs(Color.blue(c) - b) < 12

    @Test fun stickOnTopIsDrawnBeforeAndAfterTyping() {
        rule.setContent { StackApp(store = MemoryStore(SampleData.state(0))) }
        rule.onNodeWithContentDescription("Write a new note").performClick()

        val stick = rule.onNode(hasText("Stick on top") and hasClickAction())
        stick.assertIsNotEnabled()
        val dim = pixelAtStickOnTop()
        // 40% of #F7E27A over the #1E2320 desk.
        assertTrue("disabled pill should be dim yellow, was #%06x".format(dim and 0xFFFFFF), near(dim, 0x75, 0x6F, 0x44))

        rule.onNodeWithContentDescription("New note").performTextInput("Oil the hinges")
        stick.assertIsEnabled()
        val lit = pixelAtStickOnTop()
        assertTrue("enabled pill should be full yellow, was #%06x".format(lit and 0xFFFFFF), near(lit, 0xF7, 0xE2, 0x7A))
    }
}
