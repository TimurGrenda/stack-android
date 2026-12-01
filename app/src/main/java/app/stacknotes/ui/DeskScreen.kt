package app.stacknotes.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import kotlin.math.abs
import kotlinx.coroutines.launch

private val Ease = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f)

/** Offsets of the notes under the top one: x, y (dp) and tilt, from the design. */
private val UnderOffsets = listOf(Triple(6f, 9f, 2.2f), Triple(11f, 17f, -2.4f), Triple(15f, 25f, 1.4f), Triple(19f, 32f, -1f))

/** Note size for the space available: 290dp on a typical phone, smaller on short or narrow screens. */
fun noteSizeFor(maxWidth: Dp, maxHeight: Dp): Dp = min(290.dp, min(maxWidth - 100.dp, maxHeight)).coerceAtLeast(160.dp)

/** The pile of notes under the top one, drawn back to front. */
@Composable
fun UnderPile(count: Int, size: Dp) {
    for (i in (count.coerceAtMost(4) - 1) downTo 0) {
        val (x, y, r) = UnderOffsets[i]
        Box(
            Modifier
                .offset(x.dp, y.dp)
                .rotate(r)
                .size(size)
                .shadow(2.dp, RoundedCornerShape(3.dp))
                .background(C.Under[i], RoundedCornerShape(3.dp)),
        )
    }
}

@Composable
fun DeskScreen(
    list: List<Note>,
    doneCount: Int,
    reorder: ReorderState,
    onPop: () -> Unit,
    onTuck: () -> Unit,
    onWrite: () -> Unit,
    onDictate: () -> Unit,
    onFan: () -> Unit,
    onDone: () -> Unit,
    onLift: () -> Unit,
    onEdit: (Note) -> Unit,
) {
    val n = list.size
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Offset of the top note in dp, set directly while dragging and animated on release.
    var dx by remember { mutableFloatStateOf(0f) }
    var dy by remember { mutableFloatStateOf(0f) }
    var tilt by remember { mutableFloatStateOf(0f) } // extra rotation while flung
    val pop by rememberUpdatedState(onPop)
    val lift by rememberUpdatedState(onLift)
    val edit by rememberUpdatedState(onEdit)
    val top by rememberUpdatedState(list.firstOrNull())
    val past = abs(dx) > 110f

    fun flingOff(dir: Int) = scope.launch {
        val x0 = dx; val y0 = dy; val t0 = tilt
        val tiltTo = dir * 28f - (-1.5f + (dir * 480f) / 18f)
        animate(0f, 1f, animationSpec = tween(200)) { f, _ ->
            dx = x0 + (dir * 480f - x0) * f
            dy = y0 + (-40f) * f
            tilt = t0 + (tiltTo - t0) * f
        }
        pop()
        dx = 0f; dy = 0f; tilt = 0f
    }

    fun settle() = scope.launch {
        val x0 = dx; val y0 = dy
        animate(1f, 0f, animationSpec = tween(220, easing = Ease)) { f, _ -> dx = x0 * f; dy = y0 * f }
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val size = noteSizeFor(maxWidth, maxHeight - 32.dp - 90.dp - 84.dp)
            val scale = size.value / 290f
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(32.dp))
                Box(Modifier.fillMaxWidth().height(size + 90.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.padding(top = 40.dp).size(size)) {
                        UnderPile(n - 1, size)
                        val note = list.firstOrNull()
                        if (note != null) {
                            val notePos = remember { floatArrayOf(0f, 0f) }
                            Box(
                                Modifier
                                    .size(size)
                                    .onGloballyPositioned { it.positionInRoot().let { p -> notePos[0] = p.x; notePos[1] = p.y } }
                                    .graphicsLayer {
                                        translationX = dx * density.density
                                        translationY = dy * density.density
                                        rotationZ = -1.5f + dx / 18f + tilt
                                    }
                                    .shadow(14.dp, RoundedCornerShape(3.dp))
                                    .background(C.Note, RoundedCornerShape(3.dp))
                                    .pointerInput(Unit) {
                                        val slop = 10.dp.toPx()
                                        awaitEachGesture {
                                            val down = awaitFirstDown()
                                            // Hold still: lift the note into the spread-out stack.
                                            var tapped = false
                                            val still = withTimeoutOrNull(380) {
                                                while (true) {
                                                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                                                    if (!c.pressed) { tapped = true; return@withTimeoutOrNull false }
                                                    if ((c.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
                                                }
                                                @Suppress("UNREACHABLE_CODE") false
                                            }
                                            val t = top
                                            if (still == null && t != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                lift()
                                                reorder.begin(t.id, Kind.TASKS, down.id, Offset(notePos[0], notePos[1]) + down.position, 0, fromDesk = true)
                                                return@awaitEachGesture
                                            }
                                            // A quick tap: rewrite the note in place.
                                            if (tapped) { t?.let(edit); return@awaitEachGesture }
                                            if (still != true) return@awaitEachGesture
                                            // Dragging: follow the finger, fling sideways to finish.
                                            var x = 0f
                                            while (true) {
                                                val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                                val d = (c.position - down.position) / density.density
                                                if (c.pressed) x = d.x
                                                if (!c.pressed) break
                                                c.consume()
                                                dx = d.x
                                                dy = d.y.coerceIn(-30f, 60f)
                                            }
                                            if (abs(x) > 110f) flingOff(if (x > 0) 1 else -1) else settle()
                                        }
                                    }
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "Top task: ${note.text}. ${underLabel(n)}"
                                        onClick("Edit") { onEdit(note); true }
                                        customActions = listOf(
                                            CustomAccessibilityAction("Done") { onPop(); true },
                                            CustomAccessibilityAction("Tuck under") { onTuck(); true },
                                            CustomAccessibilityAction("Spread out the stack") { onFan(); true },
                                        )
                                    },
                            ) {
                                NoteFace(note.text, underLabel(n), scale)
                            }
                        } else {
                            Column(
                                Modifier.size(size).dashed(C.Outline, 4.dp).padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                BasicText("All clear", style = hand(30, C.Text))
                                BasicText("Tap the pad to write the next thing.", style = ui(14, color = C.Muted, lineHeight = 1.4f).copy(textAlign = TextAlign.Center))
                            }
                        }
                    }
                }

                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    BasicText(
                        if (past) "Let go to mark it done" else "Tap — edit  ·  Fling — done  ·  Hold — move",
                        style = ui(13, FontWeight.Medium, if (past) C.Note else C.Muted),
                        modifier = Modifier.height(18.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Pill(onClick = onTuck, enabled = n >= 2, modifier = Modifier.weight(1f)) {
                            StrokeIcon(Paths.TuckUnder, C.Text)
                            PillLabel("Tuck under", C.Text)
                        }
                        Pill(onClick = onPop, enabled = n > 0, filled = true, modifier = Modifier.weight(1f)) {
                            StrokeIcon(Paths.Check, C.Desk, stroke = 2.4f)
                            PillLabel("Done", C.Desk)
                        }
                    }
                }
            }
        }
        Tray(doneCount = doneCount, onWrite = onWrite, onDictate = onDictate, onFan = onFan, onDone = onDone)
    }
}

fun underLabel(n: Int) = if (n <= 1) "last one" else "${n - 1} underneath"

/** Notes have no length limit: longer ones are written smaller, so more of them fits on the sticky. */
fun noteTextFit(text: String): Float = when {
    text.length <= 60 -> 1f
    text.length <= 110 -> 0.8f
    text.length <= 180 -> 0.66f
    else -> 0.56f
}

/** The face of a sticky note: the glue band, the handwriting, and a footer. */
@Composable
fun NoteFace(text: String, footer: String, scale: Float = 1f) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height((34 * scale).dp).background(C.NoteBand))
        BasicText(
            text,
            style = hand(36 * scale * noteTextFit(text), C.Ink),
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = (26 * scale).dp, end = (26 * scale).dp, top = 4.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(start = (26 * scale).dp, end = 20.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            BasicText(footer, style = ui(12, FontWeight.SemiBold, C.InkSoft))
        }
    }
}

@Composable
private fun Tray(doneCount: Int, onWrite: () -> Unit, onDictate: () -> Unit, onFan: () -> Unit, onDone: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(C.Tray)
            .drawBehind { drawLine(C.Line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) },
    ) {
        Row(
            Modifier.fillMaxWidth().height(196.dp).padding(start = 8.dp, end = 8.dp, top = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Top,
        ) {
            TrayButton("Write", "Write a new note", onWrite, Modifier.weight(1f)) {
                Box(Modifier.offset(2.dp, 8.dp).size(72.dp).background(C.Pad2, RoundedCornerShape(2.dp)))
                Box(Modifier.offset(2.dp, 4.dp).size(72.dp).background(C.Pad1, RoundedCornerShape(2.dp)))
                Box(
                    Modifier.offset(2.dp, 0.dp).size(72.dp).shadow(4.dp, RoundedCornerShape(2.dp)).background(C.Note, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center,
                ) { StrokeIcon(Paths.Plus, C.InkSoft, size = 28.dp, stroke = 2.2f) }
            }
            // Looks like the mic widget on the home screen: the pad with a mic and a small plus.
            TrayButton("Voice", "Dictate a new note", onDictate, Modifier.weight(1f)) {
                Box(Modifier.offset(2.dp, 8.dp).size(72.dp).background(C.Pad2, RoundedCornerShape(2.dp)))
                Box(Modifier.offset(2.dp, 4.dp).size(72.dp).background(C.Pad1, RoundedCornerShape(2.dp)))
                Box(
                    Modifier.offset(2.dp, 0.dp).size(72.dp).shadow(4.dp, RoundedCornerShape(2.dp)).background(C.Note, RoundedCornerShape(2.dp)),
                ) {
                    StrokeIcon(Paths.Mic, C.InkSoft, size = 28.dp, stroke = 2.1f, modifier = Modifier.align(Alignment.Center))
                    StrokeIcon(Paths.Plus, C.InkSoft, size = 15.dp, stroke = 3f, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 9.dp))
                }
            }
            TrayButton("Spread out", "Spread out the whole stack", onFan, Modifier.weight(1f)) {
                Box(Modifier.offset(4.dp, 58.dp).size(68.dp, 22.dp).background(C.Pad3, RoundedCornerShape(2.dp)))
                Box(Modifier.offset(4.dp, 40.dp).size(68.dp, 26.dp).shadow(3.dp, RoundedCornerShape(2.dp)).background(C.Pad2, RoundedCornerShape(2.dp)))
                Box(Modifier.offset(4.dp, 22.dp).size(68.dp, 26.dp).shadow(3.dp, RoundedCornerShape(2.dp)).background(C.Pad1, RoundedCornerShape(2.dp)))
                Box(Modifier.offset(4.dp, 4.dp).size(68.dp, 26.dp).shadow(3.dp, RoundedCornerShape(2.dp)).background(C.Note, RoundedCornerShape(2.dp)))
            }
            TrayButton("Done pile", "Open the done pile, $doneCount tasks", onDone, Modifier.weight(1f)) {
                Box(Modifier.offset(4.dp, 10.dp).rotate(7f).size(66.dp).background(C.Done3, RoundedCornerShape(2.dp)))
                Box(Modifier.offset(4.dp, 8.dp).rotate(-5f).size(66.dp).background(C.Done2, RoundedCornerShape(2.dp)))
                Box(
                    Modifier.offset(4.dp, 6.dp).rotate(2f).size(66.dp).shadow(4.dp, RoundedCornerShape(2.dp)).background(C.Done1, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.Center,
                ) { BasicText("$doneCount", style = hand(30, C.Desk, FontWeight.Bold, lineHeight = 1f)) }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun TrayButton(label: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, art: @Composable () -> Unit) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(76.dp, 82.dp)) { art() }
        BasicText(label, style = ui(13, FontWeight.SemiBold, C.Text), maxLines = 1)
    }
}
