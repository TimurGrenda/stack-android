package app.stacknotes.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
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
}

/** Joins dictated words onto what the note already says, within the note's length. */
fun dictatedNote(before: String, words: String, max: Int): String {
    val w = words.trim()
    if (w.isEmpty()) return before
    val joined = if (before.isBlank()) w.replaceFirstChar { it.uppercaseChar() } else before.trimEnd() + " " + w
    return joined.replace('\n', ' ').take(max)
}

/**
 * Dictation through the phone's speech recogniser, with the words appearing on the note as they're
 * heard. Asks for the microphone the first time. Phones without an in-app recogniser fall back to
 * their voice-typing screen, if they have one.
 */
@Composable
fun rememberVoiceInput(): VoiceInput {
    val context = LocalContext.current
    val voice = remember { SpeechVoiceInput(context.applicationContext) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { voice.onPermission(it) }
    val fallback = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        voice.onFallback(if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null)
    }
    voice.askPermission = { runCatching { permission.launch(Manifest.permission.RECORD_AUDIO) }.onFailure { voice.unavailable() } }
    voice.openFallback = { runCatching { fallback.launch(it) }.onFailure { voice.unavailable() } }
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

    var askPermission: () -> Unit = {}
    var openFallback: (Intent) -> Unit = {}
    private var recognizer: SpeechRecognizer? = null
    private var pending: ((String) -> Unit)? = null

    private fun recognizeIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Say the note")

    override fun start(onWords: (String) -> Unit) {
        if (listening) { stop(); return }
        message = null
        pending = onWords
        val inApp = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
        when {
            inApp && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> listen()
            inApp -> askPermission()
            recognizeIntent().resolveActivity(context.packageManager) != null -> openFallback(recognizeIntent())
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

    fun onFallback(words: String?) {
        val onWords = pending ?: return
        pending = null
        if (words.isNullOrBlank()) message = "Didn’t catch that. Tap the mic to try again." else onWords(words)
    }

    private fun listen() {
        val onWords = pending ?: return
        val r = recognizer ?: runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()?.also { recognizer = it }
        if (r == null) { unavailable(); return }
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
                done()
                message = when (error) {
                    // Cancelled by us (Stop, or the note was closed): nothing to say.
                    SpeechRecognizer.ERROR_CLIENT -> null
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Didn’t catch that. Tap the mic to try again."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Stack can’t use the microphone, so type the note instead."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        "Voice typing needs a connection right now. Type the note, or try again."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice typing is busy. Try again in a moment."
                    else -> "Voice typing stopped. Tap the mic to try again."
                }
            }
        })
        listening = true
        level = 0f
        runCatching { r.startListening(recognizeIntent()) }.onFailure { done(); unavailable() }
    }

    private fun words(b: Bundle?): String? =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }

    private fun done() { listening = false; level = 0f; pending = null }

    /** Stop listening and keep what was heard; the last words still arrive. */
    override fun stop() { recognizer?.stopListening() }

    override fun cancel() {
        if (listening) recognizer?.cancel()
        done()
        message = null
    }

    fun release() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        done()
    }
}
