package app.stacknotes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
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
private val BoxRim = Color(0xFFA57C51)
private val BoxWell = Color(0xFF3A2A1A)
private val BoxInk = Color(0xFF2E2010)
private val BoxEmpty = Color(0xFFCDBFA8)

/**
 * 2×1: the cardboard box with only the top project showing, on one line that fades out when it is
 * too long. Resized taller, the note gets room to wrap. Tapping opens the project box.
 */
class ProjectWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = StackRepository.get(context)
        provideContent {
            val state by repo.state.collectAsState()
            val projects = state.projects
            Content(
                context = context,
                size = LocalSize.current,
                top = projects.firstOrNull()?.text,
                more = if (projects.size > 1) "${projects.size - 1} more" else "",
            )
        }
    }

    @Composable
    private fun Content(context: Context, size: DpSize, top: String?, more: String) {
        val tall = size.height.value >= 110f
        // The 3dp rim (the design's inset shadow) is the outer box's colour showing round the inner one.
        Box(
            GlanceModifier
                .fillMaxSize()
                .cornerRadius(18.dp)
                .background(BoxRim)
                .padding(3.dp)
                .clickable(actionStartActivity(MainActivity.intent(context, MainActivity.START_PROJECTS)))
                .semantics {
                    contentDescription = if (top != null) "Stack: current project, $top. Opens the project box." else "Project box is empty"
                },
        ) {
            Column(
                GlanceModifier.fillMaxSize().cornerRadius(15.dp).background(BoxBrown)
                    .padding(start = 5.dp, end = 5.dp, top = 4.dp, bottom = 5.dp),
            ) {
                val innerW = size.width.value - 6f - 10f
                Row(GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    WidgetLabel("PROJECT", WidgetText.Face.INTER_BOLD, 9f, BoxInk, innerW / 2, lineHeightSp = 12f, letterSpacingEm = 0.12f)
                    Spacer(GlanceModifier.defaultWeight())
                    WidgetLabel(more, WidgetText.Face.INTER_SEMIBOLD, 9f, BoxInk, innerW / 2, lineHeightSp = 12f, letterSpacingEm = 0.02f)
                }
                Spacer(GlanceModifier.height(4.dp))
                Box(GlanceModifier.defaultWeight().fillMaxWidth().cornerRadius(8.dp).background(BoxWell).padding(5.dp)) {
                    if (top != null) {
                        Box(
                            GlanceModifier.fillMaxSize().cornerRadius(4.dp).background(NoteYellow)
                                .padding(horizontal = 10.dp, vertical = if (tall) 8.dp else 0.dp),
                            contentAlignment = if (tall) Alignment.TopStart else Alignment.CenterStart,
                        ) {
                            val textW = innerW - 10f - 20f
                            if (tall) {
                                val textH = size.height.value - 6f - 9f - 12f - 4f - 10f - 16f
                                WidgetLabel(top, WidgetText.Face.HAND, 20f, NoteInk, textW, textH, lineHeightSp = 22f)
                            } else {
                                WidgetLabel(top, WidgetText.Face.HAND, 18f, NoteInk, textW, lineHeightSp = 18f * 1.3f, fadeOverflow = true)
                            }
                        }
                    } else {
                        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            WidgetLabel("Box is empty", WidgetText.Face.HAND, 15f, BoxEmpty, innerW - 10f)
                        }
                    }
                }
            }
        }
    }
}
