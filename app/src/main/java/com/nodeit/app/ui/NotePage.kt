package com.nodeit.app.ui

import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nodeit.app.R
import com.nodeit.app.drawing.PAGE_SIZE
import com.nodeit.app.drawing.Replay
import com.nodeit.app.drawing.readReplay
import com.nodeit.app.history.SavedNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A large note. When it comes into view it is drawn stroke by stroke; a tap skips that or plays it again. */
@Composable
fun NotePage(note: SavedNote, inView: Boolean, description: String) {
    val file = note.replay
    var playing by remember(inView) { mutableStateOf(inView && file != null) }
    var replay by remember { mutableStateOf<Replay?>(null) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(playing) {
        if (!playing || file == null) return@LaunchedEffect
        progress.snapTo(0f)
        val loaded = replay ?: withContext(Dispatchers.IO) { load(file) }
        replay = loaded
        if (loaded != null) progress.animateTo(1f, tween(loaded.durationMs, easing = LinearEasing))
        playing = false
    }

    val label = if (playing) "Skip to the finished note" else "Play the drawing"
    Box(Modifier.clickable(enabled = file != null, onClickLabel = label) { playing = !playing }) {
        NoteImage(note.picture, description)
        if (playing) {
            val blank = MaterialTheme.colorScheme.surface
            Canvas(Modifier.matchParentSize()) {
                drawRect(blank)
                val current = replay ?: return@Canvas
                scale(size.width / PAGE_SIZE, Offset.Zero) {
                    drawIntoCanvas { current.draw(it.nativeCanvas, progress.value) }
                }
            }
        } else if (file != null) {
            Icon(
                painterResource(R.drawable.ic_play),
                contentDescription = null,
                Modifier.align(Alignment.BottomEnd).padding(16.dp).size(40.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary).padding(8.dp),
                tint = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

private fun load(file: File): Replay? = try {
    readReplay(file)
} catch (e: Exception) {
    Log.w("NotePage", "Could not read a replay", e)
    null
}
