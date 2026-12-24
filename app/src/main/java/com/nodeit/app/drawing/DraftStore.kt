package com.nodeit.app.drawing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.AtomicFile
import android.util.Log
import kotlin.math.max
import kotlin.math.roundToInt
import java.io.File
import java.io.IOException
import java.util.UUID

private const val MAX_PHOTO_SIDE = 2160

class Draft(val document: NoteDocument, val photo: Bitmap?)

/** Keeps the unfinished note on the phone. All calls block and belong on a background thread. */
class DraftStore(private val context: Context) {
    private val folder = File(context.filesDir, "draft").apply { mkdirs() }
    private val noteFile = File(folder, "note.json")

    fun load(): Draft {
        val file = AtomicFile(noteFile)
        if (!noteFile.exists()) return Draft(NoteDocument(), null)
        val document = try {
            noteFromJson(file.readFully().decodeToString())
        } catch (e: Exception) {
            Log.e("DraftStore", "Draft could not be read, keeping a copy", e)
            noteFile.copyTo(File(folder, "note-unreadable.json"), overwrite = true)
            return Draft(NoteDocument(), null)
        }
        val videoLost = document.background.videoFile?.let { !photoFile(it).exists() } ?: false
        val photo = document.background.photoFile?.takeIf { !videoLost }?.let { BitmapFactory.decodeFile(File(folder, it).path) }
        if (photo == null) {
            return Draft(document.copy(background = document.background.copy(photoFile = null, videoFile = null)), null)
        }
        return Draft(document, photo)
    }

    fun save(document: NoteDocument) {
        val file = AtomicFile(noteFile)
        val output = file.startWrite()
        try {
            output.write(document.toJson().encodeToByteArray())
            file.finishWrite(output)
        } catch (e: Exception) {
            file.failWrite(output)
            throw e
        }
    }

    /** Copies the picked photo into the draft, because access to the original can end at any time. */
    fun importPhoto(uri: Uri): Pair<String, Bitmap> {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_PHOTO_SIDE) {
                val ratio = MAX_PHOTO_SIDE.toFloat() / longest
                decoder.setTargetSize(
                    max(1, (info.size.width * ratio).roundToInt()),
                    max(1, (info.size.height * ratio).roundToInt()),
                )
            }
        }
        val name = "photo-${UUID.randomUUID()}.jpg"
        File(folder, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return name to bitmap
    }

    /** Returns the names of the video and of its first frame, with that frame. */
    fun importVideo(video: File): Triple<String, String, Bitmap> {
        val bitmap = MediaMetadataRetriever().use {
            it.setDataSource(video.path)
            it.getFrameAtTime(0)
        } ?: throw IOException("The video has no picture")
        val id = UUID.randomUUID()
        val frame = "photo-$id.jpg"
        photoFile(frame).outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        video.copyTo(photoFile("video-$id.mp4"))
        return Triple("video-$id.mp4", frame, bitmap)
    }

    /** Copies a received note as it is, because it already has the right size. */
    fun importNote(picture: File): Pair<String, Bitmap> {
        val bitmap = BitmapFactory.decodeFile(picture.path) ?: throw IOException("Could not read $picture")
        val name = "photo-${UUID.randomUUID()}.webp"
        picture.copyTo(photoFile(name))
        return name to bitmap
    }

    fun photoFile(name: String) = File(folder, name)

    fun deletePhoto(name: String) {
        photoFile(name).delete()
    }
}
