package app.stacknotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp

private data class Gesture(val gesture: String, val action: String, val physical: String, val icon: String, val tilt: Float, val bg: Color = C.Note)

private val Rows = listOf(
    Gesture("TAP THE PAD", "Write a note", "Peel a fresh sticky off the pad", Paths.Plus, -2f),
    Gesture("STICK ON TOP", "Push: interruption or prerequisite", "Slap it on the pile, top wins", Paths.StickOnTop, 2f),
    Gesture("FLING SIDEWAYS", "Done: pop the top note", "Crumple it, toss it on the done pile", Paths.Fling, -1.5f),
    Gesture("HOLD THE TOP NOTE", "Lift it and drop it anywhere in the stack", "Pull it off and slide it into the pile", Paths.Lift, 1.5f),
    Gesture("HOLD & DRAG ANY NOTE", "Reorder; the list tightens so all notes fit", "Spread the pile across the desk", Paths.Grip, 2f),
    Gesture("DROP ON A ZONE", "Done or Throw away, from any depth", "Pull one from the middle and bin it", Paths.Trash, -2f),
    Gesture("HOLD 0.7 s", "Open the project box", "Lift the cardboard lid, on purpose", Paths.Box, 1f, Color(0xFFD4B28A)),
    Gesture("TAP DONE PILE", "Look back · put one back on top", "Flip through the face-down pile", Paths.PutBack, -1f),
)

/** The gesture map from the design: every action, with the real-world move it mirrors. */
@Composable
fun GesturesScreen(onClose: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    BasicText("Handling the stack", style = hand(40, C.Note, lineHeight = 1f))
                    BasicText(
                        "Every action maps to something you'd do with a real pile of sticky notes. Each gesture also has a visible button, so nothing depends on knowing the gesture.",
                        style = ui(15, color = C.Muted, lineHeight = 1.45f),
                    )
                }
            }
            items(Rows) { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(C.Tray, RoundedCornerShape(12.dp))
                        .border(1.dp, C.Line, RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(Modifier.size(52.dp).rotate(r.tilt).background(r.bg, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
                        StrokeIcon(r.icon, C.Ink, size = 26.dp)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        BasicText(r.gesture, style = ui(11, FontWeight.Bold, C.Muted, tracking = TextUnit(0.12f, TextUnitType.Em)))
                        BasicText(r.action, style = ui(17, FontWeight.SemiBold, C.Text))
                        BasicText(r.physical, style = hand(17, Color(0xFFD8D3C2), lineHeight = 1.2f))
                    }
                }
            }
            item {
                BasicText(
                    "Not on the stack: habits, waiting-on-others, and scheduled events. Those belong in a calendar.",
                    style = ui(13, color = C.Muted, lineHeight = 1.45f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        Pill(onClick = onClose, filled = true, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp)) {
            PillLabel("Got it", C.Desk)
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}
