package app.stacknotes

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.stacknotes.data.StackRepository
import app.stacknotes.ui.Overlay
import app.stacknotes.ui.StackApp
import app.stacknotes.ui.Start
import app.stacknotes.ui.Tab

class MainActivity : ComponentActivity() {
    private var launch by mutableStateOf<Pair<Int, Start>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val repo = StackRepository.get(this)
        val start = startFrom(intent) ?: Start()
        setContent { StackApp(store = repo, start = start, launch = launch, sync = repo) }
    }

    override fun onStart() {
        super.onStart()
        // Pick up what other devices changed in the sync file while Stack was in the background.
        StackRepository.get(this).syncNow()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startFrom(intent)?.let { launch = ((launch?.first ?: 0) + 1) to it }
    }

    companion object {
        private const val EXTRA_START = "start"
        const val START_WRITE = "write"
        const val START_DICTATE = "dictate"
        const val START_PROJECTS = "projects"
        const val START_DESK = "desk"

        fun intent(context: Context, start: String) = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_START, start)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        private fun startFrom(intent: Intent?): Start? = when (intent?.getStringExtra(EXTRA_START)) {
            START_WRITE -> Start(Tab.DESK, Overlay.WRITE)
            START_DICTATE -> Start(Tab.DESK, Overlay.WRITE, dictate = true)
            START_PROJECTS -> Start(Tab.PROJECTS, null)
            START_DESK -> Start(Tab.DESK, null)
            else -> null
        }
    }
}
