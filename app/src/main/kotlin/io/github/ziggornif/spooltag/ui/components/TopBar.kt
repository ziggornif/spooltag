package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TopBar(
    title: String,
    onBack: (() -> Unit)?,
    close: Boolean = false,
    backEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            if (onBack != null) {
                val description = if (close) stringResource(R.string.common_close) else stringResource(R.string.common_back)
                val ink = MaterialTheme.colorScheme.onSurface
                IconButton(
                    onClick = onBack,
                    enabled = backEnabled,
                    modifier = Modifier.semantics { contentDescription = description },
                ) {
                    Canvas(Modifier.size(24.dp)) {
                        val unit = size.width / 24
                        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
                            drawLine(ink, Offset(x1 * unit, y1 * unit), Offset(x2 * unit, y2 * unit), 2 * unit, StrokeCap.Round)
                        }
                        if (close) {
                            line(6f, 6f, 18f, 18f)
                            line(18f, 6f, 6f, 18f)
                        } else {
                            line(5f, 12f, 19f, 12f)
                            line(5f, 12f, 12f, 5f)
                            line(5f, 12f, 12f, 19f)
                        }
                    }
                }
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}
