package app.stacknotes.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.stacknotes.MainActivity
import app.stacknotes.data.StackRepository

private val BoxBrown = Color(0xFFB48A5E)
private val BoxWell = Color(0xFF3A2A1A)
private val BoxInk = Color(0xFF2E2010)

/** 2×2: the cardboard box with only the top project showing. Tapping opens the project box. */
class ProjectWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = StackRepository.get(context)
        provideContent {
            val state by repo.state.collectAsState()
            val projects = state.projects
            val top = projects.firstOrNull()?.text
            val more = if (projects.size > 1) "${projects.size - 1} more" else ""
            Column(
                GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(20.dp)
                    .background(BoxBrown)
                    .padding(12.dp)
                    .clickable(actionStartActivity(MainActivity.intent(context, MainActivity.START_PROJECTS)))
                    .semantics {
                        contentDescription = if (top != null) "Current project, $top. Opens the project box." else "Project box is empty"
                    },
            ) {
                Row(GlanceModifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("PROJECT", style = TextStyle(color = ColorProvider(BoxInk), fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.defaultWeight())
                    Text(more, style = TextStyle(color = ColorProvider(BoxInk), fontSize = 10.sp, fontWeight = FontWeight.Medium))
                }
                Spacer(GlanceModifier.height(8.dp))
                Box(
                    GlanceModifier.defaultWeight().fillMaxWidth().cornerRadius(4.dp).background(BoxWell).padding(8.dp),
                ) {
                    if (top != null) {
                        Text(
                            top,
                            maxLines = 3,
                            style = TextStyle(color = ColorProvider(NoteInk), fontSize = 19.sp, fontFamily = Handwriting),
                            modifier = GlanceModifier.fillMaxSize().cornerRadius(2.dp).background(NoteYellow).padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    } else {
                        Text(
                            "Box is empty",
                            style = TextStyle(color = ColorProvider(Color(0xFFCDBFA8)), fontSize = 17.sp, fontFamily = Handwriting),
                            modifier = GlanceModifier.fillMaxSize().padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}
