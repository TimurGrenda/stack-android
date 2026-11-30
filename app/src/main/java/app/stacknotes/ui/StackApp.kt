package app.stacknotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import app.stacknotes.data.FileCheck
import app.stacknotes.data.FileSync
import app.stacknotes.data.StackStore
import app.stacknotes.data.SyncStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import app.stacknotes.model.Removal
import app.stacknotes.model.StackOps
import kotlinx.coroutines.delay

enum class Tab { DESK, PROJECTS }
enum class Overlay { WRITE, FAN, DONE, HELP, SYNC, VOICE }

/** Where the app opens: the design's five starting views. [dictate]: start listening for the note. */
data class Start(val tab: Tab = Tab.DESK, val overlay: Overlay? = null, val draft: String = "", val dictate: Boolean = false)

private val NoSync = MutableStateFlow(SyncStatus())

@Composable
fun StackApp(
    store: StackStore,
    start: Start = Start(),
    launch: Pair<Int, Start>? = null,
    now: () -> Long = System::currentTimeMillis,
    sync: FileSync? = null,
    voice: VoiceInput = rememberVoiceInput(),
    sounds: PaperSounds = rememberPaperSounds(),
) {
    val state by store.state.collectAsState()
    val syncStatus by (sync?.sync ?: NoSync).collectAsState()
    var syncNotice by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // Each ask to dictate (from the mic widget) starts listening once the write screen is up.
    var dictateAsk by rememberSaveable { mutableIntStateOf(if (start.dictate) 1 else 0) }
    var dictateHandled by rememberSaveable { mutableIntStateOf(0) }
    var dictating by rememberSaveable { mutableStateOf(start.dictate) }
    var tab by rememberSaveable { mutableStateOf(start.tab) }
    var overlay by rememberSaveable { mutableStateOf(start.overlay) }
    var draft by rememberSaveable { mutableStateOf(start.draft) }
    var query by rememberSaveable { mutableStateOf("") }
    var snack by remember { mutableStateOf<Removal?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    // Editing reuses the write screen; these say which note, and where to go back to.
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editReturn by rememberSaveable { mutableStateOf<Overlay?>(null) }
    val reorder = remember { ReorderState() }
    val kind = if (tab == Tab.PROJECTS) Kind.PROJECTS else Kind.TASKS

    // Widget taps re-open the app on a given view.
    LaunchedEffect(launch?.first) {
        launch?.second?.let {
            tab = it.tab; overlay = it.overlay; draft = it.draft; editId = null
            dictating = it.dictate
            if (it.dictate) dictateAsk++
        }
    }
    fun dictate() {
        dictating = true
        val before = draft
        voice.start { words -> draft = dictatedNote(before, words) }
    }
    // Once per ask: turning the phone mid-note doesn't start listening again.
    LaunchedEffect(dictateAsk) {
        if (dictateAsk > dictateHandled && overlay == Overlay.WRITE) { dictateHandled = dictateAsk; dictate() }
    }
    // Closing the note stops listening.
    LaunchedEffect(overlay) { if (overlay != Overlay.WRITE) { voice.cancel(); dictating = false } }

    fun useFile(uri: Uri) {
        val s = sync ?: return
        syncNotice = null
        scope.launch {
            when (val c = s.check(uri.toString())) {
                FileCheck.Empty -> s.link(uri.toString(), replacePhone = false)
                is FileCheck.Notes -> {
                    val phoneEmpty = state.tasks.isEmpty() && state.projects.isEmpty() && state.doneTasks.isEmpty() && state.doneProjects.isEmpty()
                    if (phoneEmpty || c.state == state) s.link(uri.toString(), replacePhone = true)
                    else confirm = Confirm.UseFile(uri.toString(), c.name, c.state.tasks.size, c.state.projects.size)
                }
                is FileCheck.NotStack -> syncNotice = "“${c.name}” isn’t a Stack sync file, so it was left alone. Pick another, or create a new one."
                is FileCheck.Failed -> syncNotice = c.message
            }
        }
    }
    val createFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) { syncNotice = null; sync?.link(uri.toString(), replacePhone = false) }
    }
    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::useFile) }
    LaunchedEffect(snack) {
        if (snack != null) { delay(4500); snack = null }
    }

    fun startEdit(note: Note) {
        editReturn = overlay; editId = note.id; draft = note.text; overlay = Overlay.WRITE
    }
    fun finishEdit() { overlay = editReturn; editId = null; editReturn = null; draft = "" }
    fun closeWrite() {
        if (editId != null) finishEdit() else { overlay = if (tab == Tab.PROJECTS) Overlay.FAN else null; draft = "" }
    }
    fun showSnack(r: Removal?) { snack = r }

    reorder.onDrop = { drag, target, zone ->
        when (zone) {
            DropZone.DONE -> showSnack(store.remove(drag.kind, drag.id, toDone = true))
            DropZone.TRASH -> showSnack(store.remove(drag.kind, drag.id, toDone = false))
            null -> store.moveById(drag.kind, drag.id, target)
        }
        if (drag.fromDesk) overlay = null
    }

    BackHandler(enabled = confirm == null && (overlay != null || tab == Tab.PROJECTS)) {
        when {
            reorder.active != null -> Unit
            overlay == Overlay.WRITE -> closeWrite()
            overlay != null -> overlay = null
            else -> tab = Tab.DESK
        }
    }

    val density = LocalDensity.current
    Box(
        Modifier
            .fillMaxSize()
            .background(C.Desk)
            // One tracker at the root follows a lifted note, wherever the press started.
            .pointerInput(reorder) {
                awaitPointerEventScope {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val drag = reorder.active ?: continue
                        val c = ev.changes.firstOrNull { it.id == drag.pointer } ?: continue
                        reorder.pointer = c.position
                        reorder.recompute(density.density)
                        c.consume()
                        if (!c.pressed) reorder.finish()
                    }
                }
            },
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            AppBar(
                tab = tab,
                onTab = { tab = it; overlay = null },
                onHelp = { overlay = Overlay.HELP },
                onRestore = { store.restoreSamples(); snack = null },
                onClear = { confirm = Confirm.StartFresh },
                onSync = if (sync != null) ({ syncNotice = null; overlay = Overlay.SYNC }) else null,
                onVoice = { overlay = Overlay.VOICE },
                sounds = sounds,
            )
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val list = state.list(kind)
                when (overlay) {
                    null -> if (tab == Tab.DESK) {
                        DeskScreen(
                            list = list,
                            doneCount = state.doneTasks.size,
                            reorder = reorder,
                            onPop = { showSnack(store.pop(Kind.TASKS)) },
                            onTuck = { store.tuck(Kind.TASKS) },
                            onWrite = { draft = ""; editId = null; overlay = Overlay.WRITE },
                            // Same as the mic widget: a fresh note that starts listening straight away.
                            onDictate = { draft = ""; editId = null; overlay = Overlay.WRITE; dictating = true; dictateAsk++ },
                            onFan = { overlay = Overlay.FAN },
                            onDone = { query = ""; overlay = Overlay.DONE },
                            onLift = { overlay = Overlay.FAN },
                            onEdit = { startEdit(it) },
                            sounds = sounds,
                        )
                    } else {
                        ProjectsScreen(
                            list = list,
                            doneCount = state.doneProjects.size,
                            onOpenBox = { overlay = Overlay.FAN },
                            onFinish = { showSnack(store.pop(Kind.PROJECTS)) },
                            onDone = { query = ""; overlay = Overlay.DONE },
                            onEdit = { startEdit(it) },
                        )
                    }
                    Overlay.WRITE -> WriteScreen(
                        list = list,
                        kind = kind,
                        draft = draft,
                        editIndex = editId?.let { id -> list.indexOfFirst { it.id == id }.takeIf { it >= 0 } },
                        onDraft = { draft = it },
                        voice = voice,
                        onMic = { if (voice.listening) voice.stop() else dictate() },
                        // Keyboard up, unless the note is being dictated (then only if dictation couldn't start).
                        autoFocus = !dictating || (!voice.listening && voice.message != null),
                        onCancel = { closeWrite() },
                        onStick = { onTop -> store.add(kind, draft, onTop); closeWrite() },
                        onSave = {
                            val id = editId
                            when {
                                id == null -> closeWrite()
                                StackOps.cleanText(draft).isEmpty() -> confirm = Confirm.ThrowEdit(id)
                                else -> { store.edit(kind, id, draft); finishEdit() }
                            }
                        },
                    )
                    Overlay.FAN -> FanScreen(
                        list = list,
                        kind = kind,
                        reorder = reorder,
                        onMove = { from, to -> store.move(kind, from, to) },
                        onRemove = { id, toDone -> showSnack(store.remove(kind, id, toDone)) },
                        onAdd = { draft = ""; editId = null; overlay = Overlay.WRITE },
                        onClose = { overlay = null },
                        onEdit = { startEdit(it) },
                    )
                    Overlay.DONE -> DoneScreen(
                        items = state.done(kind),
                        kind = kind,
                        query = query,
                        onQuery = { query = it },
                        now = now,
                        onCopy = { draft = it.text; editId = null; overlay = Overlay.WRITE },
                        onDelete = { confirm = Confirm.DeleteDone(it.id, it.text) },
                        onClose = { overlay = null },
                    )
                    Overlay.HELP -> GesturesScreen(onClose = { overlay = null })
                    Overlay.VOICE -> VoiceScreen(
                        engines = remember { voice.engines() },
                        selected = voice.engine,
                        onSelect = { voice.chooseEngine(it) },
                        onClose = { overlay = null },
                    )
                    Overlay.SYNC -> SyncScreen(
                        status = syncStatus,
                        notice = syncNotice,
                        now = now,
                        onCreate = { runCatching { createFile.launch("stack.json") }.onFailure { syncNotice = "This phone has no file picker to create the file with." } },
                        onOpen = { runCatching { openFile.launch(arrayOf("*/*")) }.onFailure { syncNotice = "This phone has no file picker to choose a file with." } },
                        onSyncNow = { sync?.syncNow() },
                        onUnlink = { confirm = Confirm.StopSync },
                        onClose = { overlay = null },
                    )
                }
            }
        }

        val current = snack
        if (current != null && (overlay == null || overlay == Overlay.FAN) && reorder.active == null) {
            val bottom = when {
                overlay == null && tab == Tab.DESK -> 212.dp
                overlay == Overlay.FAN -> 100.dp
                else -> 24.dp
            }
            Column(Modifier.align(Alignment.BottomCenter)) {
                Snack(
                    text = (if (current.toDone) "Done: " else "Thrown away: ") + current.item.text,
                    onUndo = { store.undo(current); snack = null },
                )
                Spacer(Modifier.height(bottom))
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }

        when (val c = confirm) {
            null -> Unit
            is Confirm.DeleteDone -> ConfirmDialog(
                title = "Delete this note?",
                body = "“${c.text}” will be removed from the done pile for good.",
                noText = "Cancel", yesText = "Delete",
                onNo = { confirm = null },
                onYes = { store.deleteDone(kind, c.id); confirm = null },
            )
            is Confirm.ThrowEdit -> ConfirmDialog(
                title = "Throw this note away?",
                body = "You cleared all the text. Throw the note away, or keep editing it.",
                noText = "Keep editing", yesText = "Throw away",
                onNo = { confirm = null },
                onYes = { showSnack(store.remove(kind, c.id, toDone = false)); confirm = null; finishEdit() },
            )
            Confirm.StartFresh -> ConfirmDialog(
                title = "Start fresh?",
                body = "This clears every task, project and done pile.",
                noText = "Keep", yesText = "Clear everything",
                onNo = { confirm = null },
                onYes = { store.clearAll(); snack = null; overlay = null; editId = null; confirm = null },
            )
            is Confirm.UseFile -> ConfirmDialog(
                title = "Use the notes in this file?",
                body = "“${c.name}” has ${count(c.tasks, "task")} and ${count(c.projects, "project")}. Replace the notes on this phone with them, or combine both and keep every note.",
                noText = "Combine both", yesText = "Replace this phone’s",
                onNo = { sync?.link(c.uri, replacePhone = false); confirm = null },
                onYes = { sync?.link(c.uri, replacePhone = true); confirm = null },
                onDismiss = { confirm = null },
            )
            Confirm.StopSync -> ConfirmDialog(
                title = "Stop syncing?",
                body = "Your notes stay on this phone. “${syncStatus.name}” is left as it is, and stops getting changes.",
                noText = "Keep syncing", yesText = "Stop syncing",
                onNo = { confirm = null },
                onYes = { sync?.unlink(); confirm = null },
            )
        }
    }
}

@Composable
private fun count(n: Int, what: String) = if (n == 1) "1 $what" else "$n ${what}s"

@Composable
private fun AppBar(
    tab: Tab,
    onTab: (Tab) -> Unit,
    onHelp: () -> Unit,
    onRestore: () -> Unit,
    onClear: () -> Unit,
    onSync: (() -> Unit)?,
    onVoice: () -> Unit,
    sounds: PaperSounds,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText("stack", style = hand(28, C.Note, FontWeight.Bold, lineHeight = 1f))
        Row(
            Modifier.clip(RoundedCornerShape(24.dp)).background(C.Raised).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TabButton("Tasks", tab == Tab.DESK) { onTab(Tab.DESK) }
            TabButton("Projects", tab == Tab.PROJECTS) { onTab(Tab.PROJECTS) }
        }
        Box {
            IconTap(onClick = { menu = true }, label = "More options") {
                StrokeIcon(Paths.More, C.Text, size = 22.dp, stroke = 2.4f)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = C.Raised) {
                DropdownMenuItem(text = { Text("How it works", style = ui(15, color = C.Text)) }, onClick = { menu = false; onHelp() })
                DropdownMenuItem(text = { Text("Voice input…", style = ui(15, color = C.Text)) }, onClick = { menu = false; onVoice() })
                if (onSync != null) DropdownMenuItem(text = { Text("Sync file…", style = ui(15, color = C.Text)) }, onClick = { menu = false; onSync() })
                // A switch: the menu stays open so the tick can be seen to change.
                DropdownMenuItem(
                    text = { Text("Paper sounds", style = ui(15, color = C.Text)) },
                    trailingIcon = {
                        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                            if (sounds.enabled) StrokeIcon(Paths.Check, C.Note, size = 20.dp, stroke = 2.4f)
                        }
                    },
                    onClick = { sounds.enabled = !sounds.enabled },
                    modifier = Modifier.semantics {
                        role = Role.Switch
                        toggleableState = ToggleableState(sounds.enabled)
                        stateDescription = if (sounds.enabled) "On" else "Off"
                    },
                )
                DropdownMenuItem(text = { Text("Bring back the sample notes", style = ui(15, color = C.Text)) }, onClick = { menu = false; onRestore() })
                DropdownMenuItem(text = { Text("Start fresh…", style = ui(15, color = C.Trash)) }, onClick = { menu = false; onClear() })
            }
        }
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(40.dp)
            .defaultMinSize(minWidth = 84.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) C.Note else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = ui(14, FontWeight.SemiBold, if (selected) C.Desk else C.Text))
    }
}

@Composable
private fun Snack(text: String, onUndo: () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .shadow(12.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(C.Snack)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text,
            style = ui(14, FontWeight.Medium, C.Desk),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) { BasicText("Undo", style = ui(14, FontWeight.Bold, C.SnackAction)) }
    }
}
