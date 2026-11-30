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
        val service = ServiceInfo().apply { packageName = marmalade.packageName; name = "app.marmalade.stt.RecognitionService"; applicationInfo = marmalade; nonLocalizedLabel = "Marmalade STT" }
        pm.addOrUpdateService(service)
        pm.addIntentFilterForService(ComponentName(service.packageName, service.name), IntentFilter(RecognitionService.SERVICE_INTERFACE))
        val screen = ActivityInfo().apply { packageName = marmalade.packageName; name = "app.marmalade.stt.SpeakNow"; applicationInfo = marmalade; nonLocalizedLabel = "Speak now" }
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
}
