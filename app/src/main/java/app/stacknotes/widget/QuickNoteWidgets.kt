package app.stacknotes.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import app.stacknotes.MainActivity
import app.stacknotes.R

/**
 * 1×1: a small tilted sticky that opens a new note. The sticky is a drawable (it doesn't change
 * with the stack), so the launcher can also show it in the widget picker.
 */
abstract class QuickNoteWidget(
    private val art: Int,
    private val start: String,
    private val label: String,
) : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { Content(context) }
    }

    @Composable
    private fun Content(context: Context) {
        Box(
            GlanceModifier
                .fillMaxSize()
                .clickable(actionStartActivity(MainActivity.intent(context, start)))
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Image(ImageProvider(art), contentDescription = null, contentScale = ContentScale.Fit, modifier = GlanceModifier.fillMaxSize())
        }
    }
}

/** The plus: opens the write screen with the keyboard up. */
class WriteNoteWidget : QuickNoteWidget(R.drawable.quick_note_write, MainActivity.START_WRITE, "Stack: write a new note")

/** The mic with a plus: opens the write screen and starts listening straight away. */
class DictateNoteWidget : QuickNoteWidget(R.drawable.quick_note_dictate, MainActivity.START_DICTATE, "Stack: dictate a new note")

class WriteNoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WriteNoteWidget()
}

class DictateNoteWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DictateNoteWidget()
}
