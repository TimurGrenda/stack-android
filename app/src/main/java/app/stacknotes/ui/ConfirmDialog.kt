package app.stacknotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** What a confirmation dialog is asking about. */
sealed interface Confirm {
    data class DeleteDone(val id: Long, val text: String) : Confirm
    data class ThrowEdit(val id: Long) : Confirm
    data object StartFresh : Confirm
    data object StopSync : Confirm
    data class UseFile(val uri: String, val name: String, val tasks: Int, val projects: Int) : Confirm
}

private val Scrim = Color(0x9E0A0C0B) // rgba(10,12,11,.62)
private val Body = Color(0xFFC3C8C0)
private val Danger = Color(0xFFFFB4A9)

/** The design's confirmation dialog: a card over a dark scrim, quiet "no", red "yes". */
@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    noText: String,
    yesText: String,
    onNo: () -> Unit,
    onYes: () -> Unit,
    onDismiss: () -> Unit = onNo,
) {
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Scrim)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
                .semantics { contentDescription = "Close dialog" },
        )
        Column(
            Modifier
                .padding(24.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth()
                .shadow(24.dp, RoundedCornerShape(28.dp))
                .background(C.Raised, RoundedCornerShape(28.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .semantics { paneTitle = title }
                .padding(start = 24.dp, end = 20.dp, top = 24.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(title, style = ui(20, FontWeight.SemiBold, C.Text, lineHeight = 1.25f))
            BasicText(body, style = ui(14, color = Body, lineHeight = 1.45f))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                DialogButton(noText, C.Text, FontWeight.SemiBold, onNo)
                DialogButton(yesText, Danger, FontWeight.Bold, onYes)
            }
        }
    }
}

@Composable
private fun DialogButton(text: String, color: Color, weight: FontWeight, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { BasicText(text, style = ui(14, weight, color)) }
}
