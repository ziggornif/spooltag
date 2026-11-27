package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun ProgressBar(progress: (() -> Float)? = null, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    if (progress == null) {
        LinearProgressIndicator(
            modifier = modifier.fillMaxWidth(),
            trackColor = track,
            gapSize = 0.dp,
        )
    } else {
        LinearProgressIndicator(
            progress = progress,
            modifier = modifier.fillMaxWidth(),
            trackColor = track,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}
