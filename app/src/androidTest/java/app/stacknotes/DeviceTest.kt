package app.stacknotes

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Point
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import app.stacknotes.data.StackRepository
import app.stacknotes.model.Kind
import app.stacknotes.widget.ProjectWidgetReceiver
import app.stacknotes.widget.TaskWidgetReceiver
import app.stacknotes.widget.Widgets
import java.util.regex.Pattern
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs on an emulator (see .github/workflows/emulator.yml) with the real keyboard, real touch
 * gestures and the real home screen. Every step saves a full-screen screenshot.
 */
@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val context = instrumentation.targetContext
    private val repo = StackRepository.get(context)

    @Before fun freshStack() {
        dismissSystemDialogs()
        repo.restoreSamples()
        rule.waitForIdle()
    }

    /** A slow emulator can show "… isn't responding"; it covers the app and eats real touches. */
    private fun dismissSystemDialogs() {
        repeat(5) {
            val wait = device.findObject(By.text(Pattern.compile("(?i)wait"))) ?: return
            if (device.findObject(By.textContains("isn't responding")) == null) return
            wait.click()
            Thread.sleep(1000)
        }
    }

    // ---- helpers ----

    private fun shot(name: String): Bitmap {
        rule.waitForIdle()
        device.waitForIdle()
        Thread.sleep(400)
        // takeScreenshot can come back empty while the system is busy; try again.
        var bmp: Bitmap? = null
        for (attempt in 1..4) {
            bmp = instrumentation.uiAutomation.takeScreenshot()
            if (bmp != null) break
            Thread.sleep(700)
        }
        checkNotNull(bmp) { "no screenshot for $name" }
        TestStorage().openOutputFile("$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bmp
    }

    private fun shell(cmd: String) {
        instrumentation.uiAutomation.executeShellCommand(cmd).close()
        Thread.sleep(600)
    }

    private fun bounds(node: SemanticsNodeInteraction): Rect = node.fetchSemanticsNode().boundsInRoot
    private fun Rect.point() = Point(center.x.toInt(), center.y.toInt())

    /** Press, hold still for [holdMs], then move to [to] and let go: one continuous touch. */
    private fun holdAndDrag(from: Point, to: Point, holdMs: Int) {
        // UiDevice.swipe moves through the points with 5ms per step.
        device.swipe(arrayOf(from, from, to), holdMs / 5)
        Thread.sleep(800)
        rule.waitForIdle()
    }

    private fun near(c: Int, rgb: Int) =
        abs(Color.red(c) - Color.red(rgb)) < 16 && abs(Color.green(c) - Color.green(rgb)) < 16 && abs(Color.blue(c) - Color.blue(rgb)) < 16

    // ---- tests ----

    @Test fun a_writeWithTheRealKeyboard() {
        rule.onNodeWithContentDescription("Write a new note").performClick()
        Thread.sleep(1500) // keyboard slides up
        shot("01-write-keyboard-empty")
        shell("input text Oil%sthe%shinges")
        Thread.sleep(800)
        val stick = rule.onNode(hasText("Stick on top") and hasClickAction())
        stick.assertIsEnabled()
        val screen = shot("02-write-keyboard-typed")
        // The button must really be on screen in full yellow: sample its pixels, left of the label.
        val b = bounds(stick)
        val px = screen.getPixel((b.left + 16).toInt(), b.center.y.toInt())
        assertTrue("Stick on top is not drawn: pixel #%06x".format(px and 0xFFFFFF), near(px, 0xF7E27A))
        stick.performClick()
        rule.waitForIdle()
        assertEquals("Oil the hinges", repo.state.value.tasks.first().text)
        shot("03-after-stick-on-top")
    }

    @Test fun a2_tapToEditWithTheRealKeyboard() {
        val note = bounds(rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath")).point()
        device.click(note.x, note.y)
        Thread.sleep(1500) // keyboard slides up
        rule.onNodeWithText("Editing the top note. It stays where it is.").assertIsDisplayed()
        // The cursor starts at the end, so typing adds to the note.
        shell("input text %s(8%smm)")
        Thread.sleep(800)
        shot("04-edit-keyboard")
        rule.onNode(hasText("Save") and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals("Buy wall anchors (8 mm)", repo.state.value.tasks.first().text)
    }

    @Test fun b_tourOfEveryView() {
        shot("10-desk")
        rule.onNodeWithContentDescription("Spread out the whole stack").performClick()
        shot("11-spread-out")
        rule.onNodeWithText("Gather up").performClick()
        rule.onNodeWithContentDescription("Open the done pile, 3 tasks").performClick()
        shot("12-done-pile")
        rule.onNodeWithText("Back to tasks").performClick()
        rule.onNodeWithText("Projects").performClick()
        shot("13-project-box")
        rule.onNodeWithContentDescription("More options").performClick()
        rule.onNodeWithText("How it works").performClick()
        shot("14-gesture-map")
    }

    @Test fun c_flingTheTopNoteToFinishIt() {
        val note = bounds(rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath"))
        val p = note.point()
        device.swipe(p.x, p.y, p.x + (note.width * 1.2f).toInt(), p.y + 20, 12)
        Thread.sleep(900)
        rule.waitForIdle()
        assertEquals("Hang the shelf", repo.state.value.tasks.first().text)
        assertEquals("Buy wall anchors", repo.state.value.doneTasks.first().text)
        rule.onNodeWithText("Done: Buy wall anchors").assertIsDisplayed()
        shot("20-after-fling")
    }

    @Test fun d_holdTheTopNoteAndDropItOnDone() {
        // Where the drop zones will be: the same slot as the Gather up button.
        rule.onNodeWithContentDescription("Spread out the whole stack").performClick()
        val zones = bounds(rule.onNodeWithText("Gather up"))
        rule.onNodeWithText("Gather up").performClick()
        rule.waitForIdle()
        val note = bounds(rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath")).point()
        holdAndDrag(note, Point((zones.left + zones.width / 4).toInt(), zones.center.y.toInt()), holdMs = 700)
        assertEquals("Hang the shelf", repo.state.value.tasks.first().text)
        assertEquals("Buy wall anchors", repo.state.value.doneTasks.first().text)
        shot("21-lifted-and-dropped-on-done")
    }

    @Test fun e_reorderInTheSpreadOutStack() {
        rule.onNodeWithContentDescription("Spread out the whole stack").performClick()
        rule.waitForIdle()
        val top = bounds(rule.onNodeWithContentDescription("Top: Buy wall anchors"))
        val row4 = bounds(rule.onNodeWithContentDescription("Number 4: Clear off the bench"))
        holdAndDrag(top.point(), Point(top.center.x.toInt(), (row4.center.y + 6).toInt()), holdMs = 600)
        assertEquals(
            listOf("Hang the shelf", "Reply to the landlord about Friday", "Clear off the bench", "Buy wall anchors"),
            repo.state.value.tasks.take(4).map { it.text },
        )
        shot("22-reordered")
    }

    @Test fun f_holdToOpenTheProjectBox() {
        rule.onNodeWithText("Projects").performClick()
        val p = bounds(rule.onNodeWithText("Hold to open the box")).point()
        device.swipe(p.x, p.y, p.x, p.y, 220) // about a second
        Thread.sleep(600)
        rule.onNodeWithText("Box open").assertIsDisplayed()
        shot("23-box-open")
    }

    @Test fun g_russianNotes() {
        repo.clearAll()
        listOf("Распечатать этикетку", "Ответить хозяйке про пятницу", "Повесить полку", "Купить дюбели для полки")
            .forEach { repo.add(Kind.TASKS, it, onTop = true) }
        repo.add(Kind.PROJECTS, "Написать маленький Форт", onTop = true)
        rule.waitForIdle()
        shot("30-russian-desk")
        rule.onNodeWithContentDescription("Spread out the whole stack").performClick()
        shot("31-russian-spread-out")
    }

    @Test fun h_widgetsOnTheHomeScreen() {
        val awm = AppWidgetManager.getInstance(context)
        assumeTrue("launcher can't pin widgets", awm.isRequestPinAppWidgetSupported)
        val add = By.text(Pattern.compile("(?i)(add automatically|add to home screen|add)"))
        for (receiver in listOf(TaskWidgetReceiver::class.java, ProjectWidgetReceiver::class.java)) {
            awm.requestPinAppWidget(ComponentName(context, receiver), null, null)
            val button = device.wait(Until.findObject(add), 8000)
            if (button == null) {
                shot("40-pin-dialog-not-found")
                assumeTrue("no Add button in the pin dialog", false)
            }
            button.click()
            Thread.sleep(1500)
        }
        device.pressHome()
        Thread.sleep(2500)
        shot("41-home-widgets")

        repo.clearAll()
        repo.add(Kind.TASKS, "Купить дюбели для полки", onTop = true)
        repo.add(Kind.PROJECTS, "Написать маленький Форт", onTop = true)
        Widgets.refresh(context)
        Thread.sleep(3000)
        shot("42-home-widgets-russian")
    }
}
