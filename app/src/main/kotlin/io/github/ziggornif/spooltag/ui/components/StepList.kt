package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme

internal enum class StepState { Done, Active, Pending }

internal data class Step(val label: String, val state: StepState)

@Composable
internal fun StepList(steps: List<Step>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        steps.forEach { step ->
            val description = when (step.state) {
                StepState.Done -> stringResource(R.string.scan_step_done)
                StepState.Active -> stringResource(R.string.scan_step_active)
                StepState.Pending -> stringResource(R.string.scan_step_pending)
            }
            val accent = SpoolTagTheme.colors.accentText
            val secondary = MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.semantics(mergeDescendants = true) { stateDescription = description },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    when (step.state) {
                        StepState.Done -> {
                            val mid = Offset(size.width * 0.42f, size.height * 0.69f)
                            drawLine(accent, Offset(size.width * 0.15f, size.height * 0.43f), mid, 2.dp.toPx(), StrokeCap.Round)
                            drawLine(accent, mid, Offset(size.width * 0.85f, size.height * 0.25f), 2.dp.toPx(), StrokeCap.Round)
                        }
                        StepState.Active -> drawCircle(accent, radius = 5.dp.toPx())
                        StepState.Pending -> drawCircle(secondary, radius = 5.dp.toPx(), style = Stroke(1.dp.toPx()))
                    }
                }
                Text(
                    step.label,
                    color = when (step.state) {
                        StepState.Done -> MaterialTheme.colorScheme.onSurface
                        StepState.Active -> accent
                        StepState.Pending -> secondary
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
