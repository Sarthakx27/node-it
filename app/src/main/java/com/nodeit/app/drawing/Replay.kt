package com.nodeit.app.drawing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.hypot
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

// The server refuses larger files.
private const val MAX_REPLAY_BYTES = 2_000_000L
private const val STEPS = "note.json"
private const val PHOTO = "background.webp"

private const val UNITS_PER_SECOND = 1600f
private const val MIN_DURATION_MS = 1_500
private const val MAX_DURATION_MS = 7_000
// Lifting the pen takes as long as drawing a line of this length.
private const val PEN_LIFT = 60f
private const val LETTER = 80f

/** Saves how the note was drawn. Leaves no file if there is nothing to replay or it would be too large to send. */
fun writeReplay(context: Context, file: File, document: NoteDocument, photo: Bitmap?) {
    if (!document.hasInk) return
    val steps = NoteDocument(Background(document.background.color), document.strokesSinceClear)
    ZipOutputStream(file.outputStream()).use { zip ->
        zip.putNextEntry(ZipEntry(STEPS))
        zip.write(steps.toJson().encodeToByteArray())
        if (photo != null) {
            val page = Bitmap.createBitmap(PAGE_SIZE.toInt(), PAGE_SIZE.toInt(), Bitmap.Config.ARGB_8888)
            NoteRenderer(context).drawBackground(Canvas(page), document.background, photo)
            zip.putNextEntry(ZipEntry(PHOTO))
            page.compress(Bitmap.CompressFormat.WEBP, 90, zip)
        }
    }
    if (file.length() > MAX_REPLAY_BYTES) file.delete()
}

fun readReplay(context: Context, file: File): Replay = ZipFile(file).use { zip ->
    val steps = zip.getInputStream(zip.getEntry(STEPS)).use { noteFromJson(it.readBytes().decodeToString()) }
    val photo = zip.getEntry(PHOTO)?.let { entry -> zip.getInputStream(entry).use { BitmapFactory.decodeStream(it) } }
    Replay(context, steps.background, photo, steps.strokes.filter { it.points.isNotEmpty() })
}

/** Draws a note the way it was made, with progress going from 0 to 1. */
class Replay(
    context: Context,
    private val background: Background,
    private val photo: Bitmap?,
    private val strokes: List<Stroke>,
) {
    private val renderer = NoteRenderer(context)
    private val inkBitmap = Bitmap.createBitmap(PAGE_SIZE.toInt(), PAGE_SIZE.toInt(), Bitmap.Config.ARGB_8888)
    private val inkCanvas = Canvas(inkBitmap)
    private var strokesInBitmap = 0
    private val lengths = strokes.map { stroke -> PEN_LIFT + stroke.points.zipWithNext(::distance).sum() + stroke.text.length * LETTER }
    private val totalLength = lengths.sum()

    val durationMs = (totalLength / UNITS_PER_SECOND * 1000).toInt().coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)

    /** Expects a canvas in page units. */
    fun draw(canvas: Canvas, progress: Float) {
        var left = progress * totalLength
        var current = 0
        while (current < strokes.size && left >= lengths[current]) left -= lengths[current++]

        if (current < strokesInBitmap) {
            inkBitmap.eraseColor(Color.TRANSPARENT)
            strokesInBitmap = 0
        }
        while (strokesInBitmap < current) renderer.drawStroke(inkCanvas, strokes[strokesInBitmap++])

        renderer.drawBackground(canvas, background, photo)
        canvas.saveLayer(0f, 0f, PAGE_SIZE, PAGE_SIZE, null)
        canvas.drawBitmap(inkBitmap, 0f, 0f, null)
        if (current < strokes.size) renderer.drawStroke(canvas, strokes[current].upTo(left))
        canvas.restore()
    }
}

/** The start of the stroke, cut off at the given length. */
private fun Stroke.upTo(length: Float): Stroke {
    if (tool == Tool.TEXT) return copy(text = text.take((length / LETTER).toInt()))
    var left = length
    val drawn = mutableListOf(points.first())
    for ((from, to) in points.zipWithNext()) {
        val step = distance(from, to)
        if (step >= left) {
            val part = if (step == 0f) 0f else left / step
            drawn += StrokePoint(
                from.x + (to.x - from.x) * part,
                from.y + (to.y - from.y) * part,
                from.widthFactor + (to.widthFactor - from.widthFactor) * part,
            )
            break
        }
        drawn += to
        left -= step
    }
    return copy(points = drawn)
}

private fun distance(a: StrokePoint, b: StrokePoint) = hypot(b.x - a.x, b.y - a.y)
