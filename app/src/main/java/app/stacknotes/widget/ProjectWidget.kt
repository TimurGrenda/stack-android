package app.stacknotes.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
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
import app.stacknotes.MainActivity
import app.stacknotes.data.StackRepository

private val BoxBrown = Color(0xFFB48A5E)
private val BoxWell = Color(0xFF3A2A1A)
private val BoxInk = Color(0xFF2E2010)
private val BoxEmpty = Color(0xFFCDBFA8)

/** 2×2: the cardboard box with only the top project showing. Tapping opens the project box. */
class ProjectWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = StackRepository.get(context)
        provideContent {
            val state by repo.state.collectAsState()
            val size = LocalSize.current
            val projects = state.projects
            val top = projects.firstOrNull()?.text
            val more = if (projects.size > 1) "${projects.size - 1} more" else ""
            val innerW = size.width.value - 24f
            val textW = innerW - 16f - 20f
            val textH = (size.height.value - 78f).coerceAtLeast(22f)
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
                    WidgetLabel("PROJECT", WidgetText.Face.INTER_BOLD, 10f, BoxInk, innerW / 2, letterSpacingEm = 0.12f)
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetLabel(more, WidgetText.Face.INTER_SEMIBOLD, 10f, BoxInk, innerW / 2)
                }
                Spacer(GlanceModifier.height(8.dp))
                Box(GlanceModifier.defaultWeight().fillMaxWidth().cornerRadius(4.dp).background(BoxWell).padding(8.dp)) {
                    if (top != null) {
                        Box(
                            GlanceModifier.fillMaxSize().cornerRadius(2.dp).background(NoteYellow).padding(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            WidgetLabel(top, WidgetText.Face.HAND, 20f, NoteInk, textW, textH, lineHeightSp = 22f)
                        }
                    } else {
                        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            WidgetLabel("Box is empty", WidgetText.Face.HAND, 17f, BoxEmpty, innerW - 16f)
                        }
                    }
                }
            }
        }
    }
}
