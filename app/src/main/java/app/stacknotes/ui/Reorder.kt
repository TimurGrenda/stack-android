package app.stacknotes.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerId
import app.stacknotes.model.Kind
import kotlin.math.roundToInt

enum class DropZone { DONE, TRASH }

data class Lifted(val id: Long, val kind: Kind, val pointer: PointerId, val fromDesk: Boolean)

/**
 * A note lifted out of the spread-out list and following the finger.
 * The list reports its geometry here; the root pointer tracker reports the finger.
 * Distances in the list follow the design: rows every 38dp, a 46dp gap opens where the note will land.
 */
class ReorderState {
    var active by mutableStateOf<Lifted?>(null)
        private set
    var pointer by mutableStateOf(Offset.Zero)
    var target by mutableIntStateOf(0)
        private set
    var floatTop by mutableFloatStateOf(0f) // dp, inside the list
        private set
    var zone by mutableStateOf<DropZone?>(null)
        private set

    // Geometry the list reports, in root pixels.
    var listTop = 0f
    var listHeight = 0f
    var scroll = 0f
    var count = 0
    var zoneRect: Rect? = null

    var onDrop: (Lifted, Int, DropZone?) -> Unit = { _, _, _ -> }

    fun begin(id: Long, kind: Kind, pointer: PointerId, at: Offset, index: Int, fromDesk: Boolean) {
        this.pointer = at
        target = index.coerceAtLeast(0)
        floatTop = target * ROW_STEP
        zone = null
        active = Lifted(id, kind, pointer, fromDesk)
    }

    /** Recompute where the lifted note would land from the finger position. */
    fun recompute(density: Float) {
        if (active == null || listHeight <= 0f) return
        val localY = ((pointer.y - listTop) + scroll) / density - LIST_PAD_TOP
        floatTop = localY - 42f
        val z = zoneRect?.let { r ->
            if (pointer.y >= r.top - 6 * density) (if (pointer.x < r.center.x) DropZone.DONE else DropZone.TRASH) else null
        }
        zone = z
        if (z == null) target = ((localY - 31f) / ROW_STEP).roundToInt().coerceIn(0, (count - 1).coerceAtLeast(0))
    }

    fun finish() {
        val drag = active ?: return
        active = null
        onDrop(drag, target, zone)
        zone = null
    }

    companion object {
        const val ROW_STEP = 38f
        const val ROW_H = 50f
        const val GAP = 46f
        const val LIST_PAD_TOP = 8f
    }
}
