package app.stacknotes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import app.stacknotes.MainActivity
import app.stacknotes.R
import app.stacknotes.data.StackRepository

internal val NoteYellow = Color(0xFFF7E27A)
internal val NoteInk = Color(0xFF2B2618)
internal val NoteInkSoft = Color(0xFF5C5230)

/** Text drawn with the app's fonts (see [WidgetText]), shown at its exact size. */
@Composable
internal fun WidgetLabel(
    text: String,
    face: WidgetText.Face,
    sizeSp: Float,
    color: Color,
    maxWidthDp: Float,
    maxHeightDp: Float = Float.MAX_VALUE,
    lineHeightSp: Float = sizeSp * 1.12f,
    letterSpacingEm: Float = 0f,
    fadeOverflow: Boolean = false,
    modifier: GlanceModifier = GlanceModifier,
) {
    if (text.isEmpty()) return
    val r = WidgetText.render(LocalContext.current, text, face, sizeSp, color.toArgb(), maxWidthDp, maxHeightDp, lineHeightSp, letterSpacingEm, fadeOverflow)
    Image(
        provider = ImageProvider(r.bitmap),
        contentDescription = text,
        contentScale = ContentScale.Fit,
        modifier = modifier.width(r.widthDp.dp).height(r.heightDp.dp),
    )
}

/** 2×2: the top task, a pad to write a new one, and a Done button. */
class TaskWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = StackRepository.get(context)
        provideContent {
            val state by repo.state.collectAsState()
            Content(context, state.tasks.map { it.text })
        }
    }

    @Composable
    private fun Content(context: Context, tasks: List<String>) {
        val size = LocalSize.current
        val empty = tasks.isEmpty()
        val under = when {
            empty -> ""
            tasks.size == 1 -> "last one"
            else -> "${tasks.size - 1} under"
        }
        val innerW = size.width.value - 26f
        val textH = (size.height.value - 86f).coerceAtLeast(26f)
        Column(
            GlanceModifier
                .fillMaxSize()
                .cornerRadius(20.dp)
                .background(NoteYellow)
                .padding(start = 14.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
        ) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                WidgetLabel("TASK", WidgetText.Face.INTER_BOLD, 10f, NoteInkSoft, innerW / 2, letterSpacingEm = 0.12f)
                Spacer(GlanceModifier.defaultWeight())
                WidgetLabel(under, WidgetText.Face.INTER_SEMIBOLD, 10f, NoteInkSoft, innerW / 2)
            }
            Box(
                GlanceModifier
                    .defaultWeight()
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clickable(actionStartActivity(MainActivity.intent(context, MainActivity.START_DESK))),
            ) {
                WidgetLabel(
                    if (empty) "All clear" else tasks.first(),
                    WidgetText.Face.HAND, 23f, NoteInk, innerW, textH, lineHeightSp = 25f,
                )
            }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    GlanceModifier
                        .size(44.dp)
                        .cornerRadius(22.dp)
                        .clickable(actionStartActivity(MainActivity.intent(context, MainActivity.START_WRITE)))
                        .semantics { contentDescription = "Write a new task" },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(ImageProvider(R.drawable.widget_plus), contentDescription = null, modifier = GlanceModifier.size(22.dp))
                }
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    GlanceModifier
                        .size(44.dp)
                        .cornerRadius(22.dp)
                        .background(if (empty) NoteInk.copy(alpha = 0.35f) else NoteInk)
                        .then(if (empty) GlanceModifier else GlanceModifier.clickable(actionRunCallback<DoneAction>()))
                        .semantics { contentDescription = if (empty) "No task to finish" else "Mark “${tasks.first()}” done" },
                    contentAlignment = Alignment.Center,
                ) {
                    Image(ImageProvider(R.drawable.widget_check), contentDescription = null, modifier = GlanceModifier.size(20.dp))
                }
            }
        }
    }
}
