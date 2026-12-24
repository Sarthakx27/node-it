package com.nodeit.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.nodeit.app.couple.Couple
import java.io.File

private val ThreadWidth = 5.dp
private val NodeRadius = 9.dp

private fun DrawScope.threadStroke() = Stroke(ThreadWidth.toPx(), cap = StrokeCap.Round)

/** Two people as two dots. The thread between them is whole only when they are paired. */
@Composable
fun TwoNodes(couple: Couple?, myPicture: File?, partnerPicture: File?) {
    val you = MaterialTheme.colorScheme.primary
    val partner = MaterialTheme.colorScheme.secondary
    val size = 84.dp
    Box(Modifier.fillMaxWidth().height(160.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.toPx() / 2
            val left = Offset(radius, this.size.height - radius)
            val right = Offset(this.size.width - radius, radius)
            val middle = this.size.width / 2
            val thread = Path().apply {
                moveTo(left.x, left.y)
                cubicTo(middle, this@Canvas.size.height * 1.25f, middle, -this@Canvas.size.height * 0.25f, right.x, right.y)
            }
            val brush = Brush.horizontalGradient(listOf(you, partner))
            if (couple != null) {
                drawPath(thread, brush, style = threadStroke())
            } else {
                // Both ends reach out, with a gap in the middle.
                val gap = 40.dp.toPx()
                clip(0f, middle - gap) { drawPath(thread, brush, style = threadStroke()) }
                clip(middle + gap, this.size.width) { drawPath(thread, brush, style = threadStroke()) }
            }
        }
        Avatar(myPicture, if (couple == null) "" else "You", you, size, Modifier.align(Alignment.BottomStart))
        Avatar(partnerPicture, couple?.partnerName.orEmpty(), partner, size, Modifier.align(Alignment.TopEnd))
    }
}

private fun DrawScope.clip(left: Float, right: Float, draw: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.clipRect(left, 0f, right, size.height)
    draw()
    drawContext.canvas.restore()
}

/**
 * Draws one note's dot and its part of the thread. Neighbouring notes meet halfway between their
 * dots, so the pieces join into one line. Null means the thread starts or ends here.
 */
@Composable
fun Modifier.feedThread(fromPartner: Boolean, previousFromPartner: Boolean?, nextFromPartner: Boolean?): Modifier {
    val you = MaterialTheme.colorScheme.primary
    val partner = MaterialTheme.colorScheme.secondary
    val line = MaterialTheme.colorScheme.outlineVariant
    return drawBehind {
        // The dot sits in the empty space beside the card.
        fun nodeX(ofPartner: Boolean) = size.width * if (ofPartner) 1 - GUTTER / 2 else GUTTER / 2
        val x = nodeX(fromPartner)
        val centre = size.height / 2

        fun half(other: Boolean, edge: Float) = Path().apply {
            moveTo(x, centre)
            cubicTo(x, edge, x, edge, (x + nodeX(other)) / 2, edge)
            if (other == fromPartner) {
                reset()
                moveTo(x, centre)
                lineTo(x, edge)
            }
        }
        if (previousFromPartner != null) drawPath(half(previousFromPartner, 0f), line, style = threadStroke())
        if (nextFromPartner != null) drawPath(half(nextFromPartner, size.height), line, style = threadStroke())
        drawCircle(if (fromPartner) partner else you, NodeRadius.toPx(), Offset(x, centre))
    }
}

/** The part of the feed's width that is left free beside a card. */
const val GUTTER = 0.26f
