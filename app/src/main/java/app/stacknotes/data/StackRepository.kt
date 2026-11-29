package app.stacknotes.data

import android.content.Context
import app.stacknotes.model.Kind
import app.stacknotes.model.Removal
import app.stacknotes.model.StackOps
import app.stacknotes.model.StackState
import app.stacknotes.widget.Widgets
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The single source of truth, shared by the app and the home-screen widgets.
 * State lives in memory and is saved to a JSON file after every change.
 */
class StackRepository private constructor(
    private val file: File,
    private val onChanged: () -> Unit,
    private val clock: () -> Long,
) : StackStore {
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "stack-save").apply { isDaemon = true } }
    private val _state = MutableStateFlow(load())
    override val state: StateFlow<StackState> = _state.asStateFlow()

    private fun load(): StackState {
        val saved = runCatching { file.readText() }.getOrNull()?.let(StackCodec::decode)
        return saved ?: SampleData.state(clock()).also { save(it) }
    }

    private fun save(s: StackState) {
        val json = StackCodec.encode(s)
        writer.execute {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json)
            tmp.renameTo(file)
        }
    }

    private fun change(f: (StackState) -> StackState) {
        var changed = false
        _state.update { old -> f(old).also { changed = it != old } }
        if (changed) {
            save(_state.value)
            onChanged()
        }
    }

    override fun pop(kind: Kind): Removal? = take { StackOps.pop(it, kind, clock()) }

    override fun remove(kind: Kind, id: Long, toDone: Boolean): Removal? =
        take { StackOps.remove(it, kind, id, toDone, clock()) }

    private fun take(f: (StackState) -> Pair<StackState, Removal>?): Removal? {
        var removal: Removal? = null
        change { s -> f(s)?.let { (next, r) -> removal = r; next } ?: s }
        return removal
    }

    override fun undo(removal: Removal) = change { StackOps.undo(it, removal) }
    override fun tuck(kind: Kind) = change { StackOps.tuck(it, kind) }
    override fun move(kind: Kind, from: Int, to: Int) = change { StackOps.move(it, kind, from, to) }
    override fun moveById(kind: Kind, id: Long, to: Int) = change { StackOps.moveById(it, kind, id, to) }
    override fun add(kind: Kind, text: String, onTop: Boolean) = change { StackOps.add(it, kind, text, onTop) }
    override fun edit(kind: Kind, id: Long, text: String) = change { StackOps.edit(it, kind, id, text) }
    override fun deleteDone(kind: Kind, id: Long) = change { StackOps.deleteDone(it, kind, id) }
    override fun clearAll() = change { StackState() }
    override fun restoreSamples() = change { SampleData.state(clock()) }

    companion object {
        @Volatile private var instance: StackRepository? = null

        fun get(context: Context): StackRepository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                StackRepository(
                    file = File(app.filesDir, "stack.json"),
                    onChanged = { Widgets.refresh(app) },
                    clock = System::currentTimeMillis,
                ).also { instance = it }
            }
        }
    }
}
