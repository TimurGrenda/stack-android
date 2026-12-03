package app.stacknotes.ui

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit

/** Saying a note instead of typing it. The write screen shows [listening] and [message]. */
interface VoiceInput {
    val listening: Boolean
    /** How loud the voice is, 0..1, for the mic's ring. */
    val level: Float
    /** Why dictation stopped or couldn't start, in words for the person; null when all is well. */
    val message: String?
    /** Start listening; [onWords] gets everything heard so far, each time more is heard. */
    fun start(onWords: (String) -> Unit)
    fun stop()
    fun cancel()

    /** The [VoiceEngine.id] dictation uses; [VoiceEngines.DEFAULT] for the phone's voice input setting. */
    val engine: String
    /** The speech-to-text apps on this phone, the phone's default first. */
    fun engines(): List<VoiceEngine>
    fun chooseEngine(id: String)
}

/** A speech-to-text app Stack can dictate with. */
data class VoiceEngine(
    val id: String,
    val label: String,
    val kind: Kind,
    /** For the phone's default: which app that is now, when Android says. */
    val detail: String? = null,
) {
    enum class Kind {
        /** Android's voice input setting. */
        DEFAULT,
        /** A recognition service: listens while Stack stays on screen. */
        IN_APP,
        /** Opens the app's own listening screen, then hands the words back. */
        SCREEN,
    }
}

/** Finds the speech-to-text apps installed, and turns a saved choice back into one of them. */
object VoiceEngines {
    const val DEFAULT = "default"
    private const val IN_APP = "service:"
    private const val SCREEN = "screen:"

    fun list(context: Context): List<VoiceEngine> {
        val pm = context.packageManager
        val own = context.packageName
        val inApp = pm.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            .mapNotNull { it.serviceInfo }
            .filter { it.packageName != own && it.exported && mayUse(context, it.permission) }
            .map { VoiceEngine(IN_APP + ComponentName(it.packageName, it.name).flattenToString(), it.loadLabel(pm).toString(), VoiceEngine.Kind.IN_APP) }
        val screens = pm.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0)
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != own && it.exported && mayUse(context, it.permission) }
            .map { VoiceEngine(SCREEN + ComponentName(it.packageName, it.name).flattenToString(), it.loadLabel(pm).toString(), VoiceEngine.Kind.SCREEN) }
        val now = defaultService(context)?.let { cn -> inApp.firstOrNull { it.id == IN_APP + cn.flattenToString() }?.label }
        val default = VoiceEngine(DEFAULT, "Phone’s default", VoiceEngine.Kind.DEFAULT, now?.let { "Now $it" })
        return listOf(default) + inApp.sortedBy { it.label.lowercase() } + screens.sortedBy { it.label.lowercase() }
    }

    /** An app can lock its service to callers holding a permission; Stack can't reach those. */
    private fun mayUse(context: Context, permission: String?) =
        permission == null || context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    /** The name of the app [id] dictates with, for messages; null for the phone's default. */
    fun label(context: Context, id: String): String? = runCatching {
        val pm = context.packageManager
        inAppService(id)?.let { return@runCatching pm.getServiceInfo(it, 0).loadLabel(pm).toString() }
        screen(id)?.let { pm.getActivityInfo(it, 0).loadLabel(pm).toString() }
    }.getOrNull()

    /** The recognition service set in Android's voice input setting, if the phone lets apps read it. */
    private fun defaultService(context: Context): ComponentName? = runCatching {
        Settings.Secure.getString(context.contentResolver, "voice_recognition_service")?.let(ComponentName::unflattenFromString)
    }.getOrNull()

    fun inAppService(id: String): ComponentName? =
        if (id.startsWith(IN_APP)) ComponentName.unflattenFromString(id.removePrefix(IN_APP)) else null

    fun screen(id: String): ComponentName? =
        if (id.startsWith(SCREEN)) ComponentName.unflattenFromString(id.removePrefix(SCREEN)) else null
}

/**
 * What to tell the person when a recogniser reports [error]. [app] is the chosen app's name (null
 * for the phone's default); [stopping] is true once the person pressed Stop. Null means say nothing.
 */
fun voiceErrorMessage(error: Int, app: String?, stopping: Boolean): String? {
    val who = app ?: "Voice typing"
    return when (error) {
        // Some recognisers answer Stop this way when nothing was said.
        SpeechRecognizer.ERROR_CLIENT -> if (stopping) null
            else "$who didn’t start listening (error $error). Pick another app in Voice input, or type the note."
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn’t catch that. Tap the mic to try again."
        // Stack's own permission is checked before listening, so it's the other app that lacks it.
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
            if (app == null) "Stack can’t use the microphone, so type the note instead."
            else "$app can’t use the microphone. Allow it for $app in the phone’s settings, or pick another app in Voice input."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
            "$who needs a connection right now. Type the note, try again, or pick an on-device app in Voice input."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "$who is busy. Try again in a moment."
        10 /* ERROR_TOO_MANY_REQUESTS */ -> "$who is getting too many requests. Try again in a moment."
        11 /* ERROR_SERVER_DISCONNECTED */ -> "$who closed the connection (error $error). Tap the mic to try again, or pick another app in Voice input."
        12, 13 /* ERROR_LANGUAGE_NOT_SUPPORTED, ERROR_LANGUAGE_UNAVAILABLE */ -> "$who can’t listen in this phone’s language. Pick another app in Voice input."
        else -> "$who stopped (error $error). Tap the mic to try again."
    }
}

/** Joins dictated words onto what the note already says. */
fun dictatedNote(before: String, words: String): String {
    val w = words.trim()
    if (w.isEmpty()) return before
    val joined = if (before.isBlank()) w.replaceFirstChar { it.uppercaseChar() } else before.trimEnd() + " " + w
    return joined.replace('\n', ' ')
}

/**
 * Dictation through the speech-to-text app chosen in Voice input (the phone's default unless
 * changed). An in-app recogniser puts the words on the note as they're heard; it asks for the
 * microphone the first time. A listening-screen app opens on top and hands back what it heard.
 */
@Composable
fun rememberVoiceInput(): VoiceInput {
    val context = LocalContext.current
    val voice = remember { SpeechVoiceInput(context.applicationContext) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { voice.onPermission(it) }
    val screen = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        voice.onScreen(if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null)
    }
    voice.askPermission = { runCatching { permission.launch(Manifest.permission.RECORD_AUDIO) }.onFailure { voice.unavailable() } }
    voice.openScreen = { runCatching { screen.launch(it) }.onFailure { voice.unavailable() } }
    DisposableEffect(voice) { onDispose { voice.release() } }
    return voice
}

private class SpeechVoiceInput(private val context: Context) : VoiceInput {
    override var listening by mutableStateOf(false)
        private set
    override var level by mutableFloatStateOf(0f)
        private set
    override var message by mutableStateOf<String?>(null)
        private set

    private val prefs = context.getSharedPreferences("voice", Context.MODE_PRIVATE)
    override var engine by mutableStateOf(prefs.getString("engine", null) ?: VoiceEngines.DEFAULT)
        private set

    override fun engines() = VoiceEngines.list(context)

    override fun chooseEngine(id: String) {
        cancel()
        engine = id
        prefs.edit { putString("engine", id) }
    }

    var askPermission: () -> Unit = {}
    var openScreen: (Intent) -> Unit = {}
    private var recognizer: SpeechRecognizer? = null
    /** The service [recognizer] talks to; null for the phone's default. */
    private var recognizerFor: ComponentName? = null
    private var pending: ((String) -> Unit)? = null
    private var pendingService: ComponentName? = null
    /** The person pressed Stop on this listen. */
    private var stopping = false

    private fun recognizeIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say the note")

    private fun installed(service: ComponentName) =
        context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE).setComponent(service), 0).isNotEmpty()

    private fun installedScreen(activity: ComponentName) =
        recognizeIntent().setComponent(activity).resolveActivity(context.packageManager) != null

    override fun start(onWords: (String) -> Unit) {
        if (listening) { stop(); return }
        message = null
        pending = onWords
        // A chosen app that has since been uninstalled falls back to the phone's default.
        val screen = VoiceEngines.screen(engine)?.takeIf(::installedScreen)
        if (screen != null) { openScreen(recognizeIntent().setComponent(screen)); return }
        val service = VoiceEngines.inAppService(engine)?.takeIf(::installed)
        val inApp = service != null || runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        pendingService = service
        when {
            inApp && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
            inApp -> askPermission()
            recognizeIntent().resolveActivity(context.packageManager) != null -> openScreen(recognizeIntent())
            else -> unavailable()
        }
    }

    fun unavailable() {
        pending = null
        message = "Voice typing isn’t set up on this phone. Type the note instead."
    }

    fun onPermission(granted: Boolean) {
        if (granted) listen() else {
            pending = null
            message = "Stack can’t use the microphone, so type the note instead. You can allow it in the phone’s settings."
        }
    }

    fun onScreen(words: String?) {
        val onWords = pending ?: return
        pending = null
        if (words.isNullOrBlank()) message = "Didn’t catch that. Tap the mic to try again." else onWords(words)
    }

    private fun recognizerFor(service: ComponentName?): SpeechRecognizer? {
        recognizer?.let { if (recognizerFor == service) return it }
        runCatching { recognizer?.destroy() }
        recognizer = runCatching {
            if (service != null) SpeechRecognizer.createSpeechRecognizer(context, service) else SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()
        recognizerFor = service
        return recognizer
    }

    private fun listen() {
        val onWords = pending ?: return
        val r = recognizerFor(pendingService)
        if (r == null) { unavailable(); return }
        // pendingService is set only when the chosen engine is an in-app one.
        val app = pendingService?.let { VoiceEngines.label(context, engine) }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { level = 0f }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
            override fun onPartialResults(partialResults: Bundle?) { words(partialResults)?.let(onWords) }
            override fun onResults(results: Bundle?) {
                words(results)?.let(onWords)
                done()
            }
            override fun onError(error: Int) {
                // Already cancelled (the note was closed, or another app was picked): nothing to say.
                if (!listening) return
                val wasStopping = stopping
                done()
                message = voiceErrorMessage(error, app, wasStopping)
            }
        })
        listening = true
        stopping = false
        level = 0f
        runCatching { r.startListening(recognizeIntent()) }.onFailure { done(); unavailable() }
    }

    private fun words(b: Bundle?): String? =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private fun done() { listening = false; level = 0f; pending = null }

    /** Stop listening and keep what was heard; the last words still arrive. */
    override fun stop() { stopping = true; recognizer?.stopListening() }

    override fun cancel() {
        if (listening) recognizer?.cancel()
        done()
        message = null
    }

    fun release() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        recognizerFor = null
        done()
    }
}
