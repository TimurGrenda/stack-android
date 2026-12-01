package app.stacknotes.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The folds one sheet of paper gets when it's crumpled: a jittered grid of points cut into
 * triangles, the flat facets between creases. Seeded by the note's id, so the creases a note
 * gets when it's balled up on the desk are the same ones it shows, smoothed out, on the done pile.
 *
 * Coordinates are fractions of the sheet: x and y in 0..1, the sheet's centre at (0.5, 0.5).
 */
@Stable
class Creases(seed: Long) {
    val grid = 7
    private val side = grid + 1
    val count = side * side
    val x = FloatArray(count)
    val y = FloatArray(count)
    /** How far each point rises or sinks when crumpled, -1..1. */
    val z = FloatArray(count)
    /** Which way each point gets pushed when the paper bunches up. */
    private val pushX = FloatArray(count)
    private val pushY = FloatArray(count)
    /** How much each point twists around the middle, -1..1. */
    private val twist = FloatArray(count)
    /** Three point indices per facet. */
    val tris: IntArray
    val facets: Int
    /** Each facet's winding when flat (+1 or -1), so its normal faces the viewer. */
    private val facing: FloatArray
    /** Inner creases: point a, point b, facet on one side, facet on the other, how deep it was pressed (0..1). */
    val creaseLines: List<IntArray>
    val creaseDepth: FloatArray
    /** Points around the edge, clockwise from the top-left corner, with a slight wobble for a worn edge. */
    val rim: List<Offset>

    init {
        val r = java.util.Random(seed * 0x5DEECE66DL + 0x2545F491L)
        fun rnd() = r.nextFloat() * 2f - 1f
        val jit = 0.36f / grid
        for (j in 0..grid) for (i in 0..grid) {
            val k = j * side + i
            val onX = i == 0 || i == grid
            val onY = j == 0 || j == grid
            // Edge points slide only along their edge, so the flat sheet stays square.
            x[k] = i.toFloat() / grid + if (onX) 0f else rnd() * jit
            y[k] = j.toFloat() / grid + if (onY) 0f else rnd() * jit
            z[k] = rnd()
            val a = r.nextFloat() * 6.2832f
            val m = 0.4f + 0.6f * r.nextFloat()
            pushX[k] = cos(a) * m
            pushY[k] = sin(a) * m
            twist[k] = rnd()
        }
        val t = ArrayList<Int>()
        for (j in 0 until grid) for (i in 0 until grid) {
            val a = j * side + i; val b = a + 1; val c = a + side; val d = c + 1
            if (r.nextBoolean()) t += listOf(a, b, d, a, d, c) else t += listOf(a, b, c, b, d, c)
        }
        tris = t.toIntArray()
        facets = tris.size / 3
        facing = FloatArray(facets) { f ->
            val a = tris[f * 3]; val b = tris[f * 3 + 1]; val c = tris[f * 3 + 2]
            val cross = (x[b] - x[a]) * (y[c] - y[a]) - (y[b] - y[a]) * (x[c] - x[a])
            if (cross >= 0f) 1f else -1f
        }
        val sides = HashMap<Long, IntArray>()
        for (f in 0 until facets) for (e in 0 until 3) {
            val p = tris[f * 3 + e]; val q = tris[f * 3 + (e + 1) % 3]
            val key = min(p, q).toLong() * 10_000 + max(p, q)
            val s = sides.getOrPut(key) { intArrayOf(min(p, q), max(p, q), f, -1) }
            if (s[2] != f) s[3] = f
        }
        creaseLines = sides.values.filter { it[3] >= 0 }.sortedBy { it[0] * 10_000 + it[1] }
        creaseDepth = FloatArray(creaseLines.size) { r.nextFloat() }
        val ring = ArrayList<Int>()
        for (i in 0 until grid) ring += i // top, left to right
        for (j in 0 until grid) ring += j * side + grid // right edge, downwards
        for (i in grid downTo 1) ring += grid * side + i // bottom, right to left
        for (j in grid downTo 1) ring += j * side // left edge, upwards
        rim = ring.map { k ->
            val corner = (x[k] == 0f || x[k] == 1f) && (y[k] == 0f || y[k] == 1f)
            val w = if (corner) 0f else rnd() * 0.006f
            // Nudge each edge point across its edge, a little out or in.
            if (y[k] == 0f || y[k] == 1f) Offset(x[k], y[k] + w) else Offset(x[k] + w, y[k])
        }
    }

    /**
     * Where each point sits when the sheet is crumpled by [c] (0 flat, 1 a tight ball), centred on 0.
     * Fills [outX], [outY] (fractions of the sheet's size) and [outZ] (height, same units).
     */
    fun crumpled(c: Float, outX: FloatArray, outY: FloatArray, outZ: FloatArray) {
        val e = ease(c)
        val shrink = shrinkAt(c)
        for (k in 0 until count) {
            val qx = x[k] - 0.5f
            val qy = y[k] - 0.5f
            // Square to round: the corners fold in first.
            val u = qx * 2f; val v = qy * 2f
            val dx = u * sqrt(max(0f, 1f - v * v / 2f)) / 2f
            val dy = v * sqrt(max(0f, 1f - u * u / 2f)) / 2f
            var bx = qx + (dx - qx) * e + pushX[k] * 0.8f / grid * e
            var by = qy + (dy - qy) * e + pushY[k] * 0.8f / grid * e
            val a = twist[k] * 0.55f * e
            val ca = cos(a); val sa = sin(a)
            val rx = bx * ca - by * sa
            by = bx * sa + by * ca
            bx = rx
            val r2 = min(1f, (dx * dx + dy * dy) * 4f)
            outX[k] = bx * shrink
            outY[k] = by * shrink
            // A dome (a ball is round) plus each fold's own rise or dip.
            outZ[k] = shrink * (e * 0.32f * sqrt(1f - r2) + z[k] * (0.012f + 0.06f * c + 0.09f * e))
        }
    }

    /**
     * How lit facet [f] is with its points at [px], [py], [pz]: 1 when it lies flat facing the viewer,
     * more when it tilts towards the light (top left), less when it tilts away or shows its back.
     */
    fun light(f: Int, px: FloatArray, py: FloatArray, pz: FloatArray): Float {
        val a = tris[f * 3]; val b = tris[f * 3 + 1]; val c = tris[f * 3 + 2]
        val e1x = px[b] - px[a]; val e1y = py[b] - py[a]; val e1z = pz[b] - pz[a]
        val e2x = px[c] - px[a]; val e2y = py[c] - py[a]; val e2z = pz[c] - pz[a]
        val s = facing[f]
        val nx = (e1y * e2z - e1z * e2y) * s
        val ny = (e1z * e2x - e1x * e2z) * s
        val nz = (e1x * e2y - e1y * e2x) * s
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len < 1e-9f) return 1f
        val lit = abs(nx * LX + ny * LY + nz * LZ) / len / LZ
        // A facet folded right over shows the back of the note, which gets less light.
        return if (nz < 0f) lit * 0.78f else lit
    }

    companion object {
        // Light from the top left and mostly from in front: (-0.35, -0.55, 1), normalised.
        private const val LX = -0.2932f
        private const val LY = -0.4607f
        private const val LZ = 0.8377f

        fun ease(c: Float): Float = c * c * (3f - 2f * c)
        /** How big the ball is at crumple [c], as a share of the flat sheet. */
        fun shrinkAt(c: Float): Float = 1f - 0.6f * ease(c)
    }
}

/**
 * Draws a crumpled note: the sheet as a fine mesh pinned to the facets of [Creases], each facet moved
 * and lit as the paper folds. Shared mesh buffers, so a frame allocates nothing.
 */
private class CrumpleMesh(private val creases: Creases, val cols: Int = 36) {
    private val vertices = (cols + 1) * (cols + 1)
    private val vFacet = IntArray(vertices)
    private val w0 = FloatArray(vertices)
    private val w1 = FloatArray(vertices)
    private val w2 = FloatArray(vertices)
    private val px = FloatArray(creases.count)
    private val py = FloatArray(creases.count)
    private val pz = FloatArray(creases.count)
    private val tone = FloatArray(creases.facets)
    /** Each point's light: the average of the facets that meet there, for smooth shading. */
    private val pointTone = FloatArray(creases.count)
    private val pointFacets = IntArray(creases.count)
    val verts = FloatArray(vertices * 2)
    val colors = IntArray(vertices)

    init {
        // Pin each mesh vertex to the facet it lies in, by its barycentric weights there.
        val t = creases.tris; val x = creases.x; val y = creases.y
        for (j in 0..cols) for (i in 0..cols) {
            val v = j * (cols + 1) + i
            val u = i.toFloat() / cols; val w = j.toFloat() / cols
            var best = -Float.MAX_VALUE
            for (f in 0 until creases.facets) {
                val a = t[f * 3]; val b = t[f * 3 + 1]; val c = t[f * 3 + 2]
                val d = (y[b] - y[c]) * (x[a] - x[c]) + (x[c] - x[b]) * (y[a] - y[c])
                if (abs(d) < 1e-9f) continue
                val l0 = ((y[b] - y[c]) * (u - x[c]) + (x[c] - x[b]) * (w - y[c])) / d
                val l1 = ((y[c] - y[a]) * (u - x[c]) + (x[a] - x[c]) * (w - y[c])) / d
                val l2 = 1f - l0 - l1
                val worst = min(l0, min(l1, l2))
                if (worst > best) {
                    best = worst; vFacet[v] = f; w0[v] = l0; w1[v] = l1; w2[v] = l2
                    if (worst >= 0f) break
                }
            }
        }
    }

    fun update(c: Float, width: Float, height: Float) {
        creases.crumpled(c, px, py, pz)
        val dim = 1f - 0.1f * c
        val t = creases.tris
        pointTone.fill(0f); pointFacets.fill(0)
        for (f in 0 until creases.facets) {
            tone[f] = (dim + (creases.light(f, px, py, pz) - 1f) * 0.9f).coerceIn(0.42f, 1f)
            for (e in 0 until 3) { pointTone[t[f * 3 + e]] += tone[f]; pointFacets[t[f * 3 + e]]++ }
        }
        for (k in 0 until creases.count) pointTone[k] /= pointFacets[k].coerceAtLeast(1)
        // Barely crumpled, the paper only rolls into soft waves; balled up, its folds are sharp.
        val sharp = Creases.ease(c)
        for (v in 0 until vertices) {
            val f = vFacet[v]
            val a = t[f * 3]; val b = t[f * 3 + 1]; val cc = t[f * 3 + 2]
            verts[v * 2] = (w0[v] * px[a] + w1[v] * px[b] + w2[v] * px[cc] + 0.5f) * width
            verts[v * 2 + 1] = (w0[v] * py[a] + w1[v] * py[b] + w2[v] * py[cc] + 0.5f) * height
            val smooth = w0[v] * pointTone[a] + w1[v] * pointTone[b] + w2[v] * pointTone[cc]
            val g = ((smooth + (tone[f] - smooth) * sharp) * 255f).toInt().coerceIn(0, 255)
            colors[v] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
    }
}

/**
 * A soft shadow in the shape of the crumpled sheet: the mesh drawn black into a small bitmap,
 * blurred there, then stretched back under the note (the stretch softens it further).
 */
private class MeshShadow(width: Int, height: Int) {
    /** Room around the sheet for the blur to spread into, as a share of its size. */
    private val pad = 0.25f
    private val scale = 1f / 8f
    private val w = ((width * (1 + 2 * pad)) * scale).toInt().coerceAtLeast(4)
    private val h = ((height * (1 + 2 * pad)) * scale).toInt().coerceAtLeast(4)
    private val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val canvas = android.graphics.Canvas(bitmap)
    private val pixels = IntArray(w * h)
    private val alpha = IntArray(w * h)
    private val tmp = IntArray(w * h)
    private val ink = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = PorterDuffColorFilter(android.graphics.Color.BLACK, PorterDuff.Mode.SRC_IN)
    }
    private val out = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()
    private val padX = width * pad
    private val padY = height * pad

    fun draw(target: android.graphics.Canvas, texture: Bitmap, mesh: CrumpleMesh, dx: Float, dy: Float, opacity: Float) {
        bitmap.eraseColor(0)
        canvas.save()
        canvas.scale(scale, scale)
        canvas.translate(padX, padY)
        canvas.drawBitmapMesh(texture, mesh.cols, mesh.cols, mesh.verts, 0, null, 0, ink)
        canvas.restore()
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        for (i in pixels.indices) alpha[i] = pixels[i] ushr 24
        // Two box blurs each way: close enough to a gaussian.
        repeat(2) { boxBlur(alpha, tmp, w, h, 1, 0); boxBlur(tmp, alpha, w, h, 0, 1) }
        for (i in pixels.indices) pixels[i] = alpha[i] shl 24
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        out.alpha = (opacity * 255).toInt().coerceIn(0, 255)
        dst.set(-padX + dx, -padY + dy, w / scale - padX + dx, h / scale - padY + dy)
        target.drawBitmap(bitmap, null, dst, out)
    }

    /** Radius-2 box blur along (sx, sy) from [src] into [dst]. */
    private fun boxBlur(src: IntArray, dst: IntArray, w: Int, h: Int, sx: Int, sy: Int) {
        val r = 2
        for (y in 0 until h) for (x in 0 until w) {
            var sum = 0
            for (k in -r..r) {
                val xx = (x + k * sx).coerceIn(0, w - 1)
                val yy = (y + k * sy).coerceIn(0, h - 1)
                sum += src[yy * w + xx]
            }
            dst[y * w + x] = sum / (2 * r + 1)
        }
    }
}

/**
 * Crumples whatever this draws by [level] (0 flat, 1 a ball), folding along [creases]. Flat, it draws
 * as usual; once crumpling starts it takes a picture of itself and folds that, over a soft shadow of
 * the folded shape. (Whoever lifts the note turns its square elevation shadow off at that point.)
 */
fun Modifier.crumple(creases: Creases, level: () -> Float): Modifier = drawWithCache {
    val mesh = CrumpleMesh(creases)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val shadow = MeshShadow(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    val drop = 7.dp.toPx()
    var picture: Bitmap? = null
    onDrawWithContent {
        val c = level().coerceIn(0f, 1f)
        if (c <= 0f) {
            picture?.recycle(); picture = null
            drawContent()
            return@onDrawWithContent
        }
        val w = size.width.toInt().coerceAtLeast(1); val h = size.height.toInt().coerceAtLeast(1)
        val bmp = picture ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
            draw(this, layoutDirection, Canvas(android.graphics.Canvas(b)), size) { this@onDrawWithContent.drawContent() }
            picture = b
        }
        mesh.update(c, size.width, size.height)
        drawIntoCanvas {
            // Lifted off the pile, the shadow falls below; balled up, the ball sits a little closer to it.
            shadow.draw(it.nativeCanvas, bmp, mesh, drop * 0.3f, drop * (1f - 0.3f * c), 0.42f + 0.1f * c)
            it.nativeCanvas.drawBitmapMesh(bmp, mesh.cols, mesh.cols, mesh.verts, 0, mesh.colors, 0, paint)
        }
    }
}

/** The outline of a note that's been crumpled and smoothed out again: square, with a worn edge. */
class SmoothedOutShape(private val creases: Creases) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = Path()
        creases.rim.forEachIndexed { i, o ->
            val x = o.x * size.width; val y = o.y * size.height
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return Outline.Generic(p)
    }
}

/**
 * The marks a crumpled note keeps once it's smoothed out: facets catching the light a little
 * differently, and the creases between them, each a dark fold with a lit edge beside it.
 */
fun DrawScope.drawSmoothedOut(creases: Creases) {
    val w = size.width; val h = size.height
    val flatZ = FloatArray(creases.count) { creases.z[it] * 0.012f }
    val lit = FloatArray(creases.facets) { creases.light(it, creases.x, creases.y, flatZ) - 1f }
    val t = creases.tris
    val path = Path()
    for (f in 0 until creases.facets) {
        val d = lit[f]
        val tint = if (d < 0f) Color.Black.copy(alpha = min(0.05f, -d * 0.8f)) else Color.White.copy(alpha = min(0.09f, d * 1.2f))
        path.reset()
        path.moveTo(creases.x[t[f * 3]] * w, creases.y[t[f * 3]] * h)
        path.lineTo(creases.x[t[f * 3 + 1]] * w, creases.y[t[f * 3 + 1]] * h)
        path.lineTo(creases.x[t[f * 3 + 2]] * w, creases.y[t[f * 3 + 2]] * h)
        path.close()
        drawPath(path, tint)
    }
    val fold = 0.6.dp.toPx()
    val gap = 0.7.dp.toPx()
    creases.creaseLines.forEachIndexed { i, (a, b, f1, f2) ->
        val depth = creases.creaseDepth[i]
        if (depth < 0.4f) return@forEachIndexed // some folds pressed out entirely
        val strength = (abs(lit[f1] - lit[f2]) * 1.6f + (depth - 0.4f) * 0.2f).coerceAtMost(0.17f)
        val s = Offset(creases.x[a] * w, creases.y[a] * h)
        val e = Offset(creases.x[b] * w, creases.y[b] * h)
        val dir = e - s
        val len = dir.getDistance().coerceAtLeast(1f)
        // The lit edge sits on the side facing the light (top left).
        var n = Offset(-dir.y / len, dir.x / len)
        if (n.x + n.y > 0f) n = -n
        drawLine(C.InkSoft.copy(alpha = strength), s, e, fold)
        drawLine(Color.White.copy(alpha = strength * 0.9f), s + n * gap, e + n * gap, fold)
    }
}
