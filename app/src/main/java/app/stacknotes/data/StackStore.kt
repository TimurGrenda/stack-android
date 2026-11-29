package app.stacknotes.data

import app.stacknotes.model.Kind
import app.stacknotes.model.Removal
import app.stacknotes.model.StackOps
import app.stacknotes.model.StackState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/** What the screens can do to the stack. [StackRepository] saves to disk; [MemoryStore] does not. */
interface StackStore {
    val state: StateFlow<StackState>
    fun pop(kind: Kind): Removal?
    fun remove(kind: Kind, id: Long, toDone: Boolean): Removal?
    fun undo(removal: Removal)
    fun tuck(kind: Kind)
    fun move(kind: Kind, from: Int, to: Int)
    fun moveById(kind: Kind, id: Long, to: Int)
    fun add(kind: Kind, text: String, onTop: Boolean)
    fun edit(kind: Kind, id: Long, text: String)
    fun deleteDone(kind: Kind, id: Long)
    fun clearAll()
    fun restoreSamples()
}

/** An in-memory store for previews and tests. */
class MemoryStore(initial: StackState, private val clock: () -> Long = System::currentTimeMillis) : StackStore {
    private val _state = MutableStateFlow(initial)
    override val state: StateFlow<StackState> = _state

    private fun take(f: (StackState) -> Pair<StackState, Removal>?): Removal? {
        val (next, r) = f(_state.value) ?: return null
        _state.value = next
        return r
    }

    override fun pop(kind: Kind) = take { StackOps.pop(it, kind, clock()) }
    override fun remove(kind: Kind, id: Long, toDone: Boolean) = take { StackOps.remove(it, kind, id, toDone, clock()) }
    override fun undo(removal: Removal) = _state.update { StackOps.undo(it, removal) }
    override fun tuck(kind: Kind) = _state.update { StackOps.tuck(it, kind) }
    override fun move(kind: Kind, from: Int, to: Int) = _state.update { StackOps.move(it, kind, from, to) }
    override fun moveById(kind: Kind, id: Long, to: Int) = _state.update { StackOps.moveById(it, kind, id, to) }
    override fun add(kind: Kind, text: String, onTop: Boolean) = _state.update { StackOps.add(it, kind, text, onTop) }
    override fun edit(kind: Kind, id: Long, text: String) = _state.update { StackOps.edit(it, kind, id, text) }
    override fun deleteDone(kind: Kind, id: Long) = _state.update { StackOps.deleteDone(it, kind, id) }
    override fun clearAll() { _state.value = StackState() }
    override fun restoreSamples() { _state.value = SampleData.state(clock()) }
}
