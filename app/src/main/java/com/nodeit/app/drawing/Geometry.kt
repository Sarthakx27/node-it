package com.nodeit.app.drawing

import kotlin.math.max
import kotlin.math.min

private const val MAX_ZOOM = 8f

/** Maps between the screen and the page. Pan is measured from the centre of the view. */
data class Viewport(
    val viewWidth: Float = 1f,
    val viewHeight: Float = 1f,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
) {
    val scale get() = min(viewWidth, viewHeight) / PAGE_SIZE * zoom
    val left get() = viewWidth / 2 + panX - PAGE_SIZE * scale / 2
    val top get() = viewHeight / 2 + panY - PAGE_SIZE * scale / 2

    fun toPageX(screenX: Float) = (screenX - left) / scale
    fun toPageY(screenY: Float) = (screenY - top) / scale

    /** Keeps the page point under the fingers in place while zooming. */
    fun transform(focusX: Float, focusY: Float, moveX: Float, moveY: Float, zoomBy: Float): Viewport {
        val newZoom = (zoom * zoomBy).coerceIn(1f, MAX_ZOOM)
        val ratio = newZoom / zoom
        val fromCentreX = focusX - viewWidth / 2
        val fromCentreY = focusY - viewHeight / 2
        val limit = min(viewWidth, viewHeight) * (newZoom - 1) / 2
        return copy(
            zoom = newZoom,
            panX = (fromCentreX - (fromCentreX - panX) * ratio + moveX).coerceIn(-limit, limit),
            panY = (fromCentreY - (fromCentreY - panY) * ratio + moveY).coerceIn(-limit, limit),
        )
    }
}

/** Scale that makes the photo cover the whole page at the given zoom. */
fun PhotoPlacement.scaleFor(photoWidth: Int, photoHeight: Int) =
    max(PAGE_SIZE / photoWidth, PAGE_SIZE / photoHeight) * zoom

/** Moves and zooms the photo in page units without ever leaving a gap at the page edge. */
fun PhotoPlacement.transform(
    photoWidth: Int, photoHeight: Int,
    focusX: Float, focusY: Float, moveX: Float, moveY: Float, zoomBy: Float,
): PhotoPlacement {
    val newZoom = (zoom * zoomBy).coerceIn(1f, MAX_ZOOM)
    val ratio = newZoom / zoom
    val scale = copy(zoom = newZoom).scaleFor(photoWidth, photoHeight)
    val limitX = max(0f, (photoWidth * scale - PAGE_SIZE) / 2)
    val limitY = max(0f, (photoHeight * scale - PAGE_SIZE) / 2)
    val fromCentreX = focusX - PAGE_SIZE / 2
    val fromCentreY = focusY - PAGE_SIZE / 2
    return PhotoPlacement(
        zoom = newZoom,
        offsetX = (fromCentreX - (fromCentreX - offsetX) * ratio + moveX).coerceIn(-limitX, limitX),
        offsetY = (fromCentreY - (fromCentreY - offsetY) * ratio + moveY).coerceIn(-limitY, limitY),
    )
}
