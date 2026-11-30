package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.draft.withUnit
import kotlin.math.roundToInt

@Composable
internal fun FillMeter(used: Int, capacity: Int) {
    val locale = currentUiLocale()
    val fraction = if (capacity > 0) (used.toFloat() / capacity).coerceIn(0f, 1f) else 0f
    val percent = (fraction * 100).roundToInt()
    val bytes = pluralStringResource(R.plurals.draft_tag_bytes, used,
        formatNumber(used, locale), formatNumber(capacity, locale))
    val label = stringResource(R.string.draft_tag_fill, formatNumber(percent, locale).withUnit("%"))
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ProgressBar(
            progress = { fraction },
            modifier = Modifier.clearAndSetSemantics {
                contentDescription = bytes
                progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
            },
        )
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
