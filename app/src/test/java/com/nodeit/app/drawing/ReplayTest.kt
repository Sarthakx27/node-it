package com.nodeit.app.drawing

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReplayTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val top = line(Tool.PENCIL, y = 200f)
    private val bottom = line(Tool.PENCIL, y = 800f)

    @Test
    fun strokesAppearInTheOrderTheyWereDrawn() {
        val replay = save(NoteDocument().add(top).add(bottom))
        assertEquals(listOf(false, false), replay.inkAt(0f))
        assertEquals(listOf(true, false), replay.inkAt(0.55f))
        assertEquals(listOf(true, true), replay.inkAt(1f))
        assertEquals("playing again starts from an empty page", listOf(false, false), replay.inkAt(0f))
    }

    @Test
    fun lineGrowsWhileItIsDrawn() {
        val half = save(NoteDocument().add(top)).pageAt(0.5f)
        assertEquals(Color.BLACK, half.getPixel(150, 200))
        assertEquals(Color.WHITE, half.getPixel(950, 200))
    }

    @Test
    fun eraserRunsToo() {
        val replay = save(NoteDocument().add(top).add(line(Tool.ERASER, y = 200f)))
        assertEquals(listOf(true, false), replay.inkAt(0.5f))
        assertEquals(listOf(false, false), replay.inkAt(1f))
    }

    @Test
    fun clearedDrawingIsNotSent() {
        val file = File(temporary.root, "replay.zip")
        writeReplay(context, file, NoteDocument().add(top).clearInk().add(bottom), null)
        assertEquals(listOf(false, true), readReplay(context, file).inkAt(1f))
    }

    @Test
    fun textIsTypedLetterByLetter() {
        val text = Stroke(Tool.TEXT, Color.BLACK, 200f, points = listOf(StrokePoint(540f, 540f, 1f)), text = "WWWW")
        val replay = save(NoteDocument().add(text))
        val ink = listOf(0f, 0.5f, 1f).map { replay.pageAt(it).darkPixels() }
        assertEquals(0, ink[0])
        assertTrue(ink[0] < ink[1] && ink[1] < ink[2])
    }

    @Test
    fun touchFindsTurnedText() {
        val renderer = NoteRenderer(context)
        val flat = Stroke(Tool.TEXT, Color.BLACK, 100f, points = listOf(StrokePoint(540f, 540f, 1f)), text = "lazy morning")
        assertTrue(renderer.isOnText(flat, 700f, 540f))
        assertFalse(renderer.isOnText(flat, 540f, 700f))
        assertTrue(renderer.isOnText(flat.copy(rotation = 90f), 540f, 700f))
        assertFalse(renderer.isOnText(flat.copy(rotation = 90f), 700f, 540f))
    }

    @Test
    fun photoStaysBehindTheDrawing() {
        val photo = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val page = save(NoteDocument().add(top), photo).pageAt(0f)
        assertTrue(Color.blue(page.getPixel(500, 200)) > 240 && Color.red(page.getPixel(500, 200)) < 15)
    }

    @Test
    fun noteWithoutInkHasNoReplay() {
        val file = File(temporary.root, "replay.zip")
        writeReplay(context, file, NoteDocument(), Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888))
        assertFalse(file.exists())
    }

    @Test
    fun longDrawingStaysSmall() {
        var note = NoteDocument()
        repeat(200) { n ->
            note = note.add(Stroke(Tool.PENCIL, Color.BLACK, 10f, 1f, List(150) {
                StrokePoint(100f + it * 5.137f, 100f + n * 4 + 40 * sin(it * 0.31f + n), 0.7f + 0.3f * sin(it * 0.11f))
            }))
        }
        val file = File(temporary.root, "replay.zip")
        writeReplay(context, file, note, null)
        println("REPLAY_SIZE 30000 points: ${file.length() / 1024} KB")
        assertTrue(file.length() in 1..500_000)
    }

    private fun line(tool: Tool, y: Float) =
        Stroke(tool, Color.BLACK, 40f, 1f, List(10) { StrokePoint(100f + it * 100, y, 1f) })

    private fun save(note: NoteDocument, photo: Bitmap? = null): Replay {
        val file = File(temporary.root, "replay.zip")
        writeReplay(context, file, note, photo)
        return readReplay(context, file)
    }

    private fun Replay.pageAt(progress: Float): Bitmap {
        val page = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888)
        draw(Canvas(page), progress)
        return page
    }

    private fun Bitmap.darkPixels(): Int {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.count { it == Color.BLACK }
    }

    /** Whether there is ink in the middle of the top and the bottom line. */
    private fun Replay.inkAt(progress: Float) =
        pageAt(progress).let { listOf(it.getPixel(500, 200) == Color.BLACK, it.getPixel(500, 800) == Color.BLACK) }
}
