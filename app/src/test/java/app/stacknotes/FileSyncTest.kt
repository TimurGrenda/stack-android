package app.stacknotes

import app.stacknotes.data.FileCheck
import app.stacknotes.data.StackCodec
import app.stacknotes.data.StackRepository
import app.stacknotes.data.SyncTarget
import app.stacknotes.data.SyncTargets
import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import app.stacknotes.model.StackState
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The repository keeping its notes in step with a sync file, here a plain file standing in for MEGA or Dropbox. */
class FileSyncTest {
    private val dir = Files.createTempDirectory("stack").toFile()
    private val shared = File(dir, "cloud/stack.json").apply { parentFile!!.mkdirs() }

    private class FileTarget(val f: File) : SyncTarget {
        override val uri = f.toURI().toString()
        override val name = f.name
        override val where = "On this phone · cloud"
        override fun read() = if (f.exists()) f.readText() else ""
        override fun write(text: String) = f.writeText(text)
    }

    /** Remembers the link in memory, like the app's preferences, per "phone". */
    private class Targets(var linked: SyncTarget? = null) : SyncTargets {
        override fun open(uri: String) = FileTarget(File(java.net.URI(uri)))
        override fun saved() = linked
        override fun save(target: SyncTarget?) { linked = target }
    }

    private var changes = 0
    private fun phone(name: String, targets: Targets = Targets(), initial: StackState? = null): StackRepository {
        val home = File(dir, name).apply { mkdirs() }
        initial?.let { File(home, "stack.json").writeText(StackCodec.encode(it)) }
        return StackRepository(File(home, "stack.json"), File(home, "sync-base.json"), targets, { changes++ }, { 1_000L })
    }

    private fun fileState() = StackCodec.decode(shared.readText())!!
    private val uri get() = shared.toURI().toString()

    @Test fun `linking a new file writes this phone's notes into it, readably`() {
        val p = phone("a", initial = StackState(tasks = listOf(Note(1, "Buy wall anchors"))))
        p.link(uri, replacePhone = false)
        p.awaitIdle()
        assertEquals(listOf("Buy wall anchors"), fileState().tasks.map { it.text })
        assertTrue("indented for people", shared.readText().contains("\n  \"tasks\""))
        assertEquals(1_000L, p.sync.value.lastSync)
        assertNull(p.sync.value.error)
    }

    @Test fun `every change is saved to the file`() {
        val p = phone("a", initial = StackState())
        p.link(uri, replacePhone = false)
        p.add(Kind.TASKS, "Hang the shelf", onTop = true)
        p.awaitIdle()
        assertEquals(listOf("Hang the shelf"), fileState().tasks.map { it.text })
    }

    @Test fun `a second phone takes the file's notes, and they stay in step both ways`() {
        val a = phone("a", initial = StackState(tasks = listOf(Note(1, "one"))))
        a.link(uri, replacePhone = false)
        a.awaitIdle()

        val b = phone("b") // a fresh install, with the sample notes
        assertTrue(runBlocking { b.check(uri) } is FileCheck.Notes)
        b.link(uri, replacePhone = true)
        b.awaitIdle()
        assertEquals(listOf("one"), b.state.value.tasks.map { it.text })

        b.add(Kind.TASKS, "from b", onTop = true)
        b.awaitIdle()
        a.syncNow() // a comes back to the app
        a.awaitIdle()
        assertEquals(listOf("from b", "one"), a.state.value.tasks.map { it.text })
        assertTrue(changes > 0)
    }

    @Test fun `changes on both phones between syncs are merged, not overwritten`() {
        val a = phone("a", initial = StackState(tasks = listOf(Note(1, "one"), Note(2, "two"))))
        a.link(uri, replacePhone = false)
        a.awaitIdle()
        // The sync app brings in another device's version: "two" finished, a note added.
        val other = StackState(tasks = listOf(Note(1, "one"), Note(3, "three")), doneTasks = listOf(Note(2, "two", doneAt = 5)))
        shared.writeText(StackCodec.encode(other, pretty = true))
        // Meanwhile this phone adds a note before it has seen that.
        a.add(Kind.TASKS, "mine", onTop = true)
        a.awaitIdle()
        val m = a.state.value
        assertEquals(listOf("mine", "one", "three"), m.tasks.map { it.text })
        assertEquals(listOf("two"), m.doneTasks.map { it.text })
        assertEquals(m, fileState())
    }

    @Test fun `combining a phone's notes with an existing file keeps both`() {
        phone("a", initial = StackState(tasks = listOf(Note(1, "file note")))).apply { link(uri, false); awaitIdle() }
        val b = phone("b", initial = StackState(tasks = listOf(Note(1, "phone note"))))
        b.link(uri, replacePhone = false)
        b.awaitIdle()
        assertEquals(setOf("file note", "phone note"), b.state.value.tasks.map { it.text }.toSet())
        assertEquals(b.state.value, fileState())
    }

    @Test fun `a file that isn't Stack's is never linked over or overwritten`() {
        shared.writeText("""{"shopping": ["milk"]}""")
        val p = phone("a")
        assertTrue(runBlocking { p.check(uri) } is FileCheck.NotStack)
        // If it changes into something else after linking, it is left alone and the problem shown.
        p.link(uri, replacePhone = false)
        p.awaitIdle()
        assertEquals("""{"shopping": ["milk"]}""", shared.readText())
        assertNotNull(p.sync.value.error)
    }

    @Test fun `the link survives a restart, and stopping leaves the file alone`() {
        val targets = Targets()
        val a = phone("a", targets, StackState(tasks = listOf(Note(1, "one"))))
        a.link(uri, replacePhone = false)
        a.awaitIdle()
        val again = phone("a", targets)
        again.awaitIdle()
        assertTrue(again.sync.value.linked)
        again.unlink()
        again.add(Kind.TASKS, "not synced", onTop = true)
        again.awaitIdle()
        assertFalse(again.sync.value.linked)
        assertEquals(listOf("one"), fileState().tasks.map { it.text })
    }

    @Test fun `an unreadable file reports the problem and keeps the notes`() {
        val broken = object : SyncTarget {
            override val uri = "content://gone"
            override val name = "stack.json"
            override val where: String? = null
            override fun read(): String = throw java.io.IOException("the cloud app is gone")
            override fun write(text: String) = throw java.io.IOException("nope")
        }
        val p = phone("a", Targets(broken), StackState(tasks = listOf(Note(1, "one"))))
        p.add(Kind.TASKS, "two", onTop = true)
        p.awaitIdle()
        assertEquals(listOf("two", "one"), p.state.value.tasks.map { it.text })
        assertEquals("Couldn’t sync with “stack.json”: the cloud app is gone. Your notes are safe on this phone.", p.sync.value.error)
    }
}
