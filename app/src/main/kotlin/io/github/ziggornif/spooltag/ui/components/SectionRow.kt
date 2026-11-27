package io.github.ziggornif.spooltag.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import io.github.ziggornif.spooltag.ui.draft.formatNumber

@Composable
internal fun SectionRow(title: String, summary: String, modifiedCount: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (summary.isNotBlank()) {
                    Text(summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (modifiedCount > 0) {
                    Text(
                        if (modifiedCount == 1) "1 champ modifié" else "${formatNumber(modifiedCount)} champs modifiés",
                        color = SpoolTagTheme.colors.accentText,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text("Modifier", color = SpoolTagTheme.colors.accentText, style = MaterialTheme.typography.labelLarge)
        }
    }
}
