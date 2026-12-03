package app.stacknotes.data

import android.content.Context
import app.stacknotes.model.Kind
import app.stacknotes.model.Removal
import app.stacknotes.model.StackMerge
import app.stacknotes.model.StackOps
import app.stacknotes.model.StackState
import app.stacknotes.widget.Widgets
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The single source of truth, shared by the app and the home-screen widgets.
 * State lives in memory and is saved to a JSON file after every change.
 *
 * When a sync file is linked ([FileSync]), every change is also written there, and changes another
 * device made to it are merged in (see [StackMerge]). [baseFile] keeps the last version both agreed
 * on, which is what tells "changed here" from "changed there".
 */
class StackRepository internal constructor(
    private val file: File,
    private val baseFile: File,
    private val targets: SyncTargets,
    private val onChanged: () -> Unit,
    private val clock: () -> Long,
) : StackStore, FileSync {
    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "stack-save").apply { isDaemon = true } }
    private val _state = MutableStateFlow(load())
    override val state: StateFlow<StackState> = _state.asStateFlow()

    // Sync state below is only changed on the writer thread.
    @Volatile private var target: SyncTarget? = targets.saved()
    private var baseText: String? = runCatching { baseFile.readText() }.getOrNull()
    private var base: StackState? = baseText?.let(StackCodec::decode)
    private val syncQueued = AtomicBoolean(false)
    private val _sync = MutableStateFlow(target?.let { SyncStatus(linked = true, name = it.name, where = it.where) } ?: SyncStatus())
    override val sync: StateFlow<SyncStatus> = _sync.asStateFlow()

    init {
        syncNow()
    }

    private fun load(): StackState {
        val saved = runCatching { file.readText() }.getOrNull()?.let(StackCodec::decode)
        return saved ?: SampleData.state(clock()).also { save(it) }
    }

    private fun save(s: StackState) {
        val json = StackCodec.encode(s)
        writer.execute { writeAtomically(file, json) }
        syncNow()
    }

    private fun writeAtomically(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(f)
    }

    private fun change(f: (StackState) -> StackState) {
        var changed = false
        _state.update { old -> f(old).also { changed = it != old } }
        if (changed) {
            save(_state.value)
            onChanged()
        }
    }

    // ---- The sync file ----

    override fun syncNow() {
        if (target == null) return
        // One queued sync covers any number of changes made before it runs.
        if (syncQueued.getAndSet(true)) return
        writer.execute {
            syncQueued.set(false)
            syncWithFile()
        }
    }

    /** Reads the file, merges in what changed there, and writes back the result. Writer thread only. */
    private fun syncWithFile() {
        val t = target ?: return
        try {
            val text = t.read()
            val theirs = when {
                text.isBlank() -> null
                text == baseText -> base
                StackCodec.isStackFile(text) -> StackCodec.decode(text)
                else -> {
                    fail(t, "“${t.name}” doesn’t hold Stack notes any more, so it was left alone. Choose the file again, or another one.")
                    return
                }
            }
            val before = _state.value
            var merged = before
            _state.update { ours -> StackMerge.merge(base, ours, theirs).also { merged = it } }
            if (merged != before) {
                writeAtomically(file, StackCodec.encode(merged))
                onChanged()
            }
            val out = StackCodec.encode(merged, pretty = true)
            if (out != text) t.write(out)
            agree(out, merged)
            _sync.value = SyncStatus(linked = true, name = t.name, where = t.where, lastSync = clock())
        } catch (e: Exception) {
            fail(t, problem(t, e))
        }
    }

    /** Both sides now hold [text]: remember it as the base for the next merge. */
    private fun agree(text: String, s: StackState) {
        base = s
        baseText = text
        writeAtomically(baseFile, text)
    }

    private fun fail(t: SyncTarget, message: String) {
        _sync.value = _sync.value.copy(linked = true, name = t.name, where = t.where, error = message)
    }

    private fun problem(t: SyncTarget, e: Exception) = when (e) {
        is SecurityException -> "Stack can no longer open “${t.name}”. Choose the file again."
        else -> "Couldn’t sync with “${t.name}”" + (e.message?.let { ": ${it.trimEnd('.')}." } ?: ".") + " Your notes are safe on this phone."
    }

    override suspend fun check(uri: String): FileCheck = withContext(Dispatchers.IO) {
        try {
            val t = targets.open(uri)
            val text = t.read()
            when {
                text.isBlank() -> FileCheck.Empty
                StackCodec.isStackFile(text) -> FileCheck.Notes(t.name, StackCodec.decode(text)!!)
                else -> FileCheck.NotStack(t.name)
            }
        } catch (e: Exception) {
            FileCheck.Failed("Couldn’t open that file" + (e.message?.let { ": $it" } ?: "."))
        }
    }

    override fun link(uri: String, replacePhone: Boolean) {
        writer.execute {
            val t = try {
                targets.open(uri)
            } catch (e: Exception) {
                _sync.value = SyncStatus(error = "Couldn’t open that file.")
                return@execute
            }
            targets.save(t)
            target = t
            // No base: a merge then keeps every note from both sides.
            base = null
            baseText = null
            baseFile.delete()
            if (replacePhone) {
                val theirs = runCatching { t.read() }.getOrNull()?.takeIf(StackCodec::isStackFile)?.let(StackCodec::decode)
                if (theirs != null) {
                    _state.value = theirs
                    writeAtomically(file, StackCodec.encode(theirs))
                    onChanged()
                    agree(StackCodec.encode(theirs, pretty = true), theirs)
                }
            }
            syncWithFile()
        }
    }

    override fun unlink() {
        writer.execute {
            targets.save(null)
            target = null
            base = null
            baseText = null
            baseFile.delete()
            _sync.value = SyncStatus()
        }
    }

    /** Waits for queued saves and syncs. For tests. */
    internal fun awaitIdle() {
        writer.submit {}.get()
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
    /** Puts the design's sample notes back. Not in the app's menu: the emulator tests start from them. */
    fun restoreSamples() = change { SampleData.state(clock()) }

    companion object {
        @Volatile private var instance: StackRepository? = null

        fun get(context: Context): StackRepository = instance ?: synchronized(this) {
            instance ?: run {
                val app = context.applicationContext
                StackRepository(
                    file = File(app.filesDir, "stack.json"),
                    baseFile = File(app.filesDir, "sync-base.json"),
                    targets = DocumentTargets(app),
                    onChanged = { Widgets.refresh(app) },
                    clock = System::currentTimeMillis,
                ).also { instance = it }
            }
        }
    }
}
