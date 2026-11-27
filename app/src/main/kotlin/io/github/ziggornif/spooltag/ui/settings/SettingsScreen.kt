package io.github.ziggornif.spooltag.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
        state.info?.let { info ->
            val date = DateTimeFormatter.ofPattern("dd/MM/uuuu").withZone(ZoneId.systemDefault()).format(info.builtAt)
            Text("Base de matériaux du $date")
            Text("${info.materialCount} matériaux")
        }
        val sync = when (val outcome = state.outcome) {
            null -> "Aucune synchronisation"
            SyncOutcome.Updated -> "Base mise à jour"
            SyncOutcome.UpToDate -> "Base déjà à jour"
            SyncOutcome.Incompatible -> "Format de la nouvelle base incompatible. La base actuelle reste disponible."
            is SyncOutcome.Failed -> "Synchronisation échouée (${outcome.reason}). La base actuelle reste disponible."
        }
        Text(sync)
        Button(enabled = state.info != null && !state.refreshing, onClick = { scope.launch { model.refresh() } }) {
            Text(if (state.refreshing) "Actualisation…" else "Rafraîchir la base")
        }
        Text("${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}")
        if (BuildConfig.DEBUG) {
            TextButton(onClick = onRawRead) { Text("Lecture brute (debug)") }
        }
        Text("Licences — SpoolTag : MIT · Space Grotesk et Inter : SIL OFL 1.1")
        TextButton(onClick = { uriHandler.openUri("https://github.com/ziggornif/spooltag") }) {
            Text("Dépôt GitHub")
        }
    }
}
