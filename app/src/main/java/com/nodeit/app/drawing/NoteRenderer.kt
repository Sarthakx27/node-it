package com.nodeit.app.drawing

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private const val CURVE_STEP = 4f

/** Draws notes in page units. */
class NoteRenderer {
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val photoPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val photoMatrix = Matrix()

    fun drawBackground(canvas: Canvas, background: Background, photo: Bitmap?) {
        canvas.drawColor(background.color)
        if (photo == null) return
        val scale = background.placement.scaleFor(photo.width, photo.height)
        photoMatrix.setScale(scale, scale)
        photoMatrix.postTranslate(
            (PAGE_SIZE - photo.width * scale) / 2 + background.placement.offsetX,
            (PAGE_SIZE - photo.height * scale) / 2 + background.placement.offsetY,
        )
        canvas.drawBitmap(photo, photoMatrix, photoPaint)
    }

    /** The eraser only works on a canvas layer that holds nothing but ink. */
    fun drawStroke(canvas: Canvas, stroke: Stroke) {
        when (stroke.tool) {
            Tool.CLEAR -> canvas.drawColor(Color.TRANSPARENT, BlendMode.CLEAR)
            Tool.ERASER -> {
                inkPaint.color = Color.BLACK
                inkPaint.blendMode = BlendMode.CLEAR
                drawLine(canvas, stroke)
                inkPaint.blendMode = null
            }
            Tool.PENCIL -> {
                inkPaint.color = stroke.color
                if (stroke.opacity >= 1f) {
                    drawLine(canvas, stroke)
                } else {
                    // A separate layer stops see-through strokes from getting darker where they overlap.
                    saveStrokeLayer(canvas, stroke)
                    drawLine(canvas, stroke)
                    canvas.restore()
                }
            }
        }
    }

    private fun saveStrokeLayer(canvas: Canvas, stroke: Stroke) {
        val margin = stroke.width * stroke.points.maxOf { it.widthFactor } / 2 + 2
        canvas.saveLayerAlpha(
            stroke.points.minOf { it.x } - margin,
            stroke.points.minOf { it.y } - margin,
            stroke.points.maxOf { it.x } + margin,
            stroke.points.maxOf { it.y } + margin,
            (stroke.opacity * 255).roundToInt(),
        )
    }

    /** Joins the midpoints between touch points with curves, changing the width along the way. */
    private fun drawLine(canvas: Canvas, stroke: Stroke) {
        val points = stroke.points
        val first = points.first()
        if (points.size == 1) {
            inkPaint.strokeWidth = stroke.width * first.widthFactor
            canvas.drawPoint(first.x, first.y, inkPaint)
            return
        }
        var start = first
        for (i in 1 until points.size) {
            val control = points[i - 1]
            val end = if (i == points.lastIndex) points[i] else midpoint(control, points[i])
            drawCurve(canvas, stroke.width, start, control, end)
            start = end
        }
    }

    private fun drawCurve(canvas: Canvas, width: Float, start: StrokePoint, control: StrokePoint, end: StrokePoint) {
        val length = hypot(control.x - start.x, control.y - start.y) + hypot(end.x - control.x, end.y - control.y)
        val steps = max(1, ceil(length / CURVE_STEP).toInt())
        var x = start.x
        var y = start.y
        for (step in 1..steps) {
            val t = step / steps.toFloat()
            val nextX = curve(start.x, control.x, end.x, t)
            val nextY = curve(start.y, control.y, end.y, t)
            inkPaint.strokeWidth = width * curve(start.widthFactor, control.widthFactor, end.widthFactor, t)
            canvas.drawLine(x, y, nextX, nextY, inkPaint)
            x = nextX
            y = nextY
        }
    }

    private fun midpoint(a: StrokePoint, b: StrokePoint) =
        StrokePoint((a.x + b.x) / 2, (a.y + b.y) / 2, (a.widthFactor + b.widthFactor) / 2)

    private fun curve(a: Float, b: Float, c: Float, t: Float): Float {
        val rest = 1 - t
        return rest * rest * a + 2 * rest * t * b + t * t * c
    }
}
