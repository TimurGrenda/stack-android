package app.stacknotes

import android.graphics.Point
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.services.storage.TestStorage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import app.stacknotes.data.StackRepository
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How smooth crumpling and throwing the top note is, frame by frame, from Android's own frame
 * metrics while a real finger drags the note.
 *
 * It checks the work the app does on the main thread each frame (input, animation, layout and
 * recording the drawing), which is what makes a drag lag behind the finger. The GPU's part isn't
 * checked: the CI emulator draws in software, so its GPU times say nothing about a phone.
 * Every frame's numbers are saved as frame-times-*.txt next to the screenshots.
 */
@RunWith(AndroidJUnit4::class)
class FrameRateTest {
    private val h = DeviceHelpers()
    private val device = h.device
    private val repo = StackRepository.get(h.context)
    private var scenario: ActivityScenario<MainActivity>? = null
    private val thread = HandlerThread("frame-metrics").apply { start() }

    @Before fun launch() {
        h.dismissSystemDialogs()
        repo.restoreSamples()
        scenario = ActivityScenario.launch(MainActivity::class.java)
        assertNotNull(device.wait(Until.findObject(By.descStartsWith("Top task: Buy wall anchors")), 8000))
        Thread.sleep(1500) // let start-up work settle before measuring
    }

    @After fun close() {
        scenario?.close()
        thread.quitSafely()
    }

    /** One frame: when it was due, and how long the main thread and the whole frame took (ms). */
    private class Frame(val vsync: Long, val main: Double, val sync: Double, val total: Double)

    /** Records every frame drawn while [block] runs. */
    private fun measure(block: () -> Unit): List<Frame> {
        val frames = mutableListOf<Frame>()
        val listener = Window.OnFrameMetricsAvailableListener { _, m, _ ->
            fun ms(id: Int) = m.getMetric(id) / 1_000_000.0
            if (m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@OnFrameMetricsAvailableListener
            val main = ms(FrameMetrics.INPUT_HANDLING_DURATION) + ms(FrameMetrics.ANIMATION_DURATION) +
                ms(FrameMetrics.LAYOUT_MEASURE_DURATION) + ms(FrameMetrics.DRAW_DURATION)
            synchronized(frames) {
                frames += Frame(m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP), main, ms(FrameMetrics.SYNC_DURATION), ms(FrameMetrics.TOTAL_DURATION))
            }
        }
        var window: Window? = null
        scenario!!.onActivity { window = it.window; it.window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper)) }
        try {
            block()
            Thread.sleep(500) // metrics arrive a frame or two late
        } finally {
            scenario!!.onActivity { window?.removeOnFrameMetricsAvailableListener(listener) }
        }
        return synchronized(frames) { frames.sortedBy { it.vsync } }
    }

    private fun percentile(values: List<Double>, p: Double): Double {
        val s = values.sorted()
        return s[((s.size - 1) * p).toInt()]
    }

    /** Saves the frames and checks them; [seconds] is how long the movement lasted. */
    private fun check(name: String, frames: List<Frame>, seconds: Double) {
        val main = frames.map { it.main }
        val fps = frames.size / seconds
        val p50 = percentile(main, 0.5)
        val p90 = percentile(main, 0.9)
        val p99 = percentile(main, 0.99)
        val summary = "%s: %d frames in %.1f s (%.0f fps); main thread per frame p50 %.2f ms, p90 %.2f ms, p99 %.2f ms; whole frame p90 %.2f ms"
            .format(name, frames.size, seconds, fps, p50, p90, p99, percentile(frames.map { it.total }, 0.9))
        println(summary)
        TestStorage().openOutputFile("frame-times-$name.txt").bufferedWriter().use { out ->
            out.appendLine(summary)
            out.appendLine("vsync_ns\tmain_ms\tsync_ms\ttotal_ms")
            frames.forEach { out.appendLine("%d\t%.3f\t%.3f\t%.3f".format(it.vsync, it.main, it.sync, it.total)) }
        }
        // The screen kept drawing new frames through the whole movement...
        assertTrue("$summary\nToo few frames: the animation stalled", fps >= 30)
        // ...and the main thread's share of a frame left plenty of a 60 Hz frame (16.7 ms) for the rest.
        assertTrue("$summary\nMain thread too slow per frame (p90)", p90 <= 8.0)
        assertTrue("$summary\nMain thread too slow per frame (p99)", p99 <= 16.0)
    }

    @Test fun draggingAndCrumplingStaysSmooth() {
        val note = device.findObject(By.descStartsWith("Top task: Buy wall anchors")).visibleBounds
        val from = Point(note.centerX(), note.centerY())
        val far = Point(note.centerX() - note.width() * 3 / 4, note.centerY() - note.height() * 3 / 4)
        val steps = 300 // UiAutomator moves the finger every 5 ms: 1.5 s out, 1.5 s back
        val frames = measure {
            // Out until it's balled up, then back so it smooths out again, all in one touch.
            device.swipe(arrayOf(from, far, from), steps)
        }
        check("drag", frames, steps * 2 * 0.005)
        assertTrue("the note should still be on top", repo.state.value.tasks.first().text == "Buy wall anchors")
    }

    @Test fun throwingStaysSmooth() {
        val note = device.findObject(By.descStartsWith("Top task: Buy wall anchors")).visibleBounds
        val from = Point(note.centerX(), note.centerY())
        val far = Point(note.centerX() + note.width() * 3 / 4, note.centerY() + note.height() / 3)
        val start = System.nanoTime()
        val frames = measure {
            device.swipe(arrayOf(from, far), 120) // 0.6 s pull, then let go: it flies off
            Thread.sleep(900)
        }
        val seconds = (System.nanoTime() - start) / 1e9 - 0.5
        // Only the frames while something moved: pull plus flight, about 1.1 s.
        val moving = frames.filter { it.vsync - frames.first().vsync <= 1_100_000_000L }
        check("throw", moving, minOf(seconds, 1.1))
        assertTrue("the note should be done", repo.state.value.doneTasks.first().text == "Buy wall anchors")
    }
}
