package app.stacknotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import app.stacknotes.model.WhenLabel

private val Tilts = floatArrayOf(-1.2f, 1f, 0.6f, -0.8f)

/** The done pile: flip back through finished notes and copy one back onto the stack. */
@Composable
fun DoneScreen(
    items: List<Note>,
    kind: Kind,
    query: String,
    onQuery: (String) -> Unit,
    now: () -> Long,
    onCopy: (Note) -> Unit,
    onDelete: (Note) -> Unit,
    onClose: () -> Unit,
) {
    val projects = kind == Kind.PROJECTS
    val n = items.size
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) items else items.filter { it.text.lowercase().contains(q) }
    val copyText = if (projects) "Copy to projects" else "Copy to tasks"
    val nowMs = now()

    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                BasicText(if (projects) "Finished projects" else "Done pile", style = hand(30, C.Text, lineHeight = 1.1f))
                Spacer(Modifier.height(4.dp))
                BasicText(
                    when {
                        projects -> if (n == 1) "1 finished project" else "$n finished projects"
                        n == 1 -> "1 finished task"
                        else -> "$n finished tasks, face down. Flip back through them any time."
                    },
                    style = ui(13, color = C.Muted),
                )
            }
            Row(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(C.Raised).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StrokeIcon(Paths.Search, C.Muted)
                val placeholder = if (projects) "Search finished projects" else "Search finished tasks"
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) BasicText(placeholder, style = ui(15, color = C.Muted))
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = ui(15, color = C.Text),
                        cursorBrush = SolidColor(C.Note),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = if (projects) "Search finished projects" else "Search done tasks" },
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(shown, key = { _, d -> d.id }) { i, d ->
                // Each note was crumpled and thrown; here it's smoothed out again, creases and all.
                val creases = remember(d.id) { Creases(d.id) }
                val shape = remember(creases) { SmoothedOutShape(creases) }
                Column(
                    Modifier
                        .aspectRatio(1f)
                        .rotate(Tilts[i % 4])
                        .shadow(6.dp, shape)
                        .background(C.NoteSmoothed, shape)
                        .drawBehind { drawSmoothedOut(creases) }
                        .padding(top = 12.dp, bottom = 8.dp),
                ) {
                    BasicText(
                        d.doneAt?.let { WhenLabel.format(nowMs, it) } ?: "",
                        style = ui(11, FontWeight.SemiBold, C.InkSoft),
                        modifier = Modifier.padding(start = 14.dp, end = 12.dp),
                    )
                    BasicText(
                        d.text,
                        style = hand(21f, C.Ink, lineHeight = 1.1f),
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 14.dp, end = 12.dp, top = 4.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(start = 4.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            Modifier
                                .weight(1f, fill = false)
                                .height(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(role = Role.Button) { onCopy(d) }
                                .semantics(mergeDescendants = true) { contentDescription = "$copyText: “${d.text}”" }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StrokeIcon(Paths.Copy, C.Ink, size = 16.dp, stroke = 2.2f)
                            // Wraps to two lines on narrow tiles rather than being cut off.
                            BasicText(copyText, style = ui(13, FontWeight.SemiBold, C.Ink, lineHeight = 1.15f), maxLines = 2)
                        }
                        Box(
                            Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(role = Role.Button) { onDelete(d) }
                                .semantics { contentDescription = "Delete “${d.text}”" },
                            contentAlignment = Alignment.Center,
                        ) { StrokeIcon(Paths.Trash, C.InkSoft, size = 18.dp) }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().drawBehind { drawLine(C.Line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }) {
            Pill(onClick = onClose, filled = true, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp)) {
                PillLabel(if (projects) "Back to projects" else "Back to tasks", C.Desk)
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}
