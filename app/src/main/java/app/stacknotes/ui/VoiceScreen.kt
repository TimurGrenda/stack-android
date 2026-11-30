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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp

/** Which speech-to-text app dictation uses. */
@Composable
fun VoiceScreen(engines: List<VoiceEngine>, selected: String, onSelect: (String) -> Unit, onClose: () -> Unit) {
    // A chosen app that's gone is replaced by the phone's default when dictating, so show that.
    val current = if (engines.any { it.id == selected }) selected else VoiceEngines.DEFAULT
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    BasicText("Voice input", style = hand(40, C.Note, lineHeight = 1f))
                    BasicText(
                        "The app that turns your voice into text when you dictate a note. Pick one that runs on the phone, like Marmalade, and your voice never leaves it.",
                        style = ui(15, color = C.Muted, lineHeight = 1.45f),
                    )
                }
            }
            val groups = listOf(
                null to engines.filter { it.kind == VoiceEngine.Kind.DEFAULT },
                "LISTENS INSIDE STACK" to engines.filter { it.kind == VoiceEngine.Kind.IN_APP },
                "OPENS ITS OWN SCREEN" to engines.filter { it.kind == VoiceEngine.Kind.SCREEN },
            )
            groups.forEach { (heading, list) ->
                if (list.isEmpty()) return@forEach
                if (heading != null) item {
                    BasicText(
                        heading,
                        style = ui(11, FontWeight.Bold, C.Muted, tracking = TextUnit(0.12f, TextUnitType.Em)),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
                list.forEach { e -> item { EngineRow(e, e.id == current) { onSelect(e.id) } } }
            }
            item {
                BasicText(
                    "Apps that listen inside Stack put the words on the note as you speak, if the app sends them as it goes; otherwise they appear when you stop. The phone’s default is set in Android’s settings, under Voice input.",
                    style = ui(13, color = C.Muted, lineHeight = 1.45f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        Pill(onClick = onClose, filled = true, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp)) {
            PillLabel("Done", C.Desk)
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun EngineRow(e: VoiceEngine, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 72.dp)
            .clip(shape)
            .background(if (selected) C.Raised else C.Tray)
            .border(if (selected) 2.dp else 1.dp, if (selected) C.Note else C.Line, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).rotate(if (e.kind == VoiceEngine.Kind.SCREEN) 1.5f else -1.5f).background(C.Note, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
            StrokeIcon(Paths.Mic, C.Ink, size = 22.dp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(e.label, style = ui(17, FontWeight.SemiBold, C.Text))
            e.detail?.let { BasicText(it, style = ui(13, color = C.Muted)) }
        }
        // A radio mark: a ring, filled when chosen.
        Box(
            Modifier.size(22.dp).border(2.dp, if (selected) C.Note else C.Outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(12.dp).background(C.Note, CircleShape))
        }
    }
}
