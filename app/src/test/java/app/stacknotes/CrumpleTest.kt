package app.stacknotes

import app.stacknotes.ui.CrumpleMesh
import app.stacknotes.ui.Creases
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

class CrumpleTest {
    @Test fun aNoteAlwaysGetsTheSameCreases() {
        assertArrayEquals(Creases(42).x, Creases(42).x, 0f)
        assertTrue(Creases(42).x.indices.any { Creases(42).x[it] != Creases(43).x[it] })
    }

    @Test fun flatAtZeroBalledUpAtOne() {
        val c = Creases(7)
        val x = FloatArray(c.count); val y = FloatArray(c.count); val z = FloatArray(c.count)
        c.crumpled(0f, x, y, z)
        for (k in 0 until c.count) {
            assertEquals(c.x[k] - 0.5f, x[k], 1e-5f)
            assertEquals(c.y[k] - 0.5f, y[k], 1e-5f)
        }
        c.crumpled(1f, x, y, z)
        val reach = (0 until c.count).maxOf { max(abs(x[it]), abs(y[it])) }
        assertTrue("a ball should be well under the sheet's size, reach $reach", reach < 0.4f)
    }

    /**
     * The main thread's share of crumpling, every frame of a drag: folding the mesh. It has to stay
     * a sliver of a 16 ms frame; anything heavier (like blurring a shadow on the CPU, which once
     * made the drag lag) belongs on the GPU. Measured on the JVM, generously: a phone is slower.
     */
    @Test fun foldingTheMeshFitsEasilyInAFrame() {
        val mesh = CrumpleMesh(Creases(11))
        repeat(300) { mesh.update((it % 100) / 100f, 870f, 870f) } // warm up the JIT
        val frames = 1000
        val start = System.nanoTime()
        repeat(frames) { mesh.update((it % 100) / 100f, 870f, 870f) }
        val ms = (System.nanoTime() - start) / 1e6 / frames
        println("folding the mesh: %.3f ms a frame".format(ms))
        assertTrue("folding the mesh takes %.3f ms a frame".format(ms), ms < 0.5)
    }
}
