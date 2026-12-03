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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.stacknotes.data.FileCheck
import app.stacknotes.data.FileSync
import app.stacknotes.data.MemoryStore
import app.stacknotes.data.SyncStatus
import app.stacknotes.ui.VoiceEngine
import app.stacknotes.ui.VoiceEngines
import app.stacknotes.ui.VoiceInput
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import kotlinx.coroutines.flow.MutableStateFlow
import app.stacknotes.data.SampleData
import app.stacknotes.model.Kind
import app.stacknotes.ui.Overlay
import app.stacknotes.ui.PaperSounds
import app.stacknotes.ui.crumpleFor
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

    /** Dictation without a microphone: the test says the words. */
    private class FakeVoice : VoiceInput {
        override var listening by mutableStateOf(false)
        override var level by mutableFloatStateOf(0f)
        override var message by mutableStateOf<String?>(null)
        var onWords: ((String) -> Unit)? = null
        override fun start(onWords: (String) -> Unit) { this.onWords = onWords; listening = true; level = 0.6f }
        fun say(words: String) = onWords!!(words)
        override fun stop() { listening = false }
        override fun cancel() { listening = false; onWords = null }
        override var engine by mutableStateOf(VoiceEngines.DEFAULT)
        override fun engines() = listOf(
            VoiceEngine(VoiceEngines.DEFAULT, "Phone’s default", VoiceEngine.Kind.DEFAULT, "Now Speech Recognition & Synthesis"),
            VoiceEngine("service:app.marmalade.stt/.Service", "Marmalade STT", VoiceEngine.Kind.IN_APP),
            VoiceEngine("service:com.google.android.tts/.Recognizer", "Speech Recognition & Synthesis", VoiceEngine.Kind.IN_APP),
            VoiceEngine("screen:app.marmalade.stt/.SpeakNow", "Marmalade STT", VoiceEngine.Kind.SCREEN),
        )
        override fun chooseEngine(id: String) { engine = id }
    }

    private class FakeSync(status: SyncStatus) : FileSync {
        override val sync = MutableStateFlow(status)
        var syncs = 0
        var unlinked = false
        override suspend fun check(uri: String): FileCheck = FileCheck.Empty
        override fun link(uri: String, replacePhone: Boolean) = Unit
        override fun unlink() { unlinked = true; sync.value = SyncStatus() }
        override fun syncNow() { syncs++ }
    }

    /** Counts the sounds instead of playing them. */
    private class FakeSounds : PaperSounds {
        override var enabled by mutableStateOf(true)
        val levels = mutableListOf<Float>()
        var tosses = 0
        override fun crumple(level: Float) { levels += level }
        override fun toss() { tosses++ }
    }

    private val voice = FakeVoice()
    private val sounds = FakeSounds()

    private fun launch(start: Start = Start(), sync: FileSync? = null) {
        rule.setContent { StackApp(store = store, start = start, now = { now }, sync = sync, voice = voice, sounds = sounds) }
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
        text("Tap — edit  ·  Fling — done  ·  Hold — move").assertIsDisplayed()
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

    private fun noteCenter(): Offset =
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").fetchSemanticsNode().boundsInRoot.center

    @Test fun draggingTheTopNoteCrumplesItMoreTheFurtherItGoes() {
        launch()
        // Touches go to the screen, not the note: the note moves (and turns) under the finger.
        val start = noteCenter()
        val screen = rule.onRoot()
        // xhdpi: 2 px to the dp.
        screen.performTouchInput { down(start); moveBy(Offset(30f, 0f)); moveBy(Offset(60f, 40f)) }
        rule.waitForIdle()
        shot("1e-crumpling")
        screen.performTouchInput { moveBy(Offset(-140f, -160f)); moveBy(Offset(-150f, -180f)) }
        rule.waitForIdle()
        text("Let go to toss it on the done pile").assertIsDisplayed()
        shot("1f-crumpled")
        // Crinkles all the way, louder as it balls up.
        assertEquals(true, sounds.levels.size >= 2 && sounds.levels.zipWithNext().all { (a, b) -> b > a } && sounds.levels.last() > 0.5f)
        assertEquals(0f, crumpleFor(0f, 0f))
        assertEquals(1f, crumpleFor(300f, 0f))
        // Bring it back and let go: it smooths out and stays on top.
        screen.performTouchInput { moveTo(start); up() }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()
        assertEquals("Buy wall anchors", store.state.value.tasks.first().text)
        assertEquals(0, sounds.tosses)
    }

    @Test fun throwingTheTopNoteUpwardsFinishesItToo() {
        launch()
        val start = noteCenter()
        rule.onRoot().performTouchInput {
            down(start)
            moveBy(Offset(-20f, -80f)); moveBy(Offset(-30f, -120f)); moveBy(Offset(-40f, -160f))
            up()
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()
        assertEquals("Buy wall anchors", store.state.value.doneTasks.first().text)
        assertEquals(1, sounds.tosses)
    }

    @Test fun paperSoundsCanBeTurnedOff() {
        launch()
        rule.onNodeWithContentDescription("More options").performClick()
        text("Paper sounds").performClick()
        rule.waitForIdle()
        assertEquals(false, sounds.enabled)
        text("Paper sounds").performClick()
        rule.waitForIdle()
        assertEquals(true, sounds.enabled)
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
        text("Tap — edit  ·  Fling — done  ·  Hold — move").assertIsDisplayed()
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
        text("Tap — edit  ·  Fling — done  ·  Hold — move").assertIsDisplayed()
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

    // Russian notes, in the same handwriting as English ones.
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

    // ---- Tap to edit ----

    @Test fun tapTheTopNoteToEditIt() {
        launch()
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").performTouchInput { click(center) }
        rule.waitForIdle()
        text("Editing the top note. It stays where it is.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Edit note").performTextInput(" (8 mm)")
        shot("2b-edit-top-note")
        text("Save").performClick()
        rule.waitForIdle()
        assertEquals("Buy wall anchors (8 mm)", store.state.value.tasks.first().text)
        assertEquals(10, store.state.value.tasks.size)
        text("Tap — edit  ·  Fling — done  ·  Hold — move").assertIsDisplayed()
    }

    @Test fun tapANoteInTheSpreadOutStackToEditIt() {
        launch(Start(Tab.DESK, Overlay.FAN))
        rule.onNodeWithContentDescription("Number 3: Reply to the landlord about Friday").performTouchInput { click(center) }
        rule.waitForIdle()
        text("Editing note 3 of 10. It stays where it is.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Edit note").performTextClearance()
        rule.onNodeWithContentDescription("Edit note").performTextInput("Call the landlord")
        text("Save").performClick()
        rule.waitForIdle()
        assertEquals("Call the landlord", store.state.value.tasks[2].text)
        text("The whole stack").assertIsDisplayed() // back where the edit started
    }

    @Test fun cancelLeavesTheNoteAsItWas() {
        launch()
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").performTouchInput { click(center) }
        rule.onNodeWithContentDescription("Edit note").performTextInput(" and screws")
        text("Cancel").performClick()
        rule.waitForIdle()
        assertEquals("Buy wall anchors", store.state.value.tasks.first().text)
    }

    @Test fun savingAnEmptyNoteAsksFirst() {
        launch()
        rule.onNodeWithContentDescription("Top task: Buy wall anchors. 9 underneath").performTouchInput { click(center) }
        rule.onNodeWithContentDescription("Edit note").performTextClearance()
        text("Save").performClick()
        text("Throw this note away?").assertIsDisplayed()
        shot("2c-confirm-throw-away")
        text("Keep editing").performClick()
        rule.waitForIdle()
        text("Editing the top note. It stays where it is.").assertIsDisplayed()
        assertEquals("Buy wall anchors", store.state.value.tasks.first().text)
        text("Save").performClick()
        text("Throw away").performClick()
        rule.waitForIdle()
        assertEquals("Hang the shelf", store.state.value.tasks.first().text)
        assertEquals(3, store.state.value.doneTasks.size) // thrown away, not done
        text("Thrown away: Buy wall anchors").assertIsDisplayed()
        text("Undo").performClick()
        rule.waitForIdle()
        assertEquals("Buy wall anchors", store.state.value.tasks.first().text)
    }

    @Test fun tapTheProjectToEditIt() {
        launch(Start(Tab.PROJECTS))
        rule.onNodeWithContentDescription("Edit project “Write a tiny Forth”").performClick()
        rule.waitForIdle()
        text("Editing the top note. It stays where it is.").assertIsDisplayed()
        rule.onNodeWithContentDescription("Edit project").performTextInput(" in Rust")
        text("Save").performClick()
        rule.waitForIdle()
        assertEquals("Write a tiny Forth in Rust", store.state.value.projects.first().text)
        text("Hold to open the box").assertIsDisplayed()
    }

    // ---- Deleting from the done pile ----

    @Test fun deleteFromTheDonePile() {
        launch(Start(Tab.DESK, Overlay.DONE))
        rule.onNodeWithContentDescription("Delete “Charge the drill”").performClick()
        text("Delete this note?").assertIsDisplayed()
        text("“Charge the drill” will be removed from the done pile for good.").assertIsDisplayed()
        shot("5c-confirm-delete")
        text("Cancel").performClick()
        rule.waitForIdle()
        assertEquals(3, store.state.value.doneTasks.size)
        rule.onNodeWithContentDescription("Delete “Charge the drill”").performClick()
        text("Delete").performClick()
        rule.waitForIdle()
        assertEquals(listOf("Find the 3 mm hex key", "Take out the recycling"), store.state.value.doneTasks.map { it.text })
        rule.onNodeWithText("Charge the drill").assertDoesNotExist()
    }

    @Test fun eraseAsksFirst() {
        launch()
        rule.onNodeWithContentDescription("More options").performClick()
        text("Erase all notes…").performClick()
        text("Erase all notes?").assertIsDisplayed()
        shot("7b-confirm-erase")
        text("Erase").performClick()
        rule.waitForIdle()
        assertEquals(0, store.state.value.tasks.size)
        text("All clear").assertIsDisplayed()
    }

    @Test fun cancellingEraseKeepsEveryNote() {
        launch()
        val before = store.state.value
        rule.onNodeWithContentDescription("More options").performClick()
        text("Erase all notes…").performClick()
        text("Cancel").performClick()
        rule.waitForIdle()
        text("Erase all notes?").assertDoesNotExist()
        assertEquals(before, store.state.value)
    }

    @Test fun theMenuHasNoSampleNotesOption() {
        launch()
        rule.onNodeWithContentDescription("More options").performClick()
        text("Erase all notes…").assertIsDisplayed()
        rule.onNodeWithText("sample notes", substring = true).assertDoesNotExist()
    }

    // ---- Dictating ----

    @Test fun theMicWidgetOpensANoteAndListens() {
        launch(Start(Tab.DESK, Overlay.WRITE, dictate = true))
        assertEquals(true, voice.listening)
        text("Listening… say the note").assertIsDisplayed()
        voice.say("return the ladder")
        voice.say("return the ladder to Marko")
        rule.waitForIdle()
        text("Return the ladder to Marko").assertIsDisplayed()
        shot("2d-dictating")
        rule.onNodeWithContentDescription("Stop dictating").performClick()
        rule.waitForIdle()
        text("Stick on top").performClick()
        rule.waitForIdle()
        assertEquals("Return the ladder to Marko", store.state.value.tasks.first().text)
    }

    @Test fun theVoiceButtonOnTheDeskOpensANoteAndListens() {
        launch()
        shot("1c-desk-voice-button")
        rule.onNodeWithContentDescription("Dictate a new note").performClick()
        rule.waitForIdle()
        assertEquals(true, voice.listening)
        text("Listening… say the note").assertIsDisplayed()
        // Notes have no length limit: a long dictation is kept whole.
        val long = "call the plumber about the dripping tap in the upstairs bathroom and ask whether he can also look at the boiler pressure"
        voice.say(long)
        rule.waitForIdle()
        shot("2e-long-dictated-note")
        rule.onNodeWithContentDescription("Stop dictating").performClick()
        text("Stick on top").performClick()
        rule.waitForIdle()
        assertEquals(long.replaceFirstChar { it.uppercaseChar() }, store.state.value.tasks.first().text)
        shot("1d-desk-long-note")
    }

    @Test fun theMicOnTheNoteAddsToWhatsWritten() {
        launch(Start(Tab.DESK, Overlay.WRITE, draft = "Oil the hinges"))
        rule.onNodeWithContentDescription("Dictate the note").performClick()
        voice.say("on the shed door")
        rule.waitForIdle()
        text("Oil the hinges on the shed door").assertIsDisplayed()
    }

    @Test fun dictationProblemsAreShownUnderTheNote() {
        voice.message = "Voice typing isn’t set up on this phone. Type the note instead."
        launch(Start(Tab.DESK, Overlay.WRITE))
        text("Voice typing isn’t set up on this phone. Type the note instead.").assertIsDisplayed()
    }

    @Test fun chooseTheVoiceInputApp() {
        launch()
        rule.onNodeWithContentDescription("More options").performClick()
        text("Voice input…").performClick()
        text("Voice input").assertIsDisplayed()
        text("Now Speech Recognition & Synthesis").assertIsDisplayed()
        rule.onAllNodesWithText("Marmalade STT")[0].performClick()
        rule.waitForIdle()
        assertEquals("service:app.marmalade.stt/.Service", voice.engine)
        shot("11-voice-input")
        text("Done").performClick()
        text("Tuck under").assertIsDisplayed()
    }

    // ---- The sync file ----

    @Test fun syncFileSetUp() {
        launch(sync = FakeSync(SyncStatus()))
        rule.onNodeWithContentDescription("More options").performClick()
        text("Sync file…").performClick()
        text("Sync file").assertIsDisplayed()
        text("Create a new file").assertIsDisplayed()
        text("Use an existing file").assertIsDisplayed()
        shot("10-sync-file")
    }

    @Test fun syncFileLinked() {
        val sync = FakeSync(SyncStatus(linked = true, name = "stack.json", where = "On this phone · Documents/Stack", lastSync = now - 5 * 60_000))
        launch(Start(Tab.DESK, Overlay.SYNC), sync)
        text("Synced 5 min ago").assertIsDisplayed()
        shot("10b-sync-file-linked")
        text("Sync now").performClick()
        assertEquals(1, sync.syncs)
        text("Stop syncing").performClick()
        text("Stop syncing?").assertIsDisplayed()
        rule.onAllNodesWithText("Stop syncing")[1].performClick()
        rule.waitForIdle()
        assertEquals(true, sync.unlinked)
        text("Create a new file").assertIsDisplayed()
    }

    @Test fun syncProblemsAreShown() {
        val sync = FakeSync(SyncStatus(linked = true, name = "stack.json", where = "In Dropbox", error = "Stack can no longer open “stack.json”. Choose the file again."))
        launch(Start(Tab.DESK, Overlay.SYNC), sync)
        text("Stack can no longer open “stack.json”. Choose the file again.").assertIsDisplayed()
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
