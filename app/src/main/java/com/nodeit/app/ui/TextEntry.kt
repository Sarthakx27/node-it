package com.nodeit.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nodeit.app.drawing.Stroke
import com.nodeit.app.drawing.TextFont

private const val MAX_LENGTH = 150

private fun TextFont.family() = FontFamily(Font(resource))

/** Covers the screen while the person types text for the page. */
@Composable
fun TextEntry(start: Stroke, onDone: (Stroke) -> Unit, onCancel: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(start.text, TextRange(start.text.length))) }
    var font by remember { mutableStateOf(start.font) }
    var color by remember { mutableIntStateOf(start.color) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BackHandler(onBack = onCancel)

    val ink = Color(color)
    // The text has to stay readable while typing, whatever its colour.
    val behind = if (ink.luminance() > 0.35f) Color(0xD9102A2B) else Color(0xEBF3F2F8)
    Column(
        Modifier.fillMaxSize().background(behind).clickable(enabled = false) {}.safeDrawingPadding().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button({ onDone(start.copy(text = value.text.trim(), font = font, color = color)) }, Modifier.align(Alignment.End)) { Text("Done") }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            BasicTextField(
                value, { if (it.text.length <= MAX_LENGTH) value = it },
                Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "Text for your note" },
                textStyle = TextStyle(ink, 44.sp, fontFamily = font.family(), textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.secondaryContainer),
            )
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextFont.entries.forEach {
                FilterChip(
                    font == it, { font = it }, { Text(it.label, fontFamily = it.family(), fontSize = 18.sp) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface),
                )
            }
        }
        InkColors(color, { color = it }, onMore = null)
    }
}
