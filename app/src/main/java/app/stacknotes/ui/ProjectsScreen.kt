package app.stacknotes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.stacknotes.model.Note
import kotlinx.coroutines.launch

/** The project box: only the top project shows. Opening the box takes a deliberate hold. */
@Composable
fun ProjectsScreen(
    list: List<Note>,
    doneCount: Int,
    onOpenBox: () -> Unit,
    onFinish: () -> Unit,
    onDone: () -> Unit,
    onEdit: (Note) -> Unit,
) {
    val n = list.size
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            ProjectBox(list.firstOrNull(), if (n > 1) "${n - 1} more inside" else "", onEdit)
            Spacer(Modifier.height(36.dp))
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HoldToOpen(onOpenBox)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pill(onClick = onFinish, enabled = n > 0, filled = true, modifier = Modifier.weight(1f)) {
                        StrokeIcon(Paths.Check, C.Desk, stroke = 2.4f)
                        PillLabel("Project finished", C.Desk)
                    }
                    Pill(
                        onClick = onDone,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 16.dp),
                        modifier = Modifier.semantics { contentDescription = "Open finished projects, $doneCount" },
                    ) {
                        Box(Modifier.size(26.dp)) {
                            Box(Modifier.padding(2.dp).fillMaxSize().rotate(8f).background(C.Done3, RoundedCornerShape(2.dp)))
                            Box(Modifier.padding(2.dp).fillMaxSize().rotate(-4f).background(C.Done1, RoundedCornerShape(2.dp)))
                        }
                        PillLabel("Done · $doneCount", C.Text)
                    }
                }
                BasicText(
                    "Only the top project shows. Shuffling the box is meant to take a moment of intent.",
                    style = ui(13, color = C.Muted, lineHeight = 1.4f).copy(textAlign = TextAlign.Center),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun ProjectBox(top: Note?, more: String, onEdit: (Note) -> Unit) {
    Box(
        Modifier
            .size(330.dp, 392.dp)
            .shadow(16.dp, RoundedCornerShape(6.dp))
            .background(C.Box, RoundedCornerShape(6.dp))
            .border(6.dp, C.BoxRim, RoundedCornerShape(6.dp)),
    ) {
        BasicText(
            "PROJECTS",
            style = ui(12, FontWeight.Bold, C.BoxInk, tracking = androidx.compose.ui.unit.TextUnit(0.22f, androidx.compose.ui.unit.TextUnitType.Em))
                .copy(textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
        )
        Box(
            Modifier
                .padding(start = 35.dp, top = 50.dp)
                .size(260.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(C.BoxWell)
                .innerShadow(),
        ) {
            if (top != null) {
                // Tap the project to rewrite it.
                BasicText(
                    top.text,
                    style = hand(32f, C.Ink),
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 12.dp, top = 14.dp)
                        .size(236.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(C.Note)
                        .clickable(onClickLabel = "Edit", role = Role.Button) { onEdit(top) }
                        .semantics { contentDescription = "Edit project “${top.text}”" }
                        .padding(22.dp),
                )
            } else {
                BasicText("Box is empty", style = hand(24, C.BoxEmpty), modifier = Modifier.align(Alignment.Center))
            }
        }
        BasicText(more, style = ui(13, FontWeight.SemiBold, C.BoxInk), modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 26.dp))
    }
}

/** A dark shading at the top edge, like the inside of a cardboard box; drawn under the contents. */
fun Modifier.innerShadow(): Modifier = drawBehind {
    drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), endY = 22.dp.toPx()))
}

@Composable
private fun HoldToOpen(onOpen: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val open by rememberUpdatedState(onOpen)
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .border(1.5.dp, C.Box, shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    val fill = scope.launch {
                        progress.animateTo(1f, tween((700 * (1 - progress.value)).toInt(), easing = LinearEasing))
                        progress.snapTo(0f)
                        open()
                    }
                    waitForUpOrCancellation()
                    if (fill.isActive) {
                        fill.cancel()
                        scope.launch { progress.animateTo(0f, tween(150)) }
                    }
                }
            }
            .focusable()
            .onKeyEvent {
                if (it.type == KeyEventType.KeyUp && (it.key == Key.Enter || it.key == Key.Spacebar)) { open(); true } else false
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick("Open the box") { open(); true }
            },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(C.BoxHold))
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StrokeIcon(Paths.Box, C.Text)
            BasicText("Hold to open the box", style = ui(15, FontWeight.SemiBold, C.Text))
        }
    }
}
