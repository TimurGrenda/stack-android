package app.stacknotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import app.stacknotes.data.SyncStatus
import app.stacknotes.model.WhenLabel

private val Danger = Color(0xFFFFB4A9)
private val HandSoft = Color(0xFFD8D3C2)

private data class Tip(val title: String, val body: String, val tilt: Float)

private val Tips = listOf(
    Tip("MEGA", "Create the file in a folder on this phone, like Documents/Stack. Then add that folder to Sync in the MEGA app.", -2f),
    Tip("Dropbox", "Pick Dropbox in the file picker if it’s listed. Or keep the file in a phone folder that a Dropbox sync app keeps in step.", 1.5f),
    Tip("Your other devices", "On each one, tap Use an existing file and pick the same file. Then choose to combine its notes with that phone’s, or replace them.", -1f),
)

/** Keeping the notes in a file that a sync app carries to other devices. */
@Composable
fun SyncScreen(
    status: SyncStatus,
    notice: String?,
    now: () -> Long,
    onCreate: () -> Unit,
    onOpen: () -> Unit,
    onSyncNow: () -> Unit,
    onUnlink: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    BasicText("Sync file", style = hand(40, C.Note, lineHeight = 1f))
                    BasicText(
                        "Keep your notes in a file that MEGA, Dropbox or another sync app keeps in step across your devices. Every change is saved to the file, and changes from your other devices are picked up when you open Stack.",
                        style = ui(15, color = C.Muted, lineHeight = 1.45f),
                    )
                }
            }
            if (status.linked) item { LinkedFile(status, now, onSyncNow, onOpen, onUnlink) }
            if (notice != null) item {
                BasicText(
                    notice,
                    style = ui(14, FontWeight.Medium, Danger, lineHeight = 1.45f),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            item {
                BasicText(
                    "SETTING IT UP",
                    style = ui(11, FontWeight.Bold, C.Muted, tracking = TextUnit(0.12f, TextUnitType.Em)),
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            Tips.forEach { t ->
                item {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(C.Tray, RoundedCornerShape(12.dp))
                            .border(1.dp, C.Line, RoundedCornerShape(12.dp))
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(Modifier.size(44.dp).rotate(t.tilt).background(C.Note, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
                            StrokeIcon(Paths.Sync, C.Ink, size = 22.dp)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            BasicText(t.title, style = ui(17, FontWeight.SemiBold, C.Text))
                            BasicText(t.body, style = ui(14, color = C.Muted, lineHeight = 1.45f))
                        }
                    }
                }
            }
            item {
                BasicText(
                    "The file is plain JSON. If two devices change the same note before they sync, both changes are kept where they can be; otherwise the one in the file wins.",
                    style = ui(13, color = C.Muted, lineHeight = 1.45f),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (status.linked) {
                Pill(onClick = onClose, filled = true, modifier = Modifier.weight(1f)) { PillLabel("Done", C.Desk) }
            } else {
                Pill(onClick = onOpen, modifier = Modifier.weight(1f)) { PillLabel("Use an existing file", C.Text) }
                Pill(onClick = onCreate, filled = true, modifier = Modifier.weight(1f)) { PillLabel("Create a new file", C.Desk) }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

@Composable
private fun LinkedFile(status: SyncStatus, now: () -> Long, onSyncNow: () -> Unit, onChoose: () -> Unit, onUnlink: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(C.Raised, RoundedCornerShape(12.dp))
            .border(1.dp, C.Outline, RoundedCornerShape(12.dp))
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).rotate(-1.5f).background(C.Note, RoundedCornerShape(3.dp)), contentAlignment = Alignment.Center) {
                StrokeIcon(Paths.File, C.Ink, size = 22.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                BasicText(status.name, style = hand(24, C.Text, lineHeight = 1.1f))
                status.where?.let { BasicText(it, style = ui(13, color = C.Muted)) }
            }
        }
        val line = status.error ?: status.lastSync?.let { syncedLabel(now(), it) } ?: "Syncing…"
        BasicText(
            line,
            style = ui(14, FontWeight.Medium, if (status.error != null) Danger else HandSoft, lineHeight = 1.45f),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(onClick = onSyncNow, modifier = Modifier.weight(1f), height = 44.dp, gap = 6.dp) {
                StrokeIcon(Paths.Sync, C.Text, size = 16.dp)
                PillLabel("Sync now", C.Text)
            }
            Pill(onClick = onChoose, modifier = Modifier.weight(1f), height = 44.dp) { PillLabel("Choose another", C.Text) }
        }
        Box(
            Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onUnlink).padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) { BasicText("Stop syncing", style = ui(14, FontWeight.SemiBold, Danger)) }
    }
}

/** "Synced just now", "Synced 10 min ago", "Synced yesterday", "Synced Oct 12". */
fun syncedLabel(now: Long, then: Long): String {
    val l = WhenLabel.format(now, then)
    return "Synced " + if (l == "Just now" || l == "Yesterday") l.lowercase() else l
}
