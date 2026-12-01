package app.stacknotes

import android.graphics.Point
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import app.stacknotes.data.StackRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The app as a person uses it: launched normally, driven only by real touches and the real
 * on-screen keyboard, on the real clock. (Under the Compose test rule the app's clock stands still
 * while a gesture is being sent, so holds never last long enough there.)
 */
@RunWith(AndroidJUnit4::class)
class RealInputTest {
    private val h = DeviceHelpers()
    private val device = h.device
    private val repo = StackRepository.get(h.context)
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun launch() {
        h.dismissSystemDialogs()
        repo.restoreSamples()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        find(By.descStartsWith("Top task: Buy wall anchors"))
    }

    @After fun close() { scenario?.close() }

    private fun find(sel: BySelector, timeout: Long = 8000): UiObject2 {
        val found = device.wait(Until.findObject(sel), timeout)
        assertNotNull("not on screen: $sel", found)
        return found!!
    }

    private fun tap(sel: BySelector) { find(sel).click(); Thread.sleep(800) }

    private fun waitFor(what: String, timeoutMs: Long = 5000, check: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) { if (check()) return; Thread.sleep(200) }
        assertTrue("timed out waiting for: $what", check())
    }

    /** Wait until the on-screen keyboard is up and the note has it; a slow emulator can take seconds. */
    private fun waitForKeyboard() {
        waitFor("keyboard shown", timeoutMs = 20_000) {
            device.executeShellCommand("dumpsys input_method").contains("mInputShown=true")
        }
        Thread.sleep(2000) // let it finish sliding in
    }

    /**
     * Type into the note with the keyboard. A slow emulator reports the keyboard shown a moment
     * before it takes key presses, and drops what comes earlier; so while the note is still empty
     * (its "One small thing…" hint still showing), type again. Once anything lands it never retypes, so text can't double.
     */
    private fun typeIntoEmptyNote(shellText: String, expected: String) {
        for (attempt in 1..4) {
            h.shell("input text $shellText")
            val end = System.currentTimeMillis() + 6000
            while (System.currentTimeMillis() < end) {
                if (device.hasObject(By.text(expected))) return
                Thread.sleep(250)
            }
            if (!device.hasObject(By.text("One small thing…"))) break // something landed: don't retype
        }
        assertTrue("typed text never appeared: $expected", device.hasObject(By.text(expected)))
    }

    /** Press, hold still, then move to [to] and let go: one continuous touch. Steps are at least 5ms. */
    private fun holdAndDrag(from: Point, to: Point, steps: Int = 120) {
        device.swipe(arrayOf(from, from, to), steps)
        Thread.sleep(1000)
    }

    @Test fun writeANewNoteWithTheKeyboard() {
        tap(By.descStartsWith("Write a new note"))
        waitForKeyboard() // it comes up by itself, without tapping the note
        h.shot("01-write-keyboard-open")
        typeIntoEmptyNote("Oil%sthe%shinges", "Oil the hinges")
        val stick = find(By.text("Stick on top"))
        val screen = h.shot("02-write-keyboard-typed")
        // The button must really be on screen in full yellow. These bounds are the label's, and the
        // label is drawn in the desk colour, so sample the pill just above and below the text.
        val b = stick.visibleBounds
        for (y in listOf(b.top - 12, b.bottom + 12)) {
            val px = screen.getPixel(b.centerX(), y)
            assertTrue("Stick on top is not drawn in full yellow at y=$y: #%06x".format(px and 0xFFFFFF), h.near(px, 0xF7E27A))
        }
        stick.click()
        waitFor("note stuck on top") { repo.state.value.tasks.first().text == "Oil the hinges" }
        h.shot("03-after-stick-on-top")
    }

    @Test fun tapANoteToEditItWithTheKeyboard() {
        tap(By.descStartsWith("Top task: Buy wall anchors"))
        find(By.text("Editing the top note. It stays where it is."))
        waitForKeyboard()
        // The cursor starts at the end, so typing adds to the note.
        h.shell("input text %s(8%smm)")
        waitFor("typed text") { device.hasObject(By.text("Buy wall anchors (8 mm)")) }
        h.shot("04-edit-keyboard")
        tap(By.text("Save"))
        waitFor("note saved") { repo.state.value.tasks.first().text == "Buy wall anchors (8 mm)" }
        assertEquals(10, repo.state.value.tasks.size)
    }

    @Test fun flingTheTopNoteToFinishIt() {
        val note = find(By.descStartsWith("Top task: Buy wall anchors")).visibleBounds
        device.swipe(note.centerX(), note.centerY(), note.centerX() + (note.width() * 1.2f).toInt(), note.centerY() + 20, 12)
        waitFor("top note done") { repo.state.value.doneTasks.first().text == "Buy wall anchors" }
        assertEquals("Hang the shelf", repo.state.value.tasks.first().text)
        find(By.text("Done: Buy wall anchors"))
        h.shot("20-after-fling")
    }

    @Test fun holdTheTopNoteAndDropItOnDone() {
        // Where the drop zones will be: the same slot as the Gather up button.
        tap(By.descStartsWith("Spread out the whole stack"))
        val zones = find(By.text("Gather up")).visibleBounds
        tap(By.text("Gather up"))
        val note = find(By.descStartsWith("Top task: Buy wall anchors")).visibleBounds.center()
        holdAndDrag(note, Point(zones.left + zones.width() / 4, zones.centerY()))
        waitFor("dropped on Done") { repo.state.value.doneTasks.first().text == "Buy wall anchors" }
        assertEquals("Hang the shelf", repo.state.value.tasks.first().text)
        h.shot("21-lifted-and-dropped-on-done")
    }

    @Test fun reorderInTheSpreadOutStack() {
        tap(By.descStartsWith("Spread out the whole stack"))
        val top = find(By.descStartsWith("Top: Buy wall anchors")).visibleBounds
        val row4 = find(By.descStartsWith("Number 4: Clear off the bench")).visibleBounds
        holdAndDrag(top.center(), Point(top.centerX(), row4.centerY() + 12))
        waitFor("reordered") { repo.state.value.tasks[3].text == "Buy wall anchors" }
        assertEquals(
            listOf("Hang the shelf", "Reply to the landlord about Friday", "Clear off the bench", "Buy wall anchors"),
            repo.state.value.tasks.take(4).map { it.text },
        )
        h.shot("22-reordered")
    }

    @Test fun holdToOpenTheProjectBox() {
        tap(By.text("Projects"))
        val p = find(By.text("Hold to open the box")).visibleBounds.center()
        device.swipe(p.x, p.y, p.x, p.y, 250) // well over 0.7 s
        find(By.text("Box open"))
        h.shot("23-box-open")
    }
}
