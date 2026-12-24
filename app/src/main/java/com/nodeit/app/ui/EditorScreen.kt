package com.nodeit.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
fun EditorScreen(editor: EditorViewModel, couple: Couple?) {
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) editor.setPhoto(uri)
    }

    LaunchedEffect(editor.message) {
        val message = editor.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        editor.message = null
    }
    BackHandler(enabled = editor.movingPhoto) { editor.movingPhoto = false }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TopBar(editor, couple, onBackground = { sheet = Sheet.BACKGROUND })
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                if (editor.ready) Canvas(editor)
            }
            if (editor.movingPhoto) {
                MovePhotoBar(onDone = { editor.movingPhoto = false })
            } else {
                ToolPanel(editor, onMoreColors = { sheet = Sheet.INK_COLOR })
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }

    when (sheet) {
        Sheet.INK_COLOR -> ColorSheet(editor.color, onPick = editor::pickColor, onClose = { sheet = null })
        Sheet.BACKGROUND -> BackgroundSheet(
            color = editor.document.background.color,
            hasPhoto = editor.photo != null,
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
private fun Canvas(editor: EditorViewModel) {
    val document = editor.document
    val photo = editor.photo
    val brush = editor.brush
    val movingPhoto = editor.movingPhoto
    val enabled = !editor.savingNote
    AndroidView(
        modifier = Modifier.fillMaxSize().semantics { contentDescription = "Drawing page" },
        factory = { DrawingView(it, editor::addStroke, editor::movePhoto) },
        update = {
            it.isEnabled = enabled
            it.show(document, photo, brush, movingPhoto)
        },
    )
}

@Composable
private fun TopBar(editor: EditorViewModel, couple: Couple?, onBackground: () -> Unit) {
    val enabled = editor.ready && !editor.movingPhoto && !editor.savingNote
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(R.drawable.ic_undo, "Undo", enabled && editor.document.canUndo, editor::undo)
        BarIcon(R.drawable.ic_redo, "Redo", enabled && editor.document.canRedo, editor::redo)
        Spacer(Modifier.weight(1f))
        BarIcon(R.drawable.ic_clear, "Clear drawing", enabled && editor.document.hasInk, editor::clearInk)
        BarIcon(R.drawable.ic_background, "Background", enabled, onBackground)
        Spacer(Modifier.width(8.dp))
        Button({ editor.saveNote(couple) }, enabled = enabled && editor.canSaveNote) {
            Text(if (couple == null) "Save" else "Send")
        }
    }
}

@Composable
private fun BarIcon(@DrawableRes icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick, enabled = enabled) { Icon(painterResource(icon), label) }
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
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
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
        Box(Modifier.height(48.dp)) {
            if (!erasing) {
                LabeledSlider("Opacity", editor.opacity, 0.1f..1f, "${(editor.opacity * 100).roundToInt()}%") {
                    editor.opacity = it
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolButton(R.drawable.ic_pencil, "Pencil", !erasing) { editor.tool = Tool.PENCIL }
            Spacer(Modifier.width(8.dp))
            ToolButton(R.drawable.ic_eraser, "Eraser", erasing) { editor.tool = Tool.ERASER }
            Spacer(Modifier.width(12.dp))
            InkColors(editor.color, editor::pickColor, onMoreColors, Modifier.weight(1f))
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
    Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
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
