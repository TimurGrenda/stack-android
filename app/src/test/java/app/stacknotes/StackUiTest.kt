package app.stacknotes

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Offset
import app.stacknotes.data.MemoryStore
import app.stacknotes.data.SampleData
import app.stacknotes.model.Kind
import app.stacknotes.ui.Overlay
import app.stacknotes.ui.StackApp
import app.stacknotes.ui.Start
import app.stacknotes.ui.Tab
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Drives the real screens on a 390×844dp phone (the design's frame) and saves a screenshot of each
 * to /screenshots, so the build can be compared against the design by eye.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class StackUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val now = 1_795_000_000_000L
    private val store = MemoryStore(SampleData.state(now), clock = { now })

    private fun launch(start: Start = Start()) {
        rule.setContent { StackApp(store = store, start = start, now = { now }) }
        rule.waitForIdle()
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }
        // Draw the window ourselves: captureToImage needs a hardware redraw Robolectric doesn't do.
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun text(t: String): SemanticsNodeInteraction = rule.onNodeWithText(t, substring = false)

    @Test fun desk() {
        launch()
        text("Fling sideways — done  ·  Hold — move it").assertIsDisplayed()
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").assertIsDisplayed()
        shot("1-desk")
    }

    @Test fun doneButtonPopsAndUndoPutsItBack() {
        launch()
        text("Done").performClick()
        rule.waitForIdle()
        assertEquals("Hang the shelf", store.state.value.tasks.first().text)
        assertEquals("Buy wall anchors", store.state.value.doneTasks.first().text)
        text("Done: Buy wall anchors").assertIsDisplayed()
        shot("1b-desk-after-done")
        text("Undo").performClick()
        rule.waitForIdle()
        assertEquals("Buy wall anchors", store.state.value.tasks.first().text)
        assertEquals(3, store.state.value.doneTasks.size)
    }

    @Test fun flingingTheTopNoteMarksItDone() {
        launch()
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").performTouchInput {
            down(center)
            moveBy(Offset(60f, 0f)); moveBy(Offset(120f, 0f)); moveBy(Offset(200f, 10f))
            up()
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()
        assertEquals("Hang the shelf", store.state.value.tasks.first().text)
        assertEquals("Buy wall anchors", store.state.value.doneTasks.first().text)
    }

    @Test fun tuckUnder() {
        launch()
        text("Tuck under").performClick()
        rule.waitForIdle()
        assertEquals("Buy wall anchors", store.state.value.tasks.last().text)
    }

    @Test fun writeAndStickOnTop() {
        launch(Start(Tab.DESK, Overlay.WRITE, draft = "Return the ladder to Marko"))
        text("On top of “Buy wall anchors”, or tucked under all 10").assertIsDisplayed()
        shot("2-write")
        text("Stick on top").performClick()
        rule.waitForIdle()
        assertEquals("Return the ladder to Marko", store.state.value.tasks.first().text)
        text("Fling sideways — done  ·  Hold — move it").assertIsDisplayed()
    }

    @Test fun writeFromThePadAndTuckUnder() {
        launch()
        rule.onNodeWithContentDescription("Write a new note").performClick()
        rule.onNodeWithContentDescription("New note").performTextInput("Oil the hinges")
        rule.onAllNodesWithText("Tuck under")[0].performClick()
        rule.waitForIdle()
        assertEquals("Oil the hinges", store.state.value.tasks.last().text)
    }

    @Test fun spreadOut() {
        launch(Start(Tab.DESK, Overlay.FAN))
        text("The whole stack").assertIsDisplayed()
        shot("3-fan")
    }

    @Test fun dragANoteFromTheMiddleOntoDone() {
        launch(Start(Tab.DESK, Overlay.FAN))
        val row = rule.onNodeWithContentDescription("Number 3: Reply to the landlord about Friday")
        val start = row.fetchSemanticsNode().boundsInRoot.center
        val zoneY = rule.onNodeWithText("Gather up").fetchSemanticsNode().boundsInRoot.center.y
        val root = rule.onRoot()
        row.performTouchInput { down(center); advanceEventTime(400) }
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        // Lifted: the label now says where it would land. Later moves go through the root, in root coordinates.
        root.performTouchInput { moveTo(Offset(start.x, start.y + 160f)) }
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Number 5: Reply to the landlord about Friday").assertExists()
        shot("3b-fan-dragging")
        root.performTouchInput { moveTo(Offset(100f, zoneY)) }
        rule.waitForIdle()
        shot("3c-fan-over-done")
        root.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(9, store.state.value.tasks.size)
        assertEquals("Reply to the landlord about Friday", store.state.value.doneTasks.first().text)
        rule.onNodeWithText("Done: Reply to the landlord about Friday").assertIsDisplayed()
    }

    @Test fun dragANoteToANewPlace() {
        launch(Start(Tab.DESK, Overlay.FAN))
        val row = rule.onNodeWithContentDescription("Top: Buy wall anchors")
        val start = row.fetchSemanticsNode().boundsInRoot.center
        val root = rule.onRoot()
        row.performTouchInput { down(center); advanceEventTime(400) }
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
        root.performTouchInput { moveTo(Offset(start.x, start.y + 3 * 76f)) } // 3 rows down (38dp at 2x)
        rule.waitForIdle()
        root.performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(
            listOf("Hang the shelf", "Reply to the landlord about Friday", "Clear off the bench", "Buy wall anchors"),
            store.state.value.tasks.take(4).map { it.text },
        )
    }

    @Test fun holdingTheTopNoteLiftsItIntoTheStack() {
        launch()
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").performTouchInput { down(center); advanceEventTime(500) }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithText("Throw away").assertIsDisplayed()
        rule.onRoot().performTouchInput { up() }
        rule.waitForIdle()
        text("Fling sideways — done  ·  Hold — move it").assertIsDisplayed()
    }

    @Test fun projectBox() {
        launch(Start(Tab.PROJECTS))
        text("Write a tiny Forth").assertIsDisplayed()
        text("4 more inside").assertIsDisplayed()
        shot("4-projects")
        rule.onNodeWithContentDescription("Open finished projects, 2").assertIsDisplayed()
        text("Project finished").performClick()
        rule.waitForIdle()
        assertEquals("Restore the old bike", store.state.value.projects.first().text)
        assertEquals(3, store.state.value.doneProjects.size)
    }

    @Test fun holdOpensTheBox() {
        launch(Start(Tab.PROJECTS))
        text("Hold to open the box").performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(900)
        rule.waitForIdle()
        text("Box open").assertIsDisplayed()
        text("Close the box").assertIsDisplayed()
        shot("4b-box-open")
    }

    @Test fun donePile() {
        launch(Start(Tab.DESK, Overlay.DONE))
        text("3 finished tasks, face down. Flip back through them any time.").assertIsDisplayed()
        text("10 min ago").assertIsDisplayed()
        shot("5-done")
        rule.onNodeWithContentDescription("Search done tasks").performTextInput("drill")
        rule.waitForIdle()
        text("Charge the drill").assertIsDisplayed()
        rule.onNodeWithContentDescription("Copy to tasks: “Charge the drill”").performClick()
        rule.waitForIdle()
        text("Stick on top").performClick()
        rule.waitForIdle()
        assertEquals("Charge the drill", store.state.value.tasks.first().text)
    }

    @Test fun finishedProjects() {
        launch(Start(Tab.PROJECTS, Overlay.DONE))
        text("Finished projects").assertIsDisplayed()
        shot("5b-done-projects")
    }

    @Test fun gestureMap() {
        launch(Start(Tab.DESK, Overlay.HELP))
        text("Handling the stack").assertIsDisplayed()
        shot("6-gestures")
    }

    @Test fun emptyDesk() {
        store.clearAll()
        launch()
        text("All clear").assertIsDisplayed()
        shot("7-empty")
    }

    // Russian notes: written in Caveat, since Kalam has no Cyrillic.
    private fun russian() {
        store.clearAll()
        listOf("Купить дюбели для полки", "Повесить полку", "Ответить хозяйке про пятницу", "Убрать верстак", "Распечатать этикетку")
            .reversed().forEach { store.add(Kind.TASKS, it, onTop = true) }
        listOf("Ёлочные игрушки — найти коробку", "Зарядить дрель").forEach {
            store.add(Kind.TASKS, it, onTop = true); store.pop(Kind.TASKS)
        }
        store.add(Kind.TASKS, "Mixed: купить HDMI кабель", onTop = false)
        store.add(Kind.PROJECTS, "Написать маленький Форт", onTop = true)
    }

    @Test fun cyrillicDesk() {
        russian()
        launch()
        rule.onNodeWithContentDescription("Top task: Купить дюбели для полки. 5 underneath").assertIsDisplayed()
        shot("8-cyrillic-desk")
    }

    @Test fun cyrillicSpreadOut() {
        russian()
        launch(Start(Tab.DESK, Overlay.FAN))
        text("Ответить хозяйке про пятницу").assertIsDisplayed()
        shot("8b-cyrillic-fan")
    }

    @Test fun cyrillicWriting() {
        russian()
        launch(Start(Tab.DESK, Overlay.WRITE))
        rule.onNodeWithContentDescription("New note").performTextInput("Вернуть Марко стремянку")
        shot("8c-cyrillic-write")
        text("Stick on top").performClick()
        rule.waitForIdle()
        assertEquals("Вернуть Марко стремянку", store.state.value.tasks.first().text)
    }

    @Test fun cyrillicDonePileAndBox() {
        russian()
        launch(Start(Tab.DESK, Overlay.DONE))
        text("Ёлочные игрушки — найти коробку").assertIsDisplayed()
        shot("8d-cyrillic-done")
    }

    @Test fun cyrillicProjectBox() {
        russian()
        launch(Start(Tab.PROJECTS))
        text("Написать маленький Форт").assertIsDisplayed()
        shot("8e-cyrillic-projects")
    }

    @Test fun tabsSwitch() {
        launch()
        text("Projects").performClick()
        text("Hold to open the box").assertIsDisplayed()
        text("Tasks").performClick()
        text("Tuck under").assertIsDisplayed()
        assertEquals(Kind.TASKS, Kind.valueOf("TASKS"))
    }
}
