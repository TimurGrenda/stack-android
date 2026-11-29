package app.stacknotes.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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

/** Writing a new note: it hovers over the stack until you stick it on top or tuck it under. */
@Composable
fun WriteScreen(
    list: List<Note>,
    kind: Kind,
    draft: String,
    onDraft: (String) -> Unit,
    onCancel: () -> Unit,
    onStick: (onTop: Boolean) -> Unit,
    autoFocus: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    val ready = draft.isNotBlank()
    LaunchedEffect(Unit) { if (autoFocus) runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val size = noteSizeFor(maxWidth, maxHeight - 32.dp - 90.dp - 24.dp)
            val scale = size.value / 290f
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(32.dp))
                Box(Modifier.fillMaxWidth().height(size + 84.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.padding(top = 40.dp).size(size)) {
                        UnderPile(list.size, size)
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
                                val style = noteHand(draft, 36 * scale, C.Ink)
                                if (draft.isEmpty()) BasicText("One small thing…", style = style.copy(color = C.Ink.copy(alpha = 0.4f)))
                                BasicTextField(
                                    value = draft,
                                    onValueChange = { onDraft(it.replace('\n', ' ').take(StackState.MAX_TEXT)) },
                                    textStyle = style,
                                    cursorBrush = SolidColor(C.Ink),
                                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .focusRequester(focus)
                                        .semantics { contentDescription = if (kind == Kind.PROJECTS) "New project" else "New note" },
                                )
                            }
                            BasicText(
                                "${draft.length} / ${StackState.MAX_TEXT}",
                                style = ui(12, FontWeight.SemiBold, C.InkSoft),
                                modifier = Modifier.padding(start = (26 * scale).dp, end = 20.dp, bottom = 16.dp),
                            )
                        }
                    }
                }
                BasicText(
                    list.firstOrNull()?.let { "On top of “${it.text}”, or tucked under all ${list.size}" } ?: "Starts a fresh stack",
                    style = ui(13, color = C.Muted).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars.union(WindowInsets.ime)))
    }
}
