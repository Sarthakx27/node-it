package com.nodeit.app.drawing

/** Notes are square so a home screen widget can show the whole drawing. */
const val PAGE_SIZE = 1080f

enum class Tool { PENCIL, ERASER, CLEAR }

data class StrokePoint(val x: Float, val y: Float, val widthFactor: Float)

data class Stroke(
    val tool: Tool,
    val color: Int = 0,
    val width: Float = 0f,
    val opacity: Float = 1f,
    val points: List<StrokePoint> = emptyList(),
)

data class PhotoPlacement(val zoom: Float = 1f, val offsetX: Float = 0f, val offsetY: Float = 0f)

data class Background(
    val color: Int = 0xFFFFFFFF.toInt(),
    val photoFile: String? = null,
    val placement: PhotoPlacement = PhotoPlacement(),
)

data class NoteDocument(
    val background: Background = Background(),
    val strokes: List<Stroke> = emptyList(),
    val undone: List<Stroke> = emptyList(),
) {
    val canUndo get() = strokes.isNotEmpty()
    val canRedo get() = undone.isNotEmpty()
    val hasInk get() = strokes.isNotEmpty() && strokes.last().tool != Tool.CLEAR

    /** The strokes that can still be seen, because clearing hides everything before it. */
    val strokesSinceClear get() = strokes.drop(strokes.indexOfLast { it.tool == Tool.CLEAR } + 1)

    fun add(stroke: Stroke) = copy(strokes = strokes + stroke, undone = emptyList())

    fun undo() = if (canUndo) copy(strokes = strokes.dropLast(1), undone = undone + strokes.last()) else this

    fun redo() = if (canRedo) copy(strokes = strokes + undone.last(), undone = undone.dropLast(1)) else this

    // Clearing is recorded as a stroke so that undo brings the drawing back.
    fun clearInk() = if (hasInk) add(Stroke(Tool.CLEAR)) else this
}
