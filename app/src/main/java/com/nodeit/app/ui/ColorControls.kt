package com.nodeit.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import android.graphics.Color as AndroidColor

private class NamedColor(val name: String, val value: Int)

private val InkPalette = listOf(
    NamedColor("Midnight", 0xFF22263A.toInt()),
    NamedColor("White", 0xFFFFFFFF.toInt()),
    NamedColor("Red", 0xFFE5383B.toInt()),
    NamedColor("Pink", 0xFFFF7EB6.toInt()),
    NamedColor("Orange", 0xFFFF8C32.toInt()),
    NamedColor("Yellow", 0xFFFFD23F.toInt()),
    NamedColor("Green", 0xFF2FA66A.toInt()),
    NamedColor("Blue", 0xFF3A86FF.toInt()),
    NamedColor("Purple", 0xFF8B5CF6.toInt()),
)

private val PagePalette = listOf(
    NamedColor("White", 0xFFFFFFFF.toInt()),
    NamedColor("Midnight", 0xFF22263A.toInt()),
    NamedColor("Blush", 0xFFFFD6E0.toInt()),
    NamedColor("Butter", 0xFFFFEFB0.toInt()),
    NamedColor("Mint", 0xFFCFF0DC.toInt()),
    NamedColor("Sky", 0xFFCFE4FF.toInt()),
    NamedColor("Lilac", 0xFFE2D6FF.toInt()),
)

@Composable
fun InkColors(selected: Int, onPick: (Int) -> Unit, onMore: (() -> Unit)?, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
        val rainbow = Brush.sweepGradient(HueColors)
        if (onMore != null) Swatch("More colours", rainbow, InkPalette.none { it.value == selected }, onMore)
        InkPalette.forEach { Swatch(it, selected, onPick) }
    }
}

@Composable
private fun Swatch(color: NamedColor, selected: Int, onPick: (Int) -> Unit) {
    val fill = Color(color.value)
    Swatch(color.name, Brush.linearGradient(listOf(fill, fill)), color.value == selected) { onPick(color.value) }
}

@Composable
private fun Swatch(name: String, fill: Brush, selected: Boolean, onClick: () -> Unit) {
    val ring = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = name
                this.selected = selected
            }
            .padding(4.dp)
            .border(3.dp, ring, CircleShape)
            .padding(6.dp)
            .background(fill, CircleShape)
            .border(1.dp, Color(0x33004042), CircleShape),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ColorSheet(color: Int, onPick: (Int) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            ColorSliders(color, onPick)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundSheet(
    color: Int,
    hasPhoto: Boolean,
    hasVideo: Boolean,
    onColor: (Int) -> Unit,
    onPickPhoto: () -> Unit,
    onMovePhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(
            Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Background", style = MaterialTheme.typography.titleLarge)
            Text("Change it any time. Your drawing stays.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(onPickPhoto) { Text(if (hasPhoto && !hasVideo) "Change photo" else "Choose a photo") }
                if (hasPhoto) {
                    if (!hasVideo) TextButton(onMovePhoto) { Text("Move") }
                    TextButton(onRemovePhoto) { Text("Remove") }
                }
            }
            if (!hasPhoto) {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    PagePalette.forEach { Swatch(it, color, onColor) }
                }
                ColorSliders(color, onColor)
            }
        }
    }
}

private val HueColors = List(7) { Color(AndroidColor.HSVToColor(floatArrayOf(it * 60f, 1f, 1f))) }

@Composable
private fun ColorSliders(color: Int, onPick: (Int) -> Unit) {
    // Hue is kept here because black, white and grey would otherwise lose it.
    var hsv by remember { mutableStateOf(color.toHsv()) }
    if (AndroidColor.HSVToColor(hsv) != color) hsv = color.toHsv()

    fun update(index: Int, value: Float) {
        hsv = hsv.copyOf().also { it[index] = value }
        onPick(AndroidColor.HSVToColor(hsv))
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().height(40.dp).background(Color(color), RoundedCornerShape(12.dp)))
        ColorSlider("Colour", hsv[0], 360f) { update(0, it) }
        ColorSlider("Strength", hsv[1], 1f) { update(1, it) }
        ColorSlider("Brightness", hsv[2], 1f) { update(2, it) }
    }
}

@Composable
private fun ColorSlider(label: String, value: Float, max: Float, onChange: (Float) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    if (max == 360f) {
        Box(Modifier.fillMaxWidth().height(8.dp).background(Brush.horizontalGradient(HueColors), CircleShape))
    }
    Slider(value, onChange, Modifier.semantics { contentDescription = label }, valueRange = 0f..max, colors = SliderDefaults.colors(inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant))
}

private fun Int.toHsv() = FloatArray(3).also { AndroidColor.colorToHSV(this, it) }
