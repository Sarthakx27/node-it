package com.nodeit.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.nodeit.app.R
import com.nodeit.app.couple.MAX_TEXT_LENGTH
import com.nodeit.app.history.SavedText

@Composable
fun ReplyBar(partnerName: String, onSend: (String) -> Unit, modifier: Modifier = Modifier) {
    var text by rememberSaveable { mutableStateOf("") }
    TextField(
        text, { text = it.take(MAX_TEXT_LENGTH) }, modifier,
        placeholder = { Text("Message $partnerName…", maxLines = 1) },
        trailingIcon = {
            IconButton({
                onSend(text.trim())
                text = ""
            }, enabled = text.isNotBlank()) { Icon(painterResource(R.drawable.ic_send), "Send message") }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        maxLines = 4,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTrailingIconColor = MaterialTheme.colorScheme.primary,
            unfocusedTrailingIconColor = MaterialTheme.colorScheme.primary,
        ),
    )
}

@Composable
fun TextBubble(text: SavedText, time: String) {
    val colors = MaterialTheme.colorScheme
    val color = if (text.fromPartner) colors.secondary else colors.primary
    Surface(shape = RoundedCornerShape(20.dp), color = color.copy(alpha = 0.14f).compositeOver(colors.surface)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(text.body, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (text.sent) time else "$time · Sending",
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
