package com.nodeit.app.ui

import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.util.Rational
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nodeit.app.R
import kotlinx.coroutines.CancellationException
import java.io.File

private const val HOLD_MS = 300L
private const val MAX_VIDEO_MS = 10_000L
// About 2.5 MB for the longest video, so that free storage lasts.
private const val VIDEO_BITS_PER_SECOND = 2_000_000

/** Takes a photo with a tap and a short video while the button is held. Both are square, like a note. */
@Composable
fun CameraScreen(onPhoto: (File) -> Unit, onVideo: (File) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(context.has(CAMERA)) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { allowed = context.has(CAMERA) }
    LaunchedEffect(Unit) { if (!allowed || !context.has(RECORD_AUDIO)) ask.launch(arrayOf(CAMERA, RECORD_AUDIO)) }
    // The person may come back from the settings.
    LifecycleResumeEffect(Unit) {
        allowed = context.has(CAMERA)
        onPauseOrDispose {}
    }
    BackHandler(onBack = onClose)

    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize().background(colors.secondaryContainer).nodePattern(colors.primary.copy(alpha = 0.22f))
            .clickable(enabled = false) {}.safeDrawingPadding(),
    ) {
        if (allowed) {
            Viewfinder(onPhoto, onVideo, onClose)
        } else {
            NoAccess(onClose) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }
        }
    }
}

private fun Context.has(permission: String) = checkSelfPermission(permission) == PERMISSION_GRANTED

@Composable
private fun NoAccess(onClose: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("To take photos and videos, let Node it use your camera.", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Button(onSettings) { Text("Open settings") }
        Button(onClose) { Text("Go back") }
    }
}

@Composable
private fun Viewfinder(onPhoto: (File) -> Unit, onVideo: (File) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val snackbar = remember { SnackbarHostState() }
    val session = remember { CameraSession(context, onPhoto, onVideo) }
    val view = remember {
        PreviewView(context).apply {
            // The other mode can't be given rounded corners.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            session.preview.surfaceProvider = surfaceProvider
        }
    }
    ShowMessage(session.message, snackbar) { if (session.message == it) session.message = null }
    LaunchedEffect(session.front) { session.start(owner) }
    DisposableEffect(Unit) { onDispose { session.close() } }

    Box(Modifier.fillMaxSize()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(12.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BarIcon(R.drawable.ic_close, "Close camera", !session.recording, onClose)
                Spacer(Modifier.weight(1f))
                if (session.hasFlash) {
                    val icon = if (session.flash) R.drawable.ic_flash_on else R.drawable.ic_flash_off
                    BarIcon(icon, if (session.flash) "Turn flash off" else "Turn flash on", !session.recording) { session.flash = !session.flash }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                AndroidView({ view }, Modifier.aspectRatio(1f).clip(NoteShape).background(Color.Black))
            }
            Text(
                if (session.recording) "Let go to stop" else "Tap for a photo, hold for a video",
                Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.size(48.dp))
                Shutter(session)
                BarIcon(R.drawable.ic_flip, "Switch camera", !session.recording) { session.front = !session.front }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun Shutter(session: CameraSession) {
    val pink = MaterialTheme.colorScheme.secondary
    val teal = MaterialTheme.colorScheme.primary
    Canvas(
        Modifier.size(96.dp)
            .semantics {
                contentDescription = "Take a photo. Hold for a video."
                onClick {
                    session.takePhoto()
                    true
                }
            }
            .pointerInput(session) {
                awaitEachGesture {
                    awaitFirstDown()
                    try {
                        if (withTimeout(HOLD_MS) { waitForUpOrCancellation() } != null) session.takePhoto()
                    } catch (_: PointerEventTimeoutCancellationException) {
                        session.startVideo()
                        // The finger may slide off the button without ending the video.
                        do {
                            val pressed = awaitPointerEvent().changes.any { it.pressed }
                        } while (pressed)
                        session.stopVideo()
                    }
                }
            },
    ) {
        val ring = 8.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.5f), size.minDimension / 2 - ring / 2, style = Stroke(ring))
        drawCircle(if (session.recording) pink else Color.White, size.minDimension / 2 - ring * if (session.recording) 2.4f else 1.4f)
        if (session.recording) {
            drawArc(
                pink, -90f, 360 * session.progress, useCenter = false,
                Offset(ring / 2, ring / 2), Size(size.width - ring, size.height - ring),
                style = Stroke(ring, cap = StrokeCap.Round),
            )
        } else {
            drawCircle(teal, size.minDimension / 2 - ring * 1.9f, style = Stroke(ring / 4))
        }
    }
}

private class CameraSession(private val context: Context, private val onPhoto: (File) -> Unit, private val onVideo: (File) -> Unit) {
    val preview = Preview.Builder().build()
    private val photos = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
    private val videos = VideoCapture.Builder(
        Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)))
            .setTargetVideoEncodingBitRate(VIDEO_BITS_PER_SECOND)
            .build(),
    ).setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).build()
    private val folder = File(context.cacheDir, "camera").apply { mkdirs() }

    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var active: Recording? = null
    private var takingPhoto = false
    private var closed = false

    var front by mutableStateOf(false)
    var flash by mutableStateOf(false)
    var hasFlash by mutableStateOf(false)
        private set
    var recording by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var message by mutableStateOf<String?>(null)

    suspend fun start(owner: LifecycleOwner) {
        try {
            val cameras = ProcessCameraProvider.awaitInstance(context)
            provider = cameras
            cameras.unbindAll()
            // One square view for all three, so the result shows exactly what the screen showed.
            val square = ViewPort.Builder(Rational(1, 1), Surface.ROTATION_0).build()
            val uses = UseCaseGroup.Builder().setViewPort(square).addUseCase(preview).addUseCase(photos).addUseCase(videos).build()
            val side = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            val started = cameras.bindToLifecycle(owner, side, uses)
            camera = started
            hasFlash = started.cameraInfo.hasFlashUnit()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CameraScreen", "The camera did not start", e)
            message = "The camera couldn't be started. Close other camera apps and try again."
        }
    }

    fun takePhoto() {
        if (camera == null || takingPhoto || recording) return
        takingPhoto = true
        val file = File(folder, "photo.jpg")
        val likeAMirror = ImageCapture.Metadata().apply { isReversedHorizontal = front }
        photos.flashMode = if (flash && hasFlash) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        photos.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).setMetadata(likeAMirror).build(),
            context.mainExecutor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                    takingPhoto = false
                    if (!closed) onPhoto(file)
                }

                override fun onError(e: ImageCaptureException) {
                    Log.e("CameraScreen", "Taking a photo failed", e)
                    takingPhoto = false
                    message = "That photo didn't work. Try again."
                }
            },
        )
    }

    @SuppressLint("MissingPermission")
    fun startVideo() {
        if (camera == null || takingPhoto || recording) return
        val file = File(folder, "video.mp4")
        val options = FileOutputOptions.Builder(file).setDurationLimitMillis(MAX_VIDEO_MS).build()
        val pending = videos.output.prepareRecording(context, options)
        if (context.has(RECORD_AUDIO)) pending.withAudioEnabled()
        recording = true
        progress = 0f
        if (flash && hasFlash) camera?.cameraControl?.enableTorch(true)
        active = pending.start(context.mainExecutor) { event ->
            progress = event.recordingStats.recordedDurationNanos / 1_000_000f / MAX_VIDEO_MS
            if (event is VideoRecordEvent.Finalize) finish(event, file)
        }
    }

    fun stopVideo() {
        active?.stop()
    }

    private fun finish(event: VideoRecordEvent.Finalize, file: File) {
        recording = false
        active = null
        if (closed) return
        camera?.cameraControl?.enableTorch(false)
        when (event.error) {
            VideoRecordEvent.Finalize.ERROR_NONE, VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED -> onVideo(file)
            VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA -> message = "Hold the button a little longer for a video."
            else -> {
                Log.e("CameraScreen", "Recording failed: ${event.error}", event.cause)
                message = "That video didn't work. Try again."
            }
        }
    }

    fun close() {
        closed = true
        active?.stop()
        provider?.unbindAll()
    }
}
