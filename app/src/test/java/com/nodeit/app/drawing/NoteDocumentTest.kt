package com.nodeit.app.drawing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteDocumentTest {
    private val line = Stroke(Tool.PENCIL, 0xFF112233.toInt(), 12f, 0.5f, listOf(StrokePoint(1.5f, 2f, 0.7f), StrokePoint(9f, 8f, 1f)))
    private val rub = Stroke(Tool.ERASER, 0, 60f, 1f, listOf(StrokePoint(5f, 5f, 1f)))

    @Test
    fun undoAndRedoRestoreStrokesInOrder() {
        val drawn = NoteDocument().add(line).add(rub)
        assertEquals(listOf(line), drawn.undo().strokes)
        assertEquals(drawn, drawn.undo().undo().redo().redo())
    }

    @Test
    fun drawingAfterUndoDropsRedo() {
        assertFalse(NoteDocument().add(line).undo().add(rub).canRedo)
    }

    @Test
    fun clearCanBeUndone() {
        val cleared = NoteDocument().add(line).clearInk()
        assertFalse(cleared.hasInk)
        assertEquals(cleared, cleared.clearInk())
        assertEquals(listOf(line), cleared.undo().strokes)
    }

    @Test
    fun changingBackgroundKeepsTheDrawing() {
        val drawn = NoteDocument().add(line)
        assertEquals(listOf(line), drawn.copy(background = Background(photoFile = "photo.jpg")).strokes)
    }

    @Test
    fun draftSurvivesSavingAndLoading() {
        val note = NoteDocument(Background(0xFFABCDEF.toInt(), "photo.jpg", placement = PhotoPlacement(1.5f, 20f, -30f)))
            .add(line).add(rub).add(Stroke(Tool.CLEAR)).add(line)
            .add(Stroke(Tool.TEXT, 5, 130f, 1f, listOf(StrokePoint(540f, 500f, 1f)), "lazy morning ☕", TextFont.SCRIPT, 12.5f))
        assertEquals(note, noteFromJson(note.toJson()))
        val video = NoteDocument(Background(photoFile = "photo.jpg", videoFile = "video.mp4"))
        assertEquals(video, noteFromJson(video.toJson()))
        assertEquals(NoteDocument(), noteFromJson(NoteDocument().toJson()))
    }

    @Test
    fun zoomKeepsThePointUnderTheFingers() {
        val before = Viewport(1000f, 1600f)
        val after = before.transform(600f, 700f, 0f, 0f, 2f)
        assertEquals(before.toPageX(600f), after.toPageX(600f), 0.01f)
        assertEquals(before.toPageY(700f), after.toPageY(700f), 0.01f)
        val zoomedOut = after.transform(500f, 800f, 0f, 0f, 0.01f)
        assertEquals(1f, zoomedOut.zoom, 0f)
        assertEquals(0f, zoomedOut.panX, 0f)
        assertEquals(0f, zoomedOut.panY, 0f)
    }

    @Test
    fun photoAlwaysCoversThePage() {
        val moved = PhotoPlacement().transform(4000, 3000, 540f, 540f, 9999f, 9999f, 1f)
        val scale = moved.scaleFor(4000, 3000)
        assertEquals((4000 * scale - PAGE_SIZE) / 2, moved.offsetX, 0.01f)
        assertEquals(0f, moved.offsetY, 0.01f)
        assertTrue(3000 * scale >= PAGE_SIZE - 0.01f)
    }
}
