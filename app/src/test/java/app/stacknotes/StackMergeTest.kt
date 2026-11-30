package app.stacknotes

import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import app.stacknotes.model.StackMerge
import app.stacknotes.model.StackOps
import app.stacknotes.model.StackState
import org.junit.Assert.assertEquals
import org.junit.Test

class StackMergeTest {
    private val base = StackState(
        tasks = listOf(Note(1, "a"), Note(2, "b"), Note(3, "c")),
        projects = listOf(Note(10, "p")),
        doneTasks = listOf(Note(4, "old", doneAt = 50)),
    )
    private fun StackState.texts() = tasks.map { it.text }
    private fun merge(ours: StackState, theirs: StackState?, b: StackState? = base) = StackMerge.merge(b, ours, theirs)

    @Test fun `when only one side changed, that side is the answer`() {
        val changed = StackOps.add(base, Kind.TASKS, "new", onTop = true)
        assertEquals(changed, merge(ours = base, theirs = changed))
        assertEquals(changed, merge(ours = changed, theirs = base))
        assertEquals(changed, merge(ours = changed, theirs = null))
    }

    @Test fun `notes added on both sides are all kept, even under the same new id`() {
        val ours = StackOps.add(base, Kind.TASKS, "from the phone", onTop = true)
        val theirs = StackOps.add(base, Kind.TASKS, "from the tablet", onTop = false)
        assertEquals(ours.tasks.first().id, theirs.tasks.last().id) // both picked id 11
        val m = merge(ours, theirs)
        assertEquals(listOf("from the phone", "a", "b", "c", "from the tablet"), m.texts())
        assertEquals(m.tasks.size, m.tasks.map { it.id }.toSet().size)
    }

    @Test fun `the same note added on both sides is kept once`() {
        val added = StackOps.add(base, Kind.TASKS, "same", onTop = true)
        assertEquals(listOf("same", "a", "b", "c"), merge(added, added.copy(projects = emptyList())).texts())
    }

    @Test fun `done here and edited there - done, with the new words`() {
        val ours = StackOps.pop(base, Kind.TASKS, now = 99)!!.first
        val theirs = StackOps.edit(base, Kind.TASKS, 1, "a, but better")
        val m = merge(ours, theirs)
        assertEquals(listOf("b", "c"), m.texts())
        assertEquals(Note(1, "a, but better", doneAt = 99), m.doneTasks.first())
    }

    @Test fun `deleted there, reordered here - stays deleted, order kept`() {
        val ours = StackOps.tuck(base, Kind.TASKS) // b c a
        val theirs = StackOps.remove(base, Kind.TASKS, 2, toDone = false, now = 0)!!.first
        assertEquals(listOf("c", "a"), merge(ours, theirs).texts())
    }

    @Test fun `thrown away on one side but finished on the other is kept as done`() {
        val ours = StackOps.remove(base, Kind.TASKS, 3, toDone = false, now = 0)!!.first
        val theirs = StackOps.remove(base, Kind.TASKS, 3, toDone = true, now = 7)!!.first
        val m = merge(ours, theirs)
        assertEquals(listOf("a", "b"), m.texts())
        assertEquals("c", m.doneTasks.first().text)
    }

    @Test fun `both reordered - the file's order, with this phone's new note where it was`() {
        val ours = StackOps.add(StackOps.move(base, Kind.TASKS, 0, 2), Kind.TASKS, "mine", onTop = false) // b c a mine
        val theirs = StackOps.move(base, Kind.TASKS, 2, 0) // c a b
        assertEquals(listOf("c", "a", "mine", "b"), merge(ours, theirs).texts())
    }

    @Test fun `edits to different notes both survive, and the same note keeps this phone's edit`() {
        val ours = StackOps.edit(StackOps.edit(base, Kind.TASKS, 1, "A!"), Kind.TASKS, 3, "C here")
        val theirs = StackOps.edit(StackOps.edit(base, Kind.TASKS, 2, "B!"), Kind.TASKS, 3, "C there")
        assertEquals(listOf("A!", "B!", "C here"), merge(ours, theirs).texts())
    }

    @Test fun `never synced - everything from both sides`() {
        val ours = StackState(tasks = listOf(Note(1, "phone")))
        val theirs = StackState(tasks = listOf(Note(1, "file")), projects = listOf(Note(2, "proj")))
        val m = merge(ours, theirs, b = null)
        assertEquals(setOf("phone", "file"), m.texts().toSet())
        assertEquals(listOf("proj"), m.projects.map { it.text })
    }
}
