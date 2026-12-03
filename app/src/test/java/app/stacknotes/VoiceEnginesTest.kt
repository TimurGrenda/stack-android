package app.stacknotes

import android.content.ComponentName
import android.content.Context
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ServiceInfo
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import androidx.test.core.app.ApplicationProvider
import app.stacknotes.ui.VoiceEngine
import app.stacknotes.ui.VoiceEngines
import app.stacknotes.ui.voiceErrorMessage
import android.speech.SpeechRecognizer
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Finding the speech-to-text apps on the phone, the way the Voice input screen lists them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class VoiceEnginesTest {
    private val ctx = ApplicationProvider.getApplicationContext<Context>()
    private val pm = shadowOf(ctx.packageManager)

    private fun app(pkg: String, label: String) = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label; name = label }

    @Test fun listsRecognitionServicesAndListeningScreens() {
        val marmalade = app("app.marmalade.stt", "Marmalade STT")
        val service = ServiceInfo().apply { exported = true; packageName = marmalade.packageName; name = "app.marmalade.stt.RecognitionService"; applicationInfo = marmalade; nonLocalizedLabel = "Marmalade STT" }
        pm.addOrUpdateService(service)
        pm.addIntentFilterForService(ComponentName(service.packageName, service.name), IntentFilter(RecognitionService.SERVICE_INTERFACE))
        val screen = ActivityInfo().apply { exported = true; packageName = marmalade.packageName; name = "app.marmalade.stt.SpeakNow"; applicationInfo = marmalade; nonLocalizedLabel = "Speak now" }
        pm.addOrUpdateActivity(screen)
        pm.addIntentFilterForActivity(ComponentName(screen.packageName, screen.name), IntentFilter(RecognizerIntent.ACTION_RECOGNIZE_SPEECH))

        val engines = VoiceEngines.list(ctx)
        assertEquals(listOf(VoiceEngine.Kind.DEFAULT, VoiceEngine.Kind.IN_APP, VoiceEngine.Kind.SCREEN), engines.map { it.kind })
        assertEquals(listOf("Phone’s default", "Marmalade STT", "Speak now"), engines.map { it.label })
        assertEquals(ComponentName(service.packageName, service.name), VoiceEngines.inAppService(engines[1].id))
        assertEquals(ComponentName(screen.packageName, screen.name), VoiceEngines.screen(engines[2].id))
        assertEquals(null, VoiceEngines.inAppService(VoiceEngines.DEFAULT))
    }

    @Test fun withNothingInstalledOnlyTheDefault() {
        assertEquals(listOf(VoiceEngines.DEFAULT), VoiceEngines.list(ctx).map { it.id })
    }

    @Test fun leavesOutServicesStackCantReach() {
        val locked = app("app.locked", "Locked")
        val service = ServiceInfo().apply {
            exported = true; permission = "app.locked.permission.BIND_SPEECH"
            packageName = locked.packageName; name = "app.locked.Speech"; applicationInfo = locked; nonLocalizedLabel = "Locked"
        }
        pm.addOrUpdateService(service)
        pm.addIntentFilterForService(ComponentName(service.packageName, service.name), IntentFilter(RecognitionService.SERVICE_INTERFACE))
        val hidden = app("app.hidden", "Hidden")
        val inner = ServiceInfo().apply { exported = false; packageName = hidden.packageName; name = "app.hidden.Speech"; applicationInfo = hidden; nonLocalizedLabel = "Hidden" }
        pm.addOrUpdateService(inner)
        pm.addIntentFilterForService(ComponentName(inner.packageName, inner.name), IntentFilter(RecognitionService.SERVICE_INTERFACE))

        assertEquals(listOf(VoiceEngines.DEFAULT), VoiceEngines.list(ctx).map { it.id })
    }

    @Test fun anAppThatFailsToStartSaysSo() {
        // ERROR_CLIENT used to be taken for "cancelled", so a failing app left the mic dark without a word.
        val msg = voiceErrorMessage(SpeechRecognizer.ERROR_CLIENT, "Claude", stopping = false)
        assertTrue(msg!!, msg.startsWith("Claude didn’t start listening"))
        assertNull(voiceErrorMessage(SpeechRecognizer.ERROR_CLIENT, "Claude", stopping = true))
        assertTrue(voiceErrorMessage(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, "Claude", false)!!.startsWith("Claude can’t use the microphone"))
    }
}
