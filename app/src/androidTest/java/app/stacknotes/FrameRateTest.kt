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
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How smooth crumpling and throwing the top note is, frame by frame, from Android's own frame
 * metrics while a real finger drags the note.
 *
 * Each run first measures an ordinary screen scrolling on the same device ([baseline]) and holds
 * the crumpling to that: frame rate, the main thread's work per frame (input, animation, layout,
 * recording the drawing: what makes a drag lag behind the finger) and the whole frame's cost.
 * On a device that can't scroll that list smoothly either (the CI emulator: software GPU, ~15 fps)
 * nothing can be told apart, so there the test only saves the numbers and is reported as skipped.
 * Run it on a phone to check smoothness:
 *   ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.stacknotes.FrameRateTest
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

    /** What a set of frames comes to. Frame rate is counted from the frames' own timestamps. */
    private class Stats(name: String, frames: List<Frame>) {
        val fps: Double
        val main90: Double
        val main99: Double
        val total90: Double
        val line: String

        init {
            check(frames.size >= 5) { "$name: only ${frames.size} frames drawn" }
            val span = (frames.last().vsync - frames.first().vsync) / 1e9
            fps = (frames.size - 1) / span
            fun pct(v: List<Double>, p: Double) = v.sorted()[((v.size - 1) * p).toInt()]
            val main = frames.map { it.main }
            main90 = pct(main, 0.9)
            main99 = pct(main, 0.99)
            total90 = pct(frames.map { it.total }, 0.9)
            line = "%s: %d frames in %.2f s = %.0f fps; main thread p50 %.2f / p90 %.2f / p99 %.2f ms; whole frame p90 %.2f ms"
                .format(name, frames.size, span, fps, pct(main, 0.5), main90, main99, total90)
        }
    }

    private fun save(name: String, stats: Stats, frames: List<Frame>) {
        println(stats.line)
        TestStorage().openOutputFile("frame-times-$name.txt").bufferedWriter().use { out ->
            out.appendLine(stats.line)
            out.appendLine("vsync_ns\tmain_ms\tsync_ms\ttotal_ms")
            frames.forEach { out.appendLine("%d\t%.3f\t%.3f\t%.3f".format(it.vsync, it.main, it.sync, it.total)) }
        }
    }

    /**
     * The yardstick: scrolling the "How it works" list, plain Compose with text and shadows. It says
     * how fast this device draws an ordinary screen, so the checks hold on a phone (about 60 fps
     * expected) and on a slow CI emulator alike.
     */
    private fun baseline(): Stats {
        device.findObject(By.desc("More options")).click()
        device.wait(Until.findObject(By.text("How it works")), 4000).click()
        val list = device.wait(Until.findObject(By.text("Handling the stack")), 4000).visibleBounds
        val w = device.displayWidth; val hgt = device.displayHeight
        val frames = measure {
            device.swipe(arrayOf(Point(w / 2, hgt * 3 / 4), Point(w / 2, maxOf(list.top, hgt / 5)), Point(w / 2, hgt * 3 / 4)), 300)
        }
        device.pressBack()
        assertNotNull(device.wait(Until.findObject(By.descStartsWith("Top task: Buy wall anchors")), 4000))
        Thread.sleep(1000)
        return Stats("baseline", frames).also { save("baseline", it, frames) }
    }

    /** Checks a crumpling animation's frames against the device's [base] line. */
    private fun check(name: String, frames: List<Frame>, base: Stats) {
        val s = Stats(name, frames)
        save(name, s, frames)
        val report = "${s.line}\n${base.line}"
        // A device that can't scroll a plain list smoothly can't tell a smooth animation from a
        // janky one: the CI emulator draws in software and scrolls at ~15 fps, with the main thread
        // stalling at random while the software GPU hogs the CPU. There the numbers are only saved.
        assumeTrue(
            "$report\nThis device can't draw an ordinary screen smoothly, so smoothness can't be measured here",
            base.fps >= 40 && base.main90 <= 12,
        )
        // Frames keep coming as fast as on an ordinary screen (a phone: 50+ fps)...
        assertTrue("$report\nFrame rate dropped", s.fps >= minOf(50.0, base.fps * 0.75))
        // ...the main thread leaves room in each frame, so the note keeps up with the finger...
        assertTrue("$report\nMain thread too slow per frame (p90)", s.main90 <= maxOf(8.0, base.main90 * 1.5 + 2))
        assertTrue("$report\nMain thread too slow per frame (p99)", s.main99 <= maxOf(16.0, base.main99 * 1.5 + 4))
        // ...and drawing a frame as a whole costs no more than about twice an ordinary one.
        assertTrue("$report\nFrames too slow to draw (p90)", s.total90 <= maxOf(20.0, base.total90 * 2 + 4))
    }

    @Test fun draggingAndCrumplingStaysSmooth() {
        val base = baseline()
        val note = device.findObject(By.descStartsWith("Top task: Buy wall anchors")).visibleBounds
        val from = Point(note.centerX(), note.centerY())
        val far = Point(note.centerX() - note.width() * 3 / 4, note.centerY() - note.height() * 3 / 4)
        val frames = measure {
            // Out until it's balled up, then back so it smooths out again, all in one touch.
            // UiAutomator moves the finger every 5 ms: about 1.5 s out and 1.5 s back.
            device.swipe(arrayOf(from, far, from), 300)
        }
        check("drag", frames, base)
        assertTrue("the note should still be on top", repo.state.value.tasks.first().text == "Buy wall anchors")
    }

    @Test fun throwingStaysSmooth() {
        val base = baseline()
        val note = device.findObject(By.descStartsWith("Top task: Buy wall anchors")).visibleBounds
        val from = Point(note.centerX(), note.centerY())
        val far = Point(note.centerX() + note.width() * 3 / 4, note.centerY() + note.height() / 3)
        val frames = measure {
            device.swipe(arrayOf(from, far), 120) // a 0.6 s pull, then let go: it flies off
            val end = System.currentTimeMillis() + 10_000
            while (repo.state.value.doneTasks.firstOrNull()?.text != "Buy wall anchors" && System.currentTimeMillis() < end) Thread.sleep(50)
        }
        // Up to the frame where the next note shows: pull and flight only.
        check("throw", frames.dropLast(2), base)
        assertTrue("the note should be done", repo.state.value.doneTasks.first().text == "Buy wall anchors")
    }
}
