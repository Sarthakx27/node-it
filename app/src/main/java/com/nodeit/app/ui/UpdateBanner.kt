package com.nodeit.app.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun UpdateBanner(update: UpdateViewModel) {
    val release = update.release ?: return
    val activity = LocalActivity.current ?: return
    val progress = update.progress
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Version ${release.versionName} is ready", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (update.failed) "The download didn't finish. Try again." else release.notes,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 3,
                )
            }
            if (progress == null) {
                TextButton(update::later) { Text("Later") }
                Button({ update.install(activity) }) { Text("Update") }
            } else {
                Text("${(progress * 100).roundToInt()}%", Modifier.padding(end = 12.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
