package com.nodeit.app.ui

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.nodeit.app.R
import com.nodeit.app.couple.Couple
import com.nodeit.app.drawing.DrawingView
import com.nodeit.app.drawing.Tool
import kotlin.math.roundToInt

private enum class Sheet { INK_COLOR, BACKGROUND }

@Composable
fun EditorScreen(editor: EditorViewModel, page: DrawingView, couple: Couple?) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) editor.setPhoto(uri)
    }

    ShowMessage(editor.message, snackbar) { if (editor.message == it) editor.message = null }
    BackHandler(enabled = editor.movingPhoto) { editor.movingPhoto = false }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(editor, onBackground = { sheet = Sheet.BACKGROUND })
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                if (editor.ready) Canvas(editor, page)
            }
            if (editor.movingPhoto) {
                MovePhotoBar(onDone = { editor.movingPhoto = false })
            } else {
                ToolPanel(editor, onMoreColors = { sheet = Sheet.INK_COLOR })
                SendRow(editor, couple)
            }
        }
        // At the top, so it never covers the Send button.
        SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter))
    }

    when (sheet) {
        Sheet.INK_COLOR -> ColorSheet(editor.color, onPick = editor::pickColor, onClose = { sheet = null })
        Sheet.BACKGROUND -> BackgroundSheet(
            color = editor.document.background.color,
            hasPhoto = editor.photo != null,
            hasVideo = editor.video != null,
            onColor = editor::setBackgroundColor,
            onPickPhoto = {
                sheet = null
                photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            },
            onMovePhoto = {
                sheet = null
                editor.movingPhoto = true
            },
            onRemovePhoto = editor::removePhoto,
            onClose = { sheet = null },
        )
        null -> Unit
    }
}

@Composable
private fun Canvas(editor: EditorViewModel, page: DrawingView) {
    val document = editor.document
    val photo = editor.photo
    val brush = editor.brush
    val movingPhoto = editor.movingPhoto
    val enabled = !editor.savingNote
    // After sending, a fresh page rises into place.
    val rise = remember { Animatable(0f) }
    LaunchedEffect(editor.notesFinished) {
        if (editor.notesFinished == 0) return@LaunchedEffect
        rise.snapTo(1f)
        rise.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
    }
    val video = editor.video
    if (video != null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            VideoPlayer(video, playing = !editor.cameraOpen, Modifier.aspectRatio(1f).clip(NoteShape))
        }
    }
    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = rise.value * size.height * 0.35f
                alpha = 1f - rise.value
            }
            .semantics { contentDescription = "Drawing page" },
        factory = {
            (page.parent as? ViewGroup)?.removeView(page)
            page
        },
        update = {
            it.isEnabled = enabled
            it.videoBehind = video != null
            it.show(document, photo, brush, movingPhoto)
        },
    )
}

@Composable
private fun TopBar(editor: EditorViewModel, onBackground: () -> Unit) {
    val enabled = editor.ready && !editor.movingPhoto && !editor.savingNote
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Node it", Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.headlineSmall)
        if (editor.video == null) ReplaySwitch(editor.withReplay, editor::changeReplay)
        BarIcon(R.drawable.ic_background, "Background", enabled, onBackground)
        BarIcon(R.drawable.ic_clear, "Clear drawing", enabled && editor.document.hasInk, editor::clearInk)
    }
}

@Composable
private fun ReplaySwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        checked = on,
        onCheckedChange = onChange,
        shape = CircleShape,
        color = if (on) colors.primary else Color.Transparent,
        contentColor = if (on) colors.onPrimary else colors.onBackground,
        border = BorderStroke(2.dp, colors.primary),
    ) {
        Row(Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
            Text(if (on) "Replay on" else "Replay off", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SendRow(editor: EditorViewModel, couple: Couple?) {
    val enabled = editor.ready && !editor.savingNote
    val canSend = enabled && editor.canSaveNote
    val size by animateFloatAsState(if (canSend) 1f else 0.9f, spring(dampingRatio = 0.5f))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(R.drawable.ic_undo, "Undo", enabled && editor.document.canUndo, editor::undo)
        BarIcon(R.drawable.ic_camera, "Camera", enabled) { editor.cameraOpen = true }
        Button(
            { editor.saveNote(couple) },
            Modifier.size(88.dp).graphicsLayer {
                scaleX = size
                scaleY = size
            },
            enabled = canSend,
            shape = CircleShape,
            border = BorderStroke(6.dp, MaterialTheme.colorScheme.outlineVariant),
            contentPadding = PaddingValues(0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                disabledContentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            ),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(painterResource(if (couple == null) R.drawable.ic_heart else R.drawable.ic_send), null)
                Text(if (couple == null) "Save" else "Send")
            }
        }
        BarIcon(R.drawable.ic_text, "Add text", enabled) { editor.startText(null) }
        BarIcon(R.drawable.ic_redo, "Redo", enabled && editor.document.canRedo, editor::redo)
    }
}

@Composable
fun BarIcon(@DrawableRes icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = IconButtonDefaults.filledIconButtonColors(
        contentColor = Color.White,
        disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
        disabledContentColor = Color.White.copy(alpha = 0.6f),
    )
    FilledIconButton(onClick, Modifier.size(48.dp), enabled, colors = colors) { Icon(painterResource(icon), label) }
}

@Composable
private fun MovePhotoBar(onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Drag to move the photo, pinch to resize it.",
            Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onBackground,
        )
        Button(onDone) { Text("Done") }
    }
}

@Composable
private fun ToolPanel(editor: EditorViewModel, onMoreColors: () -> Unit) {
    val erasing = editor.tool == Tool.ERASER
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(28.dp))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (editor.tool == Tool.TEXT) {
            Text(
                "Tap your text to change it, or an empty spot to add more. Drag to move it. Use two fingers to resize or turn it.",
                Modifier.height(84.dp).wrapContentHeight(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            BrushSliders(editor, erasing)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolButton(R.drawable.ic_pencil, "Pencil", editor.tool == Tool.PENCIL) { editor.tool = Tool.PENCIL }
            Spacer(Modifier.width(8.dp))
            ToolButton(R.drawable.ic_eraser, "Eraser", erasing) { editor.tool = Tool.ERASER }
            Spacer(Modifier.width(12.dp))
            InkColors(editor.color, editor::pickColor, onMoreColors, Modifier.weight(1f))
        }
    }
}

@Composable
private fun BrushSliders(editor: EditorViewModel, erasing: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (erasing) {
            LabeledSlider("Eraser size", editor.eraserWidth, 10f..240f, "${editor.eraserWidth.roundToInt()}") {
                editor.eraserWidth = it
            }
        } else {
            LabeledSlider("Pencil size", editor.pencilWidth, 2f..100f, "${editor.pencilWidth.roundToInt()}") {
                editor.pencilWidth = it
            }
        }
        // The row keeps its space while erasing, so the page does not jump when tools change.
        Box(Modifier.height(40.dp)) {
            if (!erasing) {
                LabeledSlider("Opacity", editor.opacity, 0.1f..1f, "${(editor.opacity * 100).roundToInt()}%") {
                    editor.opacity = it
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
) {
    Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(label, Modifier.width(88.dp), color = color, style = MaterialTheme.typography.labelLarge)
        Slider(
            value, onChange,
            Modifier.weight(1f).semantics { contentDescription = label },
            valueRange = range,
            colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant),
        )
        Text(valueText, Modifier.width(52.dp).padding(start = 12.dp), color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ToolButton(@DrawableRes icon: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    IconButton(
        onClick,
        Modifier.size(52.dp).clip(CircleShape).background(if (selected) colors.primary else Color.Transparent),
    ) {
        Icon(painterResource(icon), label, tint = if (selected) colors.onPrimary else colors.onBackground)
    }
}
