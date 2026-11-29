package app.stacknotes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.stacknotes.model.Kind
import app.stacknotes.model.Note
import kotlin.math.ceil

private val Ease = CubicBezierEasing(0.2f, 0.7f, 0.3f, 1f)
private val Tilts = floatArrayOf(-0.4f, 0.3f, -0.2f, 0.4f, -0.3f)

/** The whole stack spread out (tasks) or the project box opened: hold and drag to reorder or drop on a zone. */
@Composable
fun FanScreen(
    list: List<Note>,
    kind: Kind,
    reorder: ReorderState,
    onMove: (Int, Int) -> Unit,
    onRemove: (Long, Boolean) -> Unit,
    onAdd: () -> Unit,
    onClose: () -> Unit,
    onEdit: (Note) -> Unit,
) {
    val isBox = kind == Kind.PROJECTS
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val lifted = reorder.active
    val n = list.size
    reorder.count = n
    reorder.scroll = scroll.value.toFloat()

    // Scroll the list while a lifted note is held near its top or bottom edge. Frames run only while
    // the finger is in an edge band, so a note held still in the middle costs nothing.
    LaunchedEffect(lifted != null) {
        if (lifted == null) return@LaunchedEffect
        fun step(): Float {
            val d = density.density
            val y = (reorder.pointer.y - reorder.listTop) / d
            val h = reorder.listHeight / d
            return when {
                y < 56f -> -ceil((56f - y) / 5f)
                y > h - 56f && y < h + 4f -> ceil((y - (h - 56f)) / 5f)
                else -> 0f
            }
        }
        snapshotFlow { reorder.active != null && step() != 0f }.collectLatest { edge ->
            while (edge && reorder.active != null) {
                withFrameNanos { }
                val s = step()
                if (s == 0f) break
                if (scroll.scrollBy(s * density.density) == 0f) break // already at the end
                reorder.scroll = scroll.value.toFloat()
                reorder.recompute(density.density)
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(top = 8.dp).background(if (isBox) C.BoxDesk else C.Desk)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)) {
            BasicText(if (isBox) "Box open" else "The whole stack", style = hand(28, C.Text, lineHeight = 1.1f))
            Spacer(Modifier.height(4.dp))
            BasicText(
                "Tap a note to edit it. Hold and drag to move it, or drop it on Done or Throw away below.",
                style = ui(13, color = C.Muted),
            )
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned {
                    reorder.listTop = it.positionInRoot().y
                    reorder.listHeight = it.size.height.toFloat()
                }
                .verticalScroll(scroll, enabled = lifted == null)
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
        ) {
            val listH = if (n > 0) (n - 1) * ReorderState.ROW_STEP + ReorderState.ROW_H + (ReorderState.GAP - ReorderState.ROW_STEP) else 0f
            Box(Modifier.fillMaxWidth().height(listH.dp)) {
                if (lifted != null) {
                    val slotTop by animateDpAsState(
                        (if (reorder.target == 0) 6f else reorder.target * ReorderState.ROW_STEP + 16f).dp,
                        tween(170, easing = Ease), label = "slot",
                    )
                    Box(
                        Modifier
                            .offset(y = slotTop)
                            .fillMaxWidth()
                            .height(26.dp)
                            .background(C.Note.copy(alpha = 0.08f), RoundedCornerShape(3.dp))
                            .dashed(C.Note.copy(alpha = 0.75f), 3.dp),
                    )
                }
                val others = if (lifted != null) list.filter { it.id != lifted.id } else list
                list.forEachIndexed { i, note ->
                    key(note.id) {
                        val isLifted = lifted?.id == note.id
                        val pos: Int
                        val top: Float
                        when {
                            isLifted -> { pos = reorder.target; top = reorder.floatTop }
                            lifted != null -> {
                                val j = others.indexOf(note)
                                pos = if (j < reorder.target) j else j + 1
                                top = if (j < reorder.target) j * ReorderState.ROW_STEP else j * ReorderState.ROW_STEP + ReorderState.GAP
                            }
                            else -> { pos = i; top = i * ReorderState.ROW_STEP }
                        }
                        FanRow(
                            note = note,
                            index = i,
                            pos = pos,
                            top = top,
                            count = n,
                            lifted = isLifted,
                            overZone = isLifted && reorder.zone != null,
                            onLongPress = { pointer, at ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                reorder.begin(note.id, kind, pointer, at, i, fromDesk = false)
                            },
                            onMove = { to -> onMove(i, to) },
                            onRemove = { toDone -> onRemove(note.id, toDone) },
                            onEdit = { onEdit(note) },
                            lastIndex = n - 1,
                        )
                    }
                }
            }
        }

        // Idle actions and drop zones share one 92dp slot, so nothing jumps.
        Box(Modifier.fillMaxWidth().drawBehind { drawLine(C.Line, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx()) }) {
            if (lifted == null) {
                reorder.zoneRect = null
                Row(
                    Modifier.fillMaxWidth().height(92.dp).padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (isBox) {
                        Pill(onClick = onAdd, modifier = Modifier.weight(1f), outline = C.Box) { PillLabel("Add project", C.Text) }
                    }
                    Pill(onClick = onClose, modifier = Modifier.weight(1f), filled = true) {
                        PillLabel(if (isBox) "Close the box" else "Gather up", C.Desk)
                    }
                }
            } else {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .onGloballyPositioned { reorder.zoneRect = it.boundsInRoot() }
                        .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Zone("Done", Paths.Check, 2.4f, reorder.zone == DropZone.DONE, C.Note, Modifier.weight(1f))
                    Zone("Throw away", Paths.Trash, 2f, reorder.zone == DropZone.TRASH, C.Trash, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun Zone(label: String, icon: String, stroke: Float, hot: Boolean, hotColor: Color, modifier: Modifier) {
    val bg by animateColorAsState(if (hot) hotColor else C.Tray, tween(120), label = "zone")
    val fg = if (hot) C.Desk else C.Text
    Row(
        modifier
            .height(52.dp)
            .background(bg, RoundedCornerShape(14.dp))
            .dashed(if (hot) hotColor else C.ZoneIdle, 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StrokeIcon(icon, fg, size = 20.dp, stroke = stroke)
        BasicText(label, style = ui(15, FontWeight.SemiBold, fg))
    }
}

@Composable
private fun FanRow(
    note: Note,
    index: Int,
    pos: Int,
    top: Float,
    count: Int,
    lifted: Boolean,
    overZone: Boolean,
    lastIndex: Int,
    onLongPress: (androidx.compose.ui.input.pointer.PointerId, Offset) -> Unit,
    onMove: (Int) -> Unit,
    onRemove: (Boolean) -> Unit,
    onEdit: () -> Unit,
) {
    val animTop by animateDpAsState(top.dp, if (lifted) tween(0) else tween(170, easing = Ease), label = "top")
    val height by animateDpAsState(if (lifted) 84.dp else 50.dp, tween(140), label = "h")
    val alpha by animateFloatAsState(if (lifted) (if (overZone) 0.9f else 0.55f) else 1f, tween(120), label = "a")
    val scale by animateFloatAsState(if (lifted) 1.02f else 1f, tween(140), label = "s")
    val rot by animateFloatAsState(if (lifted) -0.8f else Tilts[index % 5], tween(170), label = "r")
    val rootPos = remember { floatArrayOf(0f, 0f) }
    val gripPos = remember { floatArrayOf(0f, 0f) }
    val longPress by rememberUpdatedState(onLongPress)
    val move by rememberUpdatedState(onMove)
    val edit by rememberUpdatedState(onEdit)
    val label = "Move “${note.text}”. Drag, or use arrow keys."

    Box(
        Modifier
            .zIndex(if (lifted) 1000f else (count - pos).toFloat())
            .offset(y = animTop)
            .fillMaxWidth()
            .height(height)
            .graphicsLayer { this.alpha = alpha; scaleX = scale; scaleY = scale; rotationZ = rot }
            .shadow(if (lifted) 18.dp else 3.dp, RoundedCornerShape(3.dp))
            .background(C.Note, RoundedCornerShape(3.dp))
            .drawBehind {
                // The shadow of the note above, which covers this one's top 12dp.
                if (pos > 0 && !lifted) {
                    val y0 = 12.dp.toPx()
                    drawRect(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Transparent), startY = y0, endY = y0 + 6.dp.toPx()),
                        topLeft = Offset(0f, y0),
                        size = androidx.compose.ui.geometry.Size(size.width, 6.dp.toPx()),
                    )
                }
            }
            .onGloballyPositioned { it.positionInRoot().let { p -> rootPos[0] = p.x; rootPos[1] = p.y } }
            .pointerInput(note.id) {
                // Tap to edit; hold still for a moment to lift; moving first scrolls the list instead.
                val slop = 8.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var tapped = false
                    val held = withTimeoutOrNull(260) {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                            // Consumed: the list scrolled, or the grip lifted the note.
                            if (c.isConsumed || (c.position - down.position).getDistance() > slop) return@withTimeoutOrNull false
                            if (!c.pressed) { tapped = true; return@withTimeoutOrNull false }
                        }
                        @Suppress("UNREACHABLE_CODE") false
                    }
                    if (tapped && !down.isConsumed) edit()
                    if (held == null) longPress(down.id, Offset(rootPos[0], rootPos[1]) + down.position)
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = "${if (pos == 0) "Top" else "Number ${pos + 1}"}: ${note.text}"
                onClick("Edit") { edit(); true }
                customActions = listOfNotNull(
                    if (index > 0) CustomAccessibilityAction("Move up") { onMove(index - 1); true } else null,
                    if (index < lastIndex) CustomAccessibilityAction("Move down") { onMove(index + 1); true } else null,
                    if (index > 0) CustomAccessibilityAction("Move to top") { onMove(0); true } else null,
                    CustomAccessibilityAction("Done") { onRemove(true); true },
                    CustomAccessibilityAction("Throw away") { onRemove(false); true },
                )
            },
    ) {
        Row(
            Modifier.fillMaxSize().padding(start = 12.dp, end = if (lifted) 12.dp else 0.dp),
            verticalAlignment = if (lifted) Alignment.CenterVertically else Alignment.Bottom,
        ) {
            BasicText(
                if (pos == 0) "TOP" else "${pos + 1}",
                style = ui(11, FontWeight.Bold, C.InkSoft, tracking = androidx.compose.ui.unit.TextUnit(0.04f, androidx.compose.ui.unit.TextUnitType.Em)),
                modifier = Modifier.width(30.dp).padding(bottom = if (lifted) 0.dp else 12.dp),
            )
            BasicText(
                note.text,
                style = hand(if (lifted) 22f else 19f, C.Ink),
                maxLines = if (lifted) 3 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(bottom = if (lifted) 0.dp else 7.dp),
            )
            if (!lifted) {
                Box(
                    Modifier
                        .size(width = 44.dp, height = 38.dp)
                        .onGloballyPositioned { it.positionInRoot().let { p -> gripPos[0] = p.x; gripPos[1] = p.y } }
                        .focusable()
                        .onKeyEvent {
                            if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (it.key) {
                                Key.DirectionUp -> { move(index - 1); true }
                                Key.DirectionDown -> { move(index + 1); true }
                                else -> false
                            }
                        }
                        .pointerInput(note.id) {
                            // The grip lifts at once, no hold needed.
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                longPress(down.id, Offset(gripPos[0], gripPos[1]) + down.position)
                            }
                        }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) { StrokeIcon(Paths.Grip, C.InkSoft, size = 20.dp, stroke = 2.6f) }
            }
        }
    }
}
