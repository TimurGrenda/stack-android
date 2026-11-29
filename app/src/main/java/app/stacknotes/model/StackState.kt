package app.stacknotes.model

/** Which pile an operation acts on: everyday tasks, or the project box. */
enum class Kind { TASKS, PROJECTS }

/** One sticky note. [doneAt] is set once it lands on a done pile (epoch millis). */
data class Note(val id: Long, val text: String, val doneAt: Long? = null)

/** What was taken off a stack, so it can be put back exactly where it was. */
data class Removal(val item: Note, val kind: Kind, val index: Int, val toDone: Boolean)

/**
 * The whole app state. Lists are ordered top first: index 0 is the note on top.
 * Done piles are ordered newest first.
 */
data class StackState(
    val tasks: List<Note> = emptyList(),
    val projects: List<Note> = emptyList(),
    val doneTasks: List<Note> = emptyList(),
    val doneProjects: List<Note> = emptyList(),
) {
    fun list(kind: Kind): List<Note> = if (kind == Kind.TASKS) tasks else projects
    fun done(kind: Kind): List<Note> = if (kind == Kind.TASKS) doneTasks else doneProjects

    fun withList(kind: Kind, list: List<Note>): StackState =
        if (kind == Kind.TASKS) copy(tasks = list) else copy(projects = list)

    fun withDone(kind: Kind, list: List<Note>): StackState =
        if (kind == Kind.TASKS) copy(doneTasks = list) else copy(doneProjects = list)

    /** One more than the largest id in use, so new notes never collide. */
    fun nextId(): Long =
        (sequenceOf(tasks, projects, doneTasks, doneProjects).flatten().maxOfOrNull { it.id } ?: 0L) + 1

    companion object {
        const val MAX_TEXT = 60
    }
}

/** Every change to the stack. Each returns a new state and leaves the input untouched. */
object StackOps {

    /** Done: the top note goes onto the done pile. */
    fun pop(state: StackState, kind: Kind, now: Long): Pair<StackState, Removal>? {
        val top = state.list(kind).firstOrNull() ?: return null
        return remove(state, kind, top.id, toDone = true, now = now)
    }

    /** Take any note out of the stack, onto the done pile or into the bin. */
    fun remove(state: StackState, kind: Kind, id: Long, toDone: Boolean, now: Long): Pair<StackState, Removal>? {
        val list = state.list(kind)
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) return null
        val item = list[index]
        var next = state.withList(kind, list.filterIndexed { i, _ -> i != index })
        if (toDone) next = next.withDone(kind, listOf(item.copy(doneAt = now)) + state.done(kind))
        return next to Removal(item, kind, index, toDone)
    }

    /** Put back what [remove] or [pop] took, at the same depth. */
    fun undo(state: StackState, removal: Removal): StackState {
        val list = state.list(removal.kind).filterNot { it.id == removal.item.id }.toMutableList()
        list.add(removal.index.coerceIn(0, list.size), removal.item.copy(doneAt = null))
        var next = state.withList(removal.kind, list)
        if (removal.toDone) next = next.withDone(removal.kind, state.done(removal.kind).filterNot { it.id == removal.item.id })
        return next
    }

    /** Tuck under: the top note goes to the bottom of the stack. */
    fun tuck(state: StackState, kind: Kind): StackState {
        val list = state.list(kind)
        if (list.size < 2) return state
        return state.withList(kind, list.drop(1) + list.first())
    }

    /** Move the note at [from] so it ends up at index [to]. Out-of-range moves are ignored. */
    fun move(state: StackState, kind: Kind, from: Int, to: Int): StackState {
        val list = state.list(kind)
        if (from !in list.indices || to !in list.indices || from == to) return state
        val l = list.toMutableList()
        l.add(to, l.removeAt(from))
        return state.withList(kind, l)
    }

    fun moveById(state: StackState, kind: Kind, id: Long, to: Int): StackState {
        val from = state.list(kind).indexOfFirst { it.id == id }
        return move(state, kind, from, to.coerceIn(0, (state.list(kind).size - 1).coerceAtLeast(0)))
    }

    /** Rewrite a note in place; it keeps its position. Blank text is ignored (the screen asks first). */
    fun edit(state: StackState, kind: Kind, id: Long, text: String): StackState {
        val t = cleanText(text)
        if (t.isEmpty() || state.list(kind).none { it.id == id }) return state
        return state.withList(kind, state.list(kind).map { if (it.id == id) it.copy(text = t) else it })
    }

    /** Delete a note from a done pile for good. */
    fun deleteDone(state: StackState, kind: Kind, id: Long): StackState {
        if (state.done(kind).none { it.id == id }) return state
        return state.withDone(kind, state.done(kind).filterNot { it.id == id })
    }

    /** Stick a new note on top ([onTop]) or tuck it under the whole stack. Blank text is ignored. */
    fun add(state: StackState, kind: Kind, text: String, onTop: Boolean): StackState {
        val t = cleanText(text)
        if (t.isEmpty()) return state
        val note = Note(state.nextId(), t)
        val list = state.list(kind)
        return state.withList(kind, if (onTop) listOf(note) + list else list + note)
    }

    fun cleanText(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().take(StackState.MAX_TEXT)
}
