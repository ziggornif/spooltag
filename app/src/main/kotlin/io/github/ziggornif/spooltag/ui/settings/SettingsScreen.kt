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
import io.github.ziggornif.spooltag.data.SnapshotInfo
import io.github.ziggornif.spooltag.data.SyncOutcome
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import kotlinx.coroutines.launch
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun SettingsScreen(model: SettingsViewModel, onRawRead: () -> Unit) {
    val locale = currentUiLocale()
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
            Text(
                info?.let { snapshotDateLabel(it) } ?: "Base de matériaux",
                style = MaterialTheme.typography.titleMedium,
            )
            if (info != null) Text("${formatNumber(info.materialCount, locale)} matériaux", color = secondary)
            val (message, detail) = syncStatus(state.outcome)
            Text(message, color = secondary)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = secondary) }
            state.attemptedAt?.let {
                Text(lastAttemptLabel(it), style = MaterialTheme.typography.bodySmall, color = secondary)
            }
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

internal data class SyncStatus(val message: String, val detail: String? = null)

internal fun syncStatus(outcome: SyncOutcome?): SyncStatus = when (outcome) {
    null -> SyncStatus("Aucune synchronisation")
    SyncOutcome.Updated -> SyncStatus("Base mise à jour")
    SyncOutcome.UpToDate -> SyncStatus("Base déjà à jour")
    SyncOutcome.Incompatible -> SyncStatus("Une nouvelle version de l’application est nécessaire pour cette base")
    is SyncOutcome.Failed -> SyncStatus(
        "Base en ligne indisponible pour le moment. La base embarquée reste utilisée.",
        outcome.reason.takeIf { it.isNotBlank() }?.let { "Détail : $it" },
    )
}

internal fun snapshotDateLabel(info: SnapshotInfo, zone: ZoneId = ZoneId.systemDefault()): String {
    val date = DateTimeFormatter.ofPattern("dd/MM/uuuu").withZone(zone).format(info.lastModified)
    return "Données du $date"
}

internal fun lastAttemptLabel(
    instant: Instant,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): String {
    val attempt = instant.atZone(zone)
    val pattern = if (attempt.toLocalDate() == today) "HH:mm" else "dd/MM/uuuu HH:mm"
    val date = attempt.format(DateTimeFormatter.ofPattern(pattern))
    return if (attempt.toLocalDate() == today) "Dernière tentative : aujourd’hui $date" else "Dernière tentative : $date"
}
