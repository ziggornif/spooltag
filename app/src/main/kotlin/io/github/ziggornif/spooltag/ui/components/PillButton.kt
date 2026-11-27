package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme

@Composable
internal fun PillButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            disabledContainerColor = SpoolTagTheme.colors.disabledContainer,
            disabledContentColor = SpoolTagTheme.colors.disabledContent,
        ),
    ) {
        Text(label)
    }
}
