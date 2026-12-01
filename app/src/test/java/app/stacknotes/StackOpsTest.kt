package app.stacknotes

import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import app.stacknotes.model.StackOps
import app.stacknotes.model.StackState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class StackOpsTest {
    private fun notes(vararg t: String) = t.mapIndexed { i, s -> Note(i + 1L, s) }
    private val base = StackState(tasks = notes("a", "b", "c", "d"), projects = listOf(Note(10, "p1"), Note(11, "p2")))
    private fun StackState.texts(k: Kind = Kind.TASKS) = list(k).map { it.text }

    @Test fun `pop moves the top note onto the done pile, newest first`() {
        val (s1, r1) = StackOps.pop(base, Kind.TASKS, now = 100)!!
        val (s2, _) = StackOps.pop(s1, Kind.TASKS, now = 200)!!
        assertEquals(listOf("c", "d"), s2.texts())
        assertEquals(listOf("b" to 200L, "a" to 100L), s2.doneTasks.map { it.text to it.doneAt })
        assertEquals(0, r1.index)
        assertEquals(true, r1.toDone)
    }

    @Test fun `pop on an empty stack does nothing`() {
        assertNull(StackOps.pop(StackState(), Kind.TASKS, 0))
    }

    @Test fun `undo puts a done note back at its old depth and off the done pile`() {
        val (s1, r) = StackOps.remove(base, Kind.TASKS, id = 3, toDone = true, now = 5)!!
        assertEquals(listOf("a", "b", "d"), s1.texts())
        val back = StackOps.undo(s1, r)
        assertEquals(listOf("a", "b", "c", "d"), back.texts())
        assertEquals(emptyList<Note>(), back.doneTasks)
        assertNull(back.tasks[2].doneAt)
    }

    @Test fun `throwing away skips the done pile and can be undone`() {
        val (s1, r) = StackOps.remove(base, Kind.TASKS, id = 2, toDone = false, now = 5)!!
        assertEquals(listOf("a", "c", "d"), s1.texts())
        assertEquals(emptyList<Note>(), s1.doneTasks)
        assertEquals(base, StackOps.undo(s1, r))
    }

    @Test fun `tuck sends the top note to the bottom`() {
        assertEquals(listOf("b", "c", "d", "a"), StackOps.tuck(base, Kind.TASKS).texts())
        val one = StackState(tasks = notes("solo"))
        assertSame(one, StackOps.tuck(one, Kind.TASKS))
    }

    @Test fun `move reorders and ignores out of range`() {
        assertEquals(listOf("b", "c", "a", "d"), StackOps.move(base, Kind.TASKS, 0, 2).texts())
        assertEquals(listOf("d", "a", "b", "c"), StackOps.move(base, Kind.TASKS, 3, 0).texts())
        assertSame(base, StackOps.move(base, Kind.TASKS, 0, 9))
        assertSame(base, StackOps.move(base, Kind.TASKS, -1, 0))
        assertEquals(listOf("b", "c", "d", "a"), StackOps.moveById(base, Kind.TASKS, 1, 99).texts())
    }

    @Test fun `add sticks on top or tucks under, with a fresh id and clean text`() {
        val top = StackOps.add(base, Kind.TASKS, "  new\n  one ", onTop = true)
        assertEquals("new one", top.tasks.first().text)
        assertEquals(12L, top.tasks.first().id)
        val under = StackOps.add(base, Kind.PROJECTS, "p3", onTop = false)
        assertEquals(listOf("p1", "p2", "p3"), under.texts(Kind.PROJECTS))
        assertSame(base, StackOps.add(base, Kind.TASKS, "   ", onTop = true))
        assertEquals(300, StackOps.add(base, Kind.TASKS, "x".repeat(300), true).tasks.first().text.length)
    }

    @Test fun `edit rewrites a note where it is`() {
        val s = StackOps.edit(base, Kind.TASKS, id = 3, text = "  c, but better ")
        assertEquals(listOf("a", "b", "c, but better", "d"), s.texts())
        assertEquals(3L, s.tasks[2].id)
        assertSame(base, StackOps.edit(base, Kind.TASKS, 3, "   "))
        assertSame(base, StackOps.edit(base, Kind.TASKS, 99, "x"))
        assertEquals(base.projects, s.projects)
    }

    @Test fun `deleteDone removes a done note for good`() {
        val (s1, _) = StackOps.pop(base, Kind.TASKS, 1)!!
        val (s2, _) = StackOps.pop(s1, Kind.TASKS, 2)!!
        val s3 = StackOps.deleteDone(s2, Kind.TASKS, id = 1)
        assertEquals(listOf("b"), s3.doneTasks.map { it.text })
        assertEquals(s2.tasks, s3.tasks)
        assertSame(s3, StackOps.deleteDone(s3, Kind.TASKS, 42))
    }

    @Test fun `tasks and projects never mix`() {
        val (s, _) = StackOps.pop(base, Kind.PROJECTS, 1)!!
        assertEquals(base.tasks, s.tasks)
        assertEquals(listOf("p1"), s.doneProjects.map { it.text })
        assertEquals(emptyList<Note>(), s.doneTasks)
    }
}
