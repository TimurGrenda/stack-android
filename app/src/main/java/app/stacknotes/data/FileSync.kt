package app.stacknotes.data

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.core.net.toUri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import app.stacknotes.model.StackState
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow

/** How the sync file is doing, for the sync screen. */
data class SyncStatus(
    val linked: Boolean = false,
    val name: String = "",
    /** Where the file lives, e.g. "On this phone · Documents/Stack" or "In Dropbox". */
    val where: String? = null,
    val lastSync: Long? = null,
    /** Why the last sync failed, in words for the person. */
    val error: String? = null,
)

/** What a picked file holds, before it's linked. */
sealed interface FileCheck {
    data object Empty : FileCheck
    data class Notes(val name: String, val state: StackState) : FileCheck
    data class NotStack(val name: String) : FileCheck
    data class Failed(val message: String) : FileCheck
}

/** Keeping the notes in a file that a sync app (MEGA, Dropbox, …) keeps in step across devices. */
interface FileSync {
    val sync: StateFlow<SyncStatus>
    /** Reads a file picked by the person, without linking it. */
    suspend fun check(uri: String): FileCheck
    /** Links the file. [replacePhone]: take the file's notes as they are; otherwise combine both. */
    fun link(uri: String, replacePhone: Boolean)
    fun unlink()
    /** Picks up changes made elsewhere, and saves this phone's. */
    fun syncNow()
}

/** The file the notes are kept in step with. */
interface SyncTarget {
    val uri: String
    val name: String
    val where: String?
    /** The whole file; "" when it's empty. Throws when it can't be read. */
    fun read(): String
    fun write(text: String)
}

/** Opens sync targets, and remembers which one is linked. */
interface SyncTargets {
    fun open(uri: String): SyncTarget
    fun saved(): SyncTarget?
    /** Remembers [target] (keeping access to it), or forgets the linked one when null. */
    fun save(target: SyncTarget?)
}

/** A document picked through Android's file picker: on the phone, or in a cloud app that offers its files. */
class DocumentTarget(private val context: Context, override val uri: String, name: String? = null) : SyncTarget {
    private val doc = uri.toUri()
    private val resolver get() = context.contentResolver
    /** Length last read or written, so a short write can be padded if the file can't be truncated. */
    private var known = 0

    override val name: String = name ?: queryName() ?: doc.lastPathSegment?.substringAfterLast('/') ?: "the sync file"

    override val where: String? = runCatching {
        val authority = doc.authority ?: return@runCatching null
        when (authority) {
            "com.android.externalstorage.documents" -> {
                val path = DocumentsContract.getDocumentId(doc).substringAfter(':').substringBeforeLast('/', "")
                if (path.isEmpty()) "On this phone" else "On this phone · $path"
            }
            "com.android.providers.downloads.documents" -> "In Downloads"
            else -> context.packageManager.resolveContentProvider(authority, 0)?.loadLabel(context.packageManager)?.let { "In $it" }
        }
    }.getOrNull()

    private fun queryName(): String? = runCatching {
        resolver.query(doc, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    override fun read(): String {
        val text = resolver.openInputStream(doc)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: throw IOException("can't open it")
        known = text.length
        return text
    }

    override fun write(text: String) {
        val truncating = runCatching { resolver.openOutputStream(doc, "wt") }.getOrNull()
        // Some apps' files can't be truncated: pad with spaces (fine after JSON) so no old bytes are left at the end.
        val out = truncating ?: resolver.openOutputStream(doc, "w") ?: throw IOException("can't write to it")
        val body = if (truncating == null && text.length < known) text + " ".repeat(known - text.length) else text
        out.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        known = body.length
    }
}

/** Remembers the linked document in preferences, and holds on to Android's permission to open it. */
class DocumentTargets(context: Context) : SyncTargets {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

    override fun open(uri: String): SyncTarget = DocumentTarget(app, uri)

    override fun saved(): SyncTarget? {
        val uri = prefs.getString("uri", null) ?: return null
        return DocumentTarget(app, uri, prefs.getString("name", null))
    }

    override fun save(target: SyncTarget?) {
        val old = prefs.getString("uri", null)
        if (old != null && old != target?.uri) {
            runCatching { app.contentResolver.releasePersistableUriPermission(old.toUri(), flags) }
        }
        if (target == null) {
            prefs.edit { clear() }
            return
        }
        // Keep access after a restart. Read-only files still link; writing them then reports the problem.
        runCatching { app.contentResolver.takePersistableUriPermission(target.uri.toUri(), flags) }
            .recoverCatching { app.contentResolver.takePersistableUriPermission(target.uri.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefs.edit { putString("uri", target.uri); putString("name", target.name) }
    }
}
