package com.nodeit.app.ui

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The same rounding as the drawing page and the widget, at any size. */
val NoteShape = RoundedCornerShape(percent = 9)

private enum class Motif(val data: String) {
    HEART("M0,18C-20,4 -20,-16 -9,-18C-3,-19 0,-12 0,-9C0,-12 4,-20 11,-18C22,-15 19,4 -6,20"),
    NODES("M-16,-14m-7,0a7,7 0,1 0,14 0a7,7 0,1 0,-14 0M16,14m-7,0a7,7 0,1 0,14 0a7,7 0,1 0,-14 0M-9,-14C14,-14 -14,14 9,14"),
    SPARKLE("M0,-14C1,-4 4,-1 14,0C4,1 1,4 0,14C-1,4 -4,1 -14,0C-4,-1 -1,-4 0,-14Z"),
}

/** Position is a part of the screen, and size 1 is about 44dp wide. */
private class Placed(val motif: Motif, val x: Float, val y: Float, val size: Float, val turn: Float)

private val Pattern = listOf(
    Placed(Motif.HEART, 0.47f, 0.03f, 1.5f, -14f),
    Placed(Motif.SPARKLE, 0.60f, 0.075f, 0.7f, 10f),
    Placed(Motif.NODES, 0.80f, 0.05f, 1.7f, 12f),
    Placed(Motif.SPARKLE, 0.10f, 0.085f, 0.9f, 0f),
    Placed(Motif.NODES, 0.03f, 0.30f, 1.6f, -30f),
    Placed(Motif.HEART, 0.95f, 0.36f, 1.4f, 16f),
    Placed(Motif.SPARKLE, 0.12f, 0.50f, 0.8f, 0f),
    Placed(Motif.HEART, 0.05f, 0.76f, 1.9f, -18f),
    Placed(Motif.SPARKLE, 0.21f, 0.82f, 0.9f, 8f),
    Placed(Motif.NODES, 0.93f, 0.68f, 1.8f, 20f),
    Placed(Motif.SPARKLE, 0.78f, 0.80f, 1.1f, 0f),
    Placed(Motif.HEART, 0.88f, 0.94f, 2.0f, 12f),
    Placed(Motif.NODES, 0.30f, 0.96f, 1.5f, -8f),
)

/** Hearts, sparkles and joined nodes, faint enough to stay behind everything else. */
fun Modifier.nodePattern(color: Color) = drawWithCache {
    val paths = Motif.entries.associateWith { PathParser().parsePathString(it.data).toPath() }
    val dp = density
    val line = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    onDrawBehind {
        Pattern.forEach {
            withTransform({
                translate(size.width * it.x, size.height * it.y)
                rotate(it.turn, Offset.Zero)
                scale(it.size * dp, it.size * dp, Offset.Zero)
            }) { drawPath(paths.getValue(it.motif), color, style = line) }
        }
    }
}

/** Shows a message once, even if the screen is left while it is up. */
@Composable
fun ShowMessage(message: String?, snackbar: SnackbarHostState, onShown: (String) -> Unit) {
    LaunchedEffect(message) {
        if (message == null) return@LaunchedEffect
        try {
            snackbar.showSnackbar(message)
        } finally {
            onShown(message)
        }
    }
}

// Files never change once written, so a picture can be reused for as long as there is room.
private val pictures = object : LruCache<String, ImageBitmap>(64 * 1024 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
}

@Composable
private fun picture(file: File): ImageBitmap? {
    val image by produceState(pictures[file.path], file) {
        value = pictures[file.path] ?: withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(file.path)?.asImageBitmap()?.also { pictures.put(file.path, it) }
        }
    }
    return image
}

@Composable
fun NoteImage(file: File, description: String?, modifier: Modifier = Modifier) {
    val image = picture(file)
    val shown by animateFloatAsState(if (image == null) 0f else 1f)
    Box(modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surface)) {
        image?.let { Image(it, description, Modifier.fillMaxSize().graphicsLayer { alpha = shown }) }
    }
}

/** A profile picture, or the first letter of the name until there is one. */
@Composable
fun Avatar(file: File?, name: String, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        val image = file?.let { picture(it) }
        if (image != null) {
            Image(image, "$name's picture", Modifier.fillMaxSize())
        } else {
            Text(name.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.titleLarge, fontSize = (size.value * 0.42f).sp)
        }
    }
}
