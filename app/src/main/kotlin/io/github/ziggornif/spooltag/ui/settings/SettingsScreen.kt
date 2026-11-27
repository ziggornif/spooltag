package io.github.ziggornif.spooltag.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.BuildConfig
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.data.SyncOutcome
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun SettingsScreen(model: SettingsViewModel, onRawRead: () -> Unit) {
    val state by model.state.collectAsState()
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(model) { model.load() }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant
        SettingsCard {
            val info = state.info
            val date = info?.let {
                DateTimeFormatter.ofPattern("dd/MM/uuuu").withZone(ZoneId.systemDefault()).format(it.builtAt)
            }
            Text(
                date?.let { "Base de matériaux du $it" } ?: "Base de matériaux",
                style = MaterialTheme.typography.titleMedium,
            )
            if (info != null) Text("${info.materialCount} matériaux", color = secondary)
            val sync = when (val outcome = state.outcome) {
                null -> "Aucune synchronisation"
                SyncOutcome.Updated -> "Base mise à jour"
                SyncOutcome.UpToDate -> "Base déjà à jour"
                SyncOutcome.Incompatible -> "Format de la nouvelle base incompatible. La base actuelle reste disponible."
                is SyncOutcome.Failed -> "Synchronisation échouée (${outcome.reason}). La base actuelle reste disponible."
            }
            Text(sync, color = secondary)
            PillButton(
                if (state.refreshing) "Actualisation…" else "Rafraîchir la base",
                Modifier.fillMaxWidth(),
                enabled = info != null && !state.refreshing,
            ) { scope.launch { model.refresh() } }
        }
        val actions = ButtonDefaults.textButtonColors(contentColor = SpoolTagTheme.colors.accentText)
        SettingsCard {
            Text("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleMedium)
            Text("Licences — SpoolTag : MIT · Space Grotesk et Inter : SIL OFL 1.1", color = secondary)
            TextButton(
                onClick = { uriHandler.openUri("https://github.com/ziggornif/spooltag") },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = actions,
            ) { Text("Dépôt GitHub") }
        }
        if (BuildConfig.DEBUG) {
            SettingsCard {
                TextButton(onClick = onRawRead, modifier = Modifier.heightIn(min = 48.dp), colors = actions) {
                    Text("Lecture brute (debug)")
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}
