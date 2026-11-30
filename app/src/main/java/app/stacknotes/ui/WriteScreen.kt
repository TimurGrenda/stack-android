package app.stacknotes.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import app.stacknotes.model.StackState

/**
 * Writing a new note: it hovers over the stack until you stick it on top or tuck it under.
 * With [editIndex] set, it rewrites the note at that position instead, and it stays where it is.
 */
@Composable
fun WriteScreen(
    list: List<Note>,
    kind: Kind,
    draft: String,
    onDraft: (String) -> Unit,
    onCancel: () -> Unit,
    onStick: (onTop: Boolean) -> Unit,
    editIndex: Int? = null,
    onSave: () -> Unit = {},
    autoFocus: Boolean = true,
    voice: VoiceInput? = null,
    onMic: () -> Unit = {},
) {
    val focus = remember { FocusRequester() }
    val editing = editIndex != null
    val ready = draft.isNotBlank()
    // The cursor starts at the end, so editing continues where the note leaves off.
    var field by remember { mutableStateOf(TextFieldValue(draft, TextRange(draft.length))) }
    if (field.text != draft) field = TextFieldValue(draft, TextRange(draft.length))
    val keyboard = LocalSoftwareKeyboardController.current
    // Focus the note and raise the keyboard, so you can write straight away.
    // Not while dictating: then the words land on the note as they're heard, and the keyboard would hide them.
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focus.requestFocus(); keyboard?.show() } }
    LaunchedEffect(voice?.listening) { if (voice?.listening == true) keyboard?.hide() }
    // The pile under the note: the rest of the stack, without the note being edited.
    val under = if (editing) list.filterIndexed { i, _ -> i != editIndex } else list
    val label = when {
        editing && kind == Kind.PROJECTS -> "Edit project"
        editing -> "Edit note"
        kind == Kind.PROJECTS -> "New project"
        else -> "New note"
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val size = noteSizeFor(maxWidth, maxHeight - 32.dp - 90.dp - 24.dp)
            val scale = size.value / 290f
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(32.dp))
                Box(Modifier.fillMaxWidth().height(size + 84.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.padding(top = 40.dp).size(size)) {
                        UnderPile(under.size, size)
                        Column(
                            Modifier
                                .offset(y = (-14).dp)
                                .rotate(-1f)
                                .size(size)
                                .shadow(22.dp, RoundedCornerShape(3.dp))
                                .background(C.Note, RoundedCornerShape(3.dp)),
                        ) {
                            Box(Modifier.fillMaxWidth().height((34 * scale).dp).background(C.NoteBand))
                            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = (26 * scale).dp, vertical = 4.dp)) {
                                val style = hand(36 * scale, C.Ink)
                                if (draft.isEmpty()) BasicText("One small thing…", style = style.copy(color = C.Ink.copy(alpha = 0.4f)))
                                BasicTextField(
                                    value = field,
                                    onValueChange = {
                                        val text = it.text.replace('\n', ' ').take(StackState.MAX_TEXT)
                                        field = it.copy(text = text)
                                        if (text != draft) onDraft(text)
                                    },
                                    textStyle = style,
                                    cursorBrush = SolidColor(C.Ink),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .focusRequester(focus)
                                        .semantics { contentDescription = label },
                                )
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(start = (26 * scale).dp, end = 8.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(
                                    "${draft.length} / ${StackState.MAX_TEXT}",
                                    style = ui(12, FontWeight.SemiBold, C.InkSoft),
                                    modifier = Modifier.weight(1f),
                                )
                                if (voice != null) MicButton(voice.listening, voice.level, onMic)
                            }
                        }
                    }
                }
                val voiceLine = when {
                    voice?.listening == true -> "Listening… say the note"
                    else -> voice?.message
                }
                if (voiceLine != null) BasicText(
                    voiceLine,
                    style = ui(13, FontWeight.SemiBold, C.Note).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).semantics { liveRegion = LiveRegionMode.Polite },
                ) else BasicText(
                    when {
                        editIndex == 0 -> "Editing the top note. It stays where it is."
                        editIndex != null -> "Editing note ${editIndex + 1} of ${list.size}. It stays where it is."
                        else -> list.firstOrNull()?.let { "On top of “${it.text}”, or tucked under all ${list.size}" } ?: "Starts a fresh stack"
                    },
                    style = ui(13, color = C.Muted).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (editing) {
                // Saving an empty note asks whether to throw it away, so Save is always on.
                Pill(onClick = onCancel, modifier = Modifier.weight(1f)) { PillLabel("Cancel", C.Text) }
                Pill(onClick = onSave, filled = true, modifier = Modifier.weight(1.4f)) { PillLabel("Save", C.Desk) }
            } else {
                Pill(onClick = onCancel, modifier = Modifier.weight(0.9f), outline = androidx.compose.ui.graphics.Color.Transparent) {
                    PillLabel("Cancel", C.Text)
                }
                Pill(onClick = { onStick(false) }, enabled = ready, modifier = Modifier.weight(1.15f), gap = 6.dp, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) {
                    StrokeIcon(Paths.TuckUnder, C.Text, size = 16.dp)
                    PillLabel("Tuck under", C.Text)
                }
                Pill(onClick = { onStick(true) }, enabled = ready, filled = true, modifier = Modifier.weight(1.25f)) {
                    PillLabel("Stick on top", C.Desk)
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars.union(WindowInsets.ime)))
    }
}

/** Dictate into the note. Filled while listening, with a ring that follows the voice. */
@Composable
private fun MicButton(listening: Boolean, level: Float, onClick: () -> Unit) {
    val ring by animateFloatAsState(if (listening) level else 0f, label = "mic level")
    Box(
        Modifier
            .size(44.dp)
            .drawBehind {
                if (listening) drawCircle(C.Ink.copy(alpha = 0.16f), radius = size.minDimension / 2 * (0.82f + 0.35f * ring))
            }
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = if (listening) "Stop dictating" else "Dictate the note" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(34.dp).background(if (listening) C.Ink else androidx.compose.ui.graphics.Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            StrokeIcon(Paths.Mic, if (listening) C.Note else C.InkSoft, size = 20.dp, stroke = 2.1f)
        }
    }
}
