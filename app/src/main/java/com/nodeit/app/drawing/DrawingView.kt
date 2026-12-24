package com.nodeit.app.drawing

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.atan2
import kotlin.math.hypot

private const val INK_BITMAP_SIZE = 2160
// Matches the rounded corners of the widget.
private const val PAGE_CORNER = PAGE_SIZE * 0.09f
private const val MIN_POINT_DISTANCE = 1.5f
private const val MIN_TEXT_SIZE = 30f
private const val MAX_TEXT_SIZE = 500f

data class Brush(val tool: Tool, val color: Int, val width: Float, val opacity: Float)

@SuppressLint("ViewConstructor")
class DrawingView(
    context: Context,
    private val onStroke: (Stroke) -> Unit,
    private val onPhotoMoved: (PhotoPlacement) -> Unit,
    private val onTextMoved: (Int, Stroke) -> Unit,
    /** Gets the index of the text, or null for an empty spot. */
    private val onTextTap: (Int?, StrokePoint) -> Unit,
) : View(context) {
    private enum class Gesture { NONE, DRAW, TRANSFORM }

    private val renderer = NoteRenderer(context)
    private val inkBitmap = Bitmap.createBitmap(INK_BITMAP_SIZE, INK_BITMAP_SIZE, Bitmap.Config.ARGB_8888)
    private val inkCanvas = Canvas(inkBitmap).apply { scale(INK_BITMAP_SIZE / PAGE_SIZE, INK_BITMAP_SIZE / PAGE_SIZE) }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val inkArea = RectF(0f, 0f, PAGE_SIZE, PAGE_SIZE)
    private val roundedPage = Path().apply { addRoundRect(inkArea, PAGE_CORNER, PAGE_CORNER, Path.Direction.CW) }
    private val eraserRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.GRAY
    }

    private var document = NoteDocument()
    private var photo: Bitmap? = null
    private var brush = Brush(Tool.PENCIL, Color.BLACK, 10f, 1f)
    private var movingPhoto = false

    private var viewport = Viewport()
    private var gesture = Gesture.NONE
    private var drawingPointerId = -1
    private var liveTool = Tool.PENCIL
    private val livePoints = mutableListOf<StrokePoint>()
    private var lastFocusX = 0f
    private var lastFocusY = 0f
    private var lastSpread = 0f
    private var lastAngle = 0f

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var heldIndex: Int? = null
    /** The text under the finger. It is taken out of the ink while it moves, so only the text has to be redrawn. */
    private var heldText: Stroke? = null
    private var textGestureMoved = false

    /** The first frame is hidden while a video plays behind this view. Zooming in brings it back. */
    var videoBehind = false

    fun show(document: NoteDocument, photo: Bitmap?, brush: Brush, movingPhoto: Boolean) {
        updateInk(this.document.strokes, document.strokes)
        this.document = document
        this.photo = photo
        this.brush = brush
        this.movingPhoto = movingPhoto
        invalidate()
    }

    private fun updateInk(old: List<Stroke>, new: List<Stroke>) {
        if (old == new) return
        val oneAdded = new.size == old.size + 1 && new.subList(0, old.size) == old
        if (oneAdded) {
            renderer.drawStroke(inkCanvas, new.last())
            return
        }
        inkBitmap.eraseColor(Color.TRANSPARENT)
        val lastClear = new.indexOfLast { it.tool == Tool.CLEAR }
        new.drop(lastClear + 1).forEach { renderer.drawStroke(inkCanvas, it) }
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        viewport = Viewport(width.toFloat(), height.toFloat())
        // Without this, drawing near the edge would trigger the system back gesture.
        systemGestureExclusionRects = listOf(Rect(0, 0, width, height))
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        canvas.translate(viewport.left, viewport.top)
        canvas.scale(viewport.scale, viewport.scale)
        canvas.clipPath(roundedPage)
        if (!videoBehind || viewport.zoom > 1f) renderer.drawBackground(canvas, document.background, photo)

        canvas.saveLayer(inkArea, null)
        canvas.drawBitmap(inkBitmap, null, inkArea, bitmapPaint)
        if (livePoints.isNotEmpty()) renderer.drawStroke(canvas, liveStroke())
        heldText?.let { renderer.drawStroke(canvas, it) }
        canvas.restore()

        if (livePoints.isNotEmpty() && liveTool == Tool.ERASER) {
            val point = livePoints.last()
            eraserRing.strokeWidth = 2f / viewport.scale
            canvas.drawCircle(point.x, point.y, brush.width * point.widthFactor / 2, eraserRing)
        }
        canvas.restore()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) {
            cancelStroke()
            return true
        }
        if (brush.tool == Tool.TEXT && !movingPhoto) {
            onTextTouch(event)
            invalidate()
            return true
        }
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                if (movingPhoto) startTransform(event) else startStroke(event, 0)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                val penArrived = !movingPhoto && isPen(event, event.actionIndex)
                val penIsDrawing = gesture == Gesture.DRAW &&
                    isPen(event, event.findPointerIndex(drawingPointerId))
                // While the pen is on the page, any other touch is a resting palm.
                if (penArrived) startStroke(event, event.actionIndex) else if (!penIsDrawing) startTransform(event)
            }
            MotionEvent.ACTION_MOVE -> when (gesture) {
                Gesture.DRAW -> continueStroke(event)
                Gesture.TRANSFORM -> continueTransform(event)
                Gesture.NONE -> Unit
            }
            MotionEvent.ACTION_POINTER_UP -> when (gesture) {
                Gesture.DRAW -> if (event.getPointerId(event.actionIndex) == drawingPointerId) finishStroke()
                Gesture.TRANSFORM -> rememberFingers(event, event.actionIndex)
                Gesture.NONE -> Unit
            }
            MotionEvent.ACTION_UP -> if (gesture == Gesture.DRAW) finishStroke() else gesture = Gesture.NONE
            MotionEvent.ACTION_CANCEL -> cancelStroke()
        }
        invalidate()
        return true
    }

    private fun onTextTouch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val x = viewport.toPageX(event.x)
                val y = viewport.toPageY(event.y)
                heldIndex = lastText { renderer.isOnText(it, x, y) }
                textGestureMoved = false
                rememberFingers(event)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                // Two fingers often don't fit on the text itself, so they may be anywhere.
                heldIndex = heldIndex ?: lastText { true }
                textGestureMoved = true
                rememberFingers(event)
            }
            MotionEvent.ACTION_MOVE -> moveText(event)
            MotionEvent.ACTION_POINTER_UP -> rememberFingers(event, event.actionIndex)
            MotionEvent.ACTION_UP -> {
                if (!textGestureMoved) onTextTap(heldIndex, StrokePoint(viewport.toPageX(event.x), viewport.toPageY(event.y), 1f))
                putTextBack()
            }
            MotionEvent.ACTION_CANCEL -> putTextBack()
        }
    }

    private fun lastText(matches: (Stroke) -> Boolean): Int? {
        val firstVisible = document.strokes.size - document.strokesSinceClear.size
        return (document.strokes.lastIndex downTo firstVisible).firstOrNull {
            val stroke = document.strokes[it]
            stroke.tool == Tool.TEXT && matches(stroke)
        }
    }

    private fun moveText(event: MotionEvent) {
        val oldX = lastFocusX
        val oldY = lastFocusY
        val oldSpread = lastSpread
        val oldAngle = lastAngle
        if (!textGestureMoved && hypot(event.x - oldX, event.y - oldY) < touchSlop) return
        textGestureMoved = true
        rememberFingers(event)
        val index = heldIndex ?: return
        val text = heldText ?: document.strokes[index].also { updateInk(document.strokes, document.replace(index, null).strokes) }
        val middle = text.points.first()
        val zoomBy = if (oldSpread > 0f && lastSpread > 0f) lastSpread / oldSpread else 1f
        val x = middle.x + (lastFocusX - oldX) / viewport.scale
        val y = middle.y + (lastFocusY - oldY) / viewport.scale
        heldText = text.copy(
            points = listOf(StrokePoint(x.coerceIn(0f, PAGE_SIZE), y.coerceIn(0f, PAGE_SIZE), 1f)),
            width = (text.width * zoomBy).coerceIn(MIN_TEXT_SIZE, MAX_TEXT_SIZE),
            rotation = (text.rotation + lastAngle - oldAngle).mod(360f),
        )
    }

    private fun putTextBack() {
        val index = heldIndex
        val text = heldText
        heldIndex = null
        heldText = null
        if (index == null || text == null) return
        val changed = document.replace(index, text)
        updateInk(document.replace(index, null).strokes, changed.strokes)
        document = changed
        onTextMoved(index, text)
    }

    private fun isPen(event: MotionEvent, index: Int): Boolean {
        val type = event.getToolType(index)
        return type == MotionEvent.TOOL_TYPE_STYLUS || type == MotionEvent.TOOL_TYPE_ERASER
    }

    private fun startStroke(event: MotionEvent, index: Int) {
        val penButton = event.buttonState and MotionEvent.BUTTON_STYLUS_PRIMARY != 0
        val penEraser = event.getToolType(index) == MotionEvent.TOOL_TYPE_ERASER
        liveTool = if (penButton || penEraser) Tool.ERASER else brush.tool
        gesture = Gesture.DRAW
        drawingPointerId = event.getPointerId(index)
        livePoints.clear()
        addPoint(event.getX(index), event.getY(index), widthFactor(event, index, event.getPressure(index)))
    }

    private fun continueStroke(event: MotionEvent) {
        val index = event.findPointerIndex(drawingPointerId)
        if (index < 0) return
        for (h in 0 until event.historySize) {
            val factor = widthFactor(event, index, event.getHistoricalPressure(index, h))
            addPoint(event.getHistoricalX(index, h), event.getHistoricalY(index, h), factor)
        }
        addPoint(event.getX(index), event.getY(index), widthFactor(event, index, event.getPressure(index)))
    }

    private fun widthFactor(event: MotionEvent, index: Int, pressure: Float) =
        if (liveTool == Tool.PENCIL && isPen(event, index)) 0.3f + 1.2f * pressure.coerceIn(0f, 1f) else 1f

    private fun addPoint(screenX: Float, screenY: Float, widthFactor: Float) {
        val x = viewport.toPageX(screenX)
        val y = viewport.toPageY(screenY)
        val last = livePoints.lastOrNull()
        if (last != null && hypot(x - last.x, y - last.y) < MIN_POINT_DISTANCE) return
        livePoints += StrokePoint(x, y, widthFactor)
    }

    private fun liveStroke() = Stroke(liveTool, brush.color, brush.width, brush.opacity, livePoints)

    private fun finishStroke() {
        val stroke = liveStroke().copy(points = livePoints.toList())
        cancelStroke()
        // Shown right away, so the stroke does not flicker while the new state travels back here.
        show(document.add(stroke), photo, brush, movingPhoto)
        onStroke(stroke)
    }

    private fun cancelStroke() {
        gesture = Gesture.NONE
        livePoints.clear()
    }

    private fun startTransform(event: MotionEvent) {
        cancelStroke()
        gesture = Gesture.TRANSFORM
        rememberFingers(event)
    }

    private fun continueTransform(event: MotionEvent) {
        val oldX = lastFocusX
        val oldY = lastFocusY
        val oldSpread = lastSpread
        rememberFingers(event)
        val zoomBy = if (oldSpread > 0f && lastSpread > 0f) lastSpread / oldSpread else 1f
        val moveX = lastFocusX - oldX
        val moveY = lastFocusY - oldY
        val picture = photo
        if (movingPhoto && picture != null) {
            val placement = document.background.placement.transform(
                picture.width, picture.height,
                viewport.toPageX(oldX), viewport.toPageY(oldY),
                moveX / viewport.scale, moveY / viewport.scale, zoomBy,
            )
            document = document.copy(background = document.background.copy(placement = placement))
            onPhotoMoved(placement)
        } else {
            viewport = viewport.transform(oldX, oldY, moveX, moveY, zoomBy)
        }
    }

    private fun rememberFingers(event: MotionEvent, liftedIndex: Int = -1) {
        val fingers = (0 until event.pointerCount).filter { it != liftedIndex }
        lastFocusX = fingers.map { event.getX(it) }.average().toFloat()
        lastFocusY = fingers.map { event.getY(it) }.average().toFloat()
        lastSpread = if (fingers.size < 2) 0f else {
            fingers.map { hypot(event.getX(it) - lastFocusX, event.getY(it) - lastFocusY) }.average().toFloat()
        }
        if (fingers.size >= 2) {
            val (a, b) = fingers
            lastAngle = Math.toDegrees(atan2(event.getY(b) - event.getY(a), event.getX(b) - event.getX(a)).toDouble()).toFloat()
        }
    }
}
