package com.nodeit.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.util.Log
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.io.File
import java.io.IOException

/** Plays a video in a loop, cropped to fill the space. It pauses while the app is in the background. */
@Composable
fun VideoPlayer(file: File, playing: Boolean, modifier: Modifier = Modifier) {
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val shouldPlay = playing && resumed
    key(file) {
        AndroidView({ VideoView(it, file) }, modifier, update = { it.setPlaying(shouldPlay) })
    }
}

@SuppressLint("ViewConstructor")
private class VideoView(context: Context, private val file: File) : TextureView(context), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var prepared = false
    private var playing = false

    init {
        // Until the first frame is ready, the picture behind this view shows through.
        isOpaque = false
        surfaceTextureListener = this
    }

    fun setPlaying(play: Boolean) {
        playing = play
        if (prepared) apply()
    }

    private fun apply() {
        if (playing) player?.start() else player?.pause()
    }

    override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
        val newPlayer = MediaPlayer()
        player = newPlayer
        try {
            newPlayer.setSurface(Surface(texture))
            newPlayer.setDataSource(file.path)
            newPlayer.isLooping = true
            newPlayer.setOnPreparedListener {
                prepared = true
                crop()
                apply()
            }
            newPlayer.setOnErrorListener { _, what, extra ->
                Log.w("VideoPlayer", "Playing failed: $what, $extra")
                prepared = false
                true
            }
            newPlayer.prepareAsync()
        } catch (e: IOException) {
            Log.w("VideoPlayer", "Could not open the video", e)
        }
    }

    /** The view stretches the video to its own shape, so this undoes that and cuts off the longer side. */
    private fun crop() {
        val video = player ?: return
        if (video.videoWidth == 0 || video.videoHeight == 0 || width == 0 || height == 0) return
        val shape = video.videoWidth.toFloat() / video.videoHeight / (width.toFloat() / height)
        setTransform(Matrix().apply { setScale(maxOf(1f, shape), maxOf(1f, 1 / shape), width / 2f, height / 2f) })
    }

    override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = crop()

    override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
        player?.release()
        player = null
        prepared = false
        return true
    }

    override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
}
