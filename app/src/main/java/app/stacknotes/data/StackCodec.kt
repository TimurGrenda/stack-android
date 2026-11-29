package app.stacknotes.data

import app.stacknotes.model.Note
import app.stacknotes.model.StackState
import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes [StackState] as JSON. Unknown or broken input decodes to null. */
object StackCodec {
    private const val VERSION = 1

    /** [pretty] indents it, for the sync file people may open on a computer. */
    fun encode(state: StackState, pretty: Boolean = false): String = JSONObject()
        .put("v", VERSION)
        .put("tasks", notes(state.tasks))
        .put("projects", notes(state.projects))
        .put("doneTasks", notes(state.doneTasks))
        .put("doneProjects", notes(state.doneProjects))
        .let { if (pretty) it.toString(2) + "\n" else it.toString() }

    /** Whether [json] is a file Stack wrote, as opposed to some other JSON (or not JSON at all). */
    fun isStackFile(json: String): Boolean = try {
        val o = JSONObject(json)
        o.has("v") && o.has("tasks") && decode(json) != null
    } catch (e: Exception) {
        false
    }

    fun decode(json: String): StackState? = try {
        val o = JSONObject(json)
        StackState(
            tasks = notes(o.optJSONArray("tasks")),
            projects = notes(o.optJSONArray("projects")),
            doneTasks = notes(o.optJSONArray("doneTasks")),
            doneProjects = notes(o.optJSONArray("doneProjects")),
        )
    } catch (e: Exception) {
        null
    }

    private fun notes(list: List<Note>) = JSONArray().apply {
        list.forEach { n ->
            put(JSONObject().put("id", n.id).put("text", n.text).apply { n.doneAt?.let { put("doneAt", it) } })
        }
    }

    private fun notes(a: JSONArray?): List<Note> {
        if (a == null) return emptyList()
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Note(o.getLong("id"), o.getString("text"), if (o.has("doneAt")) o.getLong("doneAt") else null)
        }
    }
}
