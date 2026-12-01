package app.stacknotes.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import app.stacknotes.R
import kotlin.math.abs
import kotlin.random.Random

/** The rustle of a note being crumpled and the whoosh of it being thrown. Off in ⋮ → Paper sounds. */
interface PaperSounds {
    var enabled: Boolean
    /** The note is now crumpled this much (0..1): crinkles as it changes. */
    fun crumple(level: Float)
    /** The note was let go of: a last squeeze and a whoosh. */
    fun toss()
}

/** For previews and tests: never makes a sound. */
class SilentPaperSounds(enabled: Boolean = true) : PaperSounds {
    override var enabled by mutableStateOf(enabled)
    override fun crumple(level: Float) = Unit
    override fun toss() = Unit
}

@Composable
fun rememberPaperSounds(): PaperSounds {
    val context = LocalContext.current.applicationContext
    val sounds = remember { SoundPoolPaperSounds(context) }
    DisposableEffect(sounds) { onDispose { sounds.release() } }
    return sounds
}

private class SoundPoolPaperSounds(context: Context) : PaperSounds {
    private val prefs = context.getSharedPreferences("sound", Context.MODE_PRIVATE)
    private var on by mutableStateOf(prefs.getBoolean(KEY, true))
    override var enabled: Boolean
        get() = on
        set(value) { on = value; prefs.edit { putBoolean(KEY, value) } }

    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
    private val crinkles = listOf(R.raw.paper_crinkle_1, R.raw.paper_crinkle_2, R.raw.paper_crinkle_3, R.raw.paper_crinkle_4)
        .map { pool.load(context, it, 1) }
    private val tossSound = pool.load(context, R.raw.paper_toss, 1)

    private var heard = 0f
    private var heardAt = 0L
    private var lastCrinkle = -1

    /** Quiet when the phone is on silent or vibrate, like other app sounds. */
    private fun audible() = on && (audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL) == AudioManager.RINGER_MODE_NORMAL

    override fun crumple(level: Float) {
        val moved = abs(level - heard)
        if (level <= 0f) heard = 0f
        if (moved < STEP) return
        val now = SystemClock.uptimeMillis()
        if (now - heardAt < GAP_MS) return
        heard = level; heardAt = now
        if (!audible()) return
        var pick = Random.nextInt(crinkles.size)
        if (pick == lastCrinkle) pick = (pick + 1) % crinkles.size
        lastCrinkle = pick
        val volume = (0.3f + 0.7f * level).coerceIn(0f, 1f)
        pool.play(crinkles[pick], volume, volume, 1, 0, 0.9f + Random.nextFloat() * 0.25f)
    }

    override fun toss() {
        heard = 0f
        if (!audible()) return
        pool.play(tossSound, 1f, 1f, 2, 0, 0.95f + Random.nextFloat() * 0.1f)
    }

    fun release() = pool.release()

    private companion object {
        const val KEY = "paper"
        /** A crinkle for every tenth of the way to a ball, and no more than ~16 a second. */
        const val STEP = 0.1f
        const val GAP_MS = 60L
    }
}
