package com.nodeit.app.history

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import com.nodeit.app.couple.NoteVideo
import com.nodeit.app.drawing.NoteDocument
import com.nodeit.app.drawing.NoteRenderer
import com.nodeit.app.drawing.PAGE_SIZE
import com.nodeit.app.drawing.toJson
import com.nodeit.app.drawing.writeReplay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

private const val THUMBNAIL_SIZE = 480
private const val REPLAY_FILE = "replay.zip"
private const val VIDEO_FILE = "video.mp4"
private const val OVERLAY_FILE = "overlay.webp"

/** Finished notes, kept on the phone. All calls block and belong on a background thread. */
class HistoryStore(private val context: Context) {
    private val folder = File(context.filesDir, "notes")
    private val database = Database(context)

    private val changeCount = MutableStateFlow(0)

    /** Emits a new value whenever the notes change. */
    val changes: StateFlow<Int> = changeCount

    fun list() = query("deleted = 0")

    fun waiting(coupleId: String) =
        query("deleted = 0 AND delivery = ? AND couple_id = ?", Delivery.WAITING.name, coupleId).reversed()

    fun newestFromPartner() = query("deleted = 0 AND from_partner = 1").firstOrNull()

    private fun query(where: String, vararg values: String): List<SavedNote> {
        val notes = mutableListOf<SavedNote>()
        val sql = "SELECT id, created_at, favourite, from_partner, delivery, couple_id FROM notes WHERE $where ORDER BY created_at DESC"
        database.readableDatabase.rawQuery(sql, values).use {
            while (it.moveToNext()) {
                val id = it.getString(0)
                notes += SavedNote(
                    id = id,
                    createdAt = Instant.ofEpochMilli(it.getLong(1)),
                    favourite = it.getInt(2) == 1,
                    fromPartner = it.getInt(3) == 1,
                    delivery = Delivery.valueOf(it.getString(4)),
                    picture = File(folder, "$id/picture.webp"),
                    thumbnail = File(folder, "$id/thumbnail.webp"),
                    replay = File(folder, "$id/$REPLAY_FILE").takeIf(File::exists),
                    video = File(folder, "$id/$VIDEO_FILE").takeIf(File::exists),
                    overlay = File(folder, "$id/$OVERLAY_FILE").takeIf(File::exists),
                    coupleId = it.getString(5),
                )
            }
        }
        return notes
    }

    /** Looks up the given notes, including deleted ones, so that those are not fetched again. */
    fun deliveries(ids: List<String>): Map<String, Delivery> {
        val found = mutableMapOf<String, Delivery>()
        val marks = ids.joinToString { "?" }
        database.readableDatabase.rawQuery("SELECT id, delivery FROM notes WHERE id IN ($marks)", ids.toTypedArray()).use {
            while (it.moveToNext()) found[it.getString(0)] = Delivery.valueOf(it.getString(1))
        }
        return found
    }

    /** With a couple, the note waits to be sent. Without one, it stays on this phone. */
    fun add(
        document: NoteDocument, photo: Bitmap?, photoFile: File?, coupleId: String?,
        withReplay: Boolean = false, video: File? = null,
    ) {
        val delivery = if (coupleId == null) Delivery.LOCAL else Delivery.WAITING
        store(UUID.randomUUID().toString(), Instant.now(), coupleId, fromPartner = false, delivery) { noteFolder ->
            // The strokes are kept too, so a saved note can be drawn on again later.
            File(noteFolder, "note.json").writeText(document.toJson())
            photoFile?.copyTo(File(noteFolder, photoFile.name))
            if (withReplay) writeReplay(context, File(noteFolder, REPLAY_FILE), document, photo)
            if (video != null) {
                video.copyTo(File(noteFolder, VIDEO_FILE))
                drawInk(document).writeTo(File(noteFolder, OVERLAY_FILE))
            }
            drawPicture(document, photo).also { it.writeTo(File(noteFolder, "picture.webp")) }
        }
    }

    fun receive(
        id: String, createdAt: Instant, coupleId: String, fromPartner: Boolean, delivery: Delivery,
        bytes: ByteArray, replay: ByteArray? = null, video: NoteVideo? = null,
    ) {
        store(id, createdAt, coupleId, fromPartner, delivery) { noteFolder ->
            File(noteFolder, "picture.webp").writeBytes(bytes)
            replay?.let { File(noteFolder, REPLAY_FILE).writeBytes(it) }
            video?.let {
                File(noteFolder, VIDEO_FILE).writeBytes(it.video)
                File(noteFolder, OVERLAY_FILE).writeBytes(it.overlay)
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Note $id is not a picture")
        }
    }

    private fun store(
        id: String, createdAt: Instant, coupleId: String?, fromPartner: Boolean, delivery: Delivery,
        writeFiles: (File) -> Bitmap,
    ) {
        val noteFolder = File(folder, id)
        try {
            // Files without a row are left over from an attempt that was cut off.
            noteFolder.deleteRecursively()
            if (!noteFolder.mkdirs()) throw IOException("Could not create $noteFolder")
            Bitmap.createScaledBitmap(writeFiles(noteFolder), THUMBNAIL_SIZE, THUMBNAIL_SIZE, true)
                .writeTo(File(noteFolder, "thumbnail.webp"))
            val row = ContentValues().apply {
                put("id", id)
                put("created_at", createdAt.toEpochMilli())
                put("favourite", 0)
                put("couple_id", coupleId)
                put("from_partner", if (fromPartner) 1 else 0)
                put("delivery", delivery.name)
            }
            database.writableDatabase.insertOrThrow("notes", null, row)
        } catch (e: Exception) {
            noteFolder.deleteRecursively()
            throw e
        }
        changeCount.update { it + 1 }
    }

    fun setFavourite(id: String, favourite: Boolean) =
        update(id, ContentValues().apply { put("favourite", if (favourite) 1 else 0) })

    fun setDelivery(id: String, delivery: Delivery) =
        update(id, ContentValues().apply { put("delivery", delivery.name) })

    /** The row stays behind, so that syncing does not bring the note back. */
    fun delete(id: String) {
        update(id, ContentValues().apply { put("deleted", 1) })
        File(folder, id).deleteRecursively()
    }

    private fun update(id: String, values: ContentValues) {
        database.writableDatabase.update("notes", values, "id = ?", arrayOf(id))
        changeCount.update { it + 1 }
    }

    /** Includes deleted notes, so that deleting one never lowers the streak. */
    fun shared(): Set<Shared> {
        val shared = mutableSetOf<Shared>()
        val sql = "SELECT couple_id, created_at, from_partner FROM notes WHERE couple_id IS NOT NULL " +
            "UNION ALL SELECT couple_id, created_at, from_partner FROM texts"
        database.readableDatabase.rawQuery(sql, null).use {
            while (it.moveToNext()) {
                val day = Instant.ofEpochMilli(it.getLong(1)).atZone(ZoneId.systemDefault()).toLocalDate()
                shared += Shared(it.getString(0), day, fromPartner = it.getInt(2) == 1)
            }
        }
        return shared
    }

    fun texts() = queryTexts("1 = 1")

    fun waitingTexts(coupleId: String) = queryTexts("sent = 0 AND couple_id = ?", coupleId).reversed()

    private fun queryTexts(where: String, vararg values: String): List<SavedText> {
        val texts = mutableListOf<SavedText>()
        val sql = "SELECT id, created_at, from_partner, body, sent, couple_id FROM texts WHERE $where ORDER BY created_at DESC"
        database.readableDatabase.rawQuery(sql, values).use {
            while (it.moveToNext()) {
                texts += SavedText(
                    id = it.getString(0),
                    createdAt = Instant.ofEpochMilli(it.getLong(1)),
                    fromPartner = it.getInt(2) == 1,
                    body = it.getString(3),
                    sent = it.getInt(4) == 1,
                    coupleId = it.getString(5),
                )
            }
        }
        return texts
    }

    fun knownTexts(ids: List<String>): Set<String> {
        val found = mutableSetOf<String>()
        val marks = ids.joinToString { "?" }
        database.readableDatabase.rawQuery("SELECT id FROM texts WHERE id IN ($marks)", ids.toTypedArray()).use {
            while (it.moveToNext()) found += it.getString(0)
        }
        return found
    }

    fun addText(text: SavedText, coupleId: String) {
        val row = ContentValues().apply {
            put("id", text.id)
            put("created_at", text.createdAt.toEpochMilli())
            put("couple_id", coupleId)
            put("from_partner", if (text.fromPartner) 1 else 0)
            put("body", text.body)
            put("sent", if (text.sent) 1 else 0)
        }
        database.writableDatabase.insertOrThrow("texts", null, row)
        changeCount.update { it + 1 }
    }

    fun markTextSent(id: String) {
        database.writableDatabase.update("texts", ContentValues().apply { put("sent", 1) }, "id = ?", arrayOf(id))
        changeCount.update { it + 1 }
    }

    private fun drawPicture(document: NoteDocument, photo: Bitmap?): Bitmap {
        val size = PAGE_SIZE.toInt()
        val picture = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        NoteRenderer(context).drawBackground(canvas, document.background, photo)
        canvas.drawBitmap(drawInk(document), 0f, 0f, null)
        return picture
    }

    private fun drawInk(document: NoteDocument): Bitmap {
        val ink = Bitmap.createBitmap(PAGE_SIZE.toInt(), PAGE_SIZE.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(ink)
        val renderer = NoteRenderer(context)
        document.strokesSinceClear.forEach { renderer.drawStroke(canvas, it) }
        return ink
    }

    private fun Bitmap.writeTo(file: File) {
        val written = file.outputStream().use { compress(Bitmap.CompressFormat.WEBP, 90, it) }
        if (!written) throw IOException("Could not write $file")
    }

    private class Database(context: Context) : SQLiteOpenHelper(context, "history.db", null, 2) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE notes (id TEXT PRIMARY KEY, created_at INTEGER NOT NULL, favourite INTEGER NOT NULL, " +
                    "couple_id TEXT, from_partner INTEGER NOT NULL, delivery TEXT NOT NULL, deleted INTEGER NOT NULL DEFAULT 0)",
            )
            createTexts(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = createTexts(db)

        private fun createTexts(db: SQLiteDatabase) = db.execSQL(
            "CREATE TABLE texts (id TEXT PRIMARY KEY, created_at INTEGER NOT NULL, couple_id TEXT NOT NULL, " +
                "from_partner INTEGER NOT NULL, body TEXT NOT NULL, sent INTEGER NOT NULL)",
        )
    }
}
