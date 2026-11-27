package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun FillMeter(used: Int, capacity: Int) {
    val fraction = if (capacity > 0) (used.toFloat() / capacity).coerceIn(0f, 1f) else 0f
    val percent = (fraction * 100).roundToInt()
    Column(
        Modifier.clearAndSetSemantics {
            contentDescription = "Tag rempli à $percent %"
            progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            drawStopIndicator = {},
        )
        Text("$used / $capacity o · $percent %", style = MaterialTheme.typography.bodySmall)
    }
}
