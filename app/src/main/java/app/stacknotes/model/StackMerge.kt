package app.stacknotes.model

/**
 * Combines this phone's notes with the synced file's when both changed since they last matched.
 * [base] is what they last agreed on (null: never synced, so everything counts as new).
 *
 * Notes are matched by id. A note keeps the change made on either side; when both sides moved
 * the same note (say one finished it and the other threw it away), the file's change wins, except
 * that a note is never lost to a throw-away when the other side kept it. Text edits work the same
 * way, with this phone's edit winning a tie. Order follows the side that reordered, and notes only
 * one side has are slotted in after the note they followed there.
 *
 * Ids are handed out one up from the largest, so two phones can each write a different note with the
 * same new id. Those are kept as two notes: this phone's gets a fresh id.
 */
object StackMerge {
    private enum class Pile { ACTIVE, DONE }
    private data class Place(val kind: Kind, val pile: Pile, val note: Note)

    fun merge(base: StackState?, ours: StackState, theirs: StackState?): StackState {
        if (theirs == null || theirs == ours) return ours
        val b = base ?: StackState()
        if (ours == b) return theirs
        if (theirs == b) return ours
        val o = separateNewIds(b, ours, theirs)
        val bp = places(b)
        val op = places(o)
        val tp = places(theirs)

        val result = HashMap<Long, Place>()
        for (id in bp.keys + op.keys + tp.keys) {
            val was = bp[id]
            val mine = op[id]
            val file = tp[id]
            val where = when {
                where(mine) == where(was) -> file
                where(file) == where(was) -> mine
                else -> file ?: mine // both moved it: the file's move, unless the file threw it away
            } ?: continue
            val text = when {
                mine == null -> file?.note?.text
                file == null -> mine.note.text
                mine.note.text != was?.note?.text -> mine.note.text
                else -> file.note.text
            } ?: where.note.text
            result[id] = where.copy(note = where.note.copy(text = text))
        }

        var out = StackState()
        for (kind in Kind.entries) {
            for (pile in Pile.entries) {
                val keep = result.values.filter { it.kind == kind && it.pile == pile }.associateBy { it.note.id }
                val order = order(ids(b, kind, pile), ids(o, kind, pile), ids(theirs, kind, pile), keep.keys)
                val notes = order.map { keep.getValue(it).note }
                out = if (pile == Pile.ACTIVE) out.withList(kind, notes) else out.withDone(kind, notes)
            }
        }
        return out
    }

    private fun where(p: Place?) = p?.let { it.kind to it.pile }

    private fun places(s: StackState): Map<Long, Place> {
        val m = LinkedHashMap<Long, Place>()
        for (kind in Kind.entries) {
            s.list(kind).forEach { m[it.id] = Place(kind, Pile.ACTIVE, it) }
            s.done(kind).forEach { m[it.id] = Place(kind, Pile.DONE, it) }
        }
        return m
    }

    private fun ids(s: StackState, kind: Kind, pile: Pile) =
        (if (pile == Pile.ACTIVE) s.list(kind) else s.done(kind)).map { it.id }

    /** Gives this phone's new notes fresh ids where the file has a different new note under the same id. */
    private fun separateNewIds(base: StackState, ours: StackState, theirs: StackState): StackState {
        val known = places(base).keys
        val file = places(theirs)
        val clash = places(ours).filter { (id, p) ->
            id !in known && file[id]?.let { it.note.text != p.note.text || it.kind != p.kind } == true
        }.keys
        if (clash.isEmpty()) return ours
        var next = maxOf(base.nextId(), ours.nextId(), theirs.nextId())
        val fresh = clash.associateWith { next++ }
        fun renumber(l: List<Note>) = l.map { n -> fresh[n.id]?.let { n.copy(id = it) } ?: n }
        return StackState(renumber(ours.tasks), renumber(ours.projects), renumber(ours.doneTasks), renumber(ours.doneProjects))
    }

    /**
     * The merged order of one pile. The side that reordered it leads (adding or removing notes isn't
     * reordering); if both or neither did, the file leads. Notes only the other side has go in after
     * the note they followed there.
     */
    private fun order(base: List<Long>, ours: List<Long>, theirs: List<Long>, keep: Set<Long>): List<Long> {
        fun reordered(side: List<Long>) = side.filter { it in base } != base.filter { it in side }
        val (lead, other) = if (reordered(ours) && !reordered(theirs)) ours to theirs else theirs to ours
        val out = lead.filter { it in keep }.toMutableList()
        other.forEachIndexed { i, id ->
            if (id !in keep || id in out) return@forEachIndexed
            val after = other.subList(0, i).lastOrNull { it in out }
            out.add(if (after == null) 0 else out.indexOf(after) + 1, id)
        }
        // Anything not in either list's pile (it can't happen, but never drop a note).
        keep.filter { it !in out }.forEach { out.add(it) }
        return out
    }
}
