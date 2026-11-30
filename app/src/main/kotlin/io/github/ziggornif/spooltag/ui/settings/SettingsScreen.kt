package io.github.ziggornif.spooltag.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.BuildConfig
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.data.SnapshotInfo
import io.github.ziggornif.spooltag.data.SyncOutcome
import io.github.ziggornif.spooltag.ui.UiText
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.dateFormat
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.launch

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
                info?.let { snapshotDateLabel(it, locale).asString() } ?: stringResource(R.string.settings_library),
                style = MaterialTheme.typography.titleMedium,
            )
            if (info != null) Text(pluralStringResource(R.plurals.settings_material_count, info.materialCount, formatNumber(info.materialCount, locale)), color = secondary)
            val (message, detail) = syncStatus(state.outcome)
            Text(message.asString(), color = secondary)
            detail?.let { Text(it.asString(), style = MaterialTheme.typography.bodySmall, color = secondary) }
            state.attemptedAt?.let {
                Text(lastAttemptLabel(it, locale).asString(), style = MaterialTheme.typography.bodySmall, color = secondary)
            }
            PillButton(
                if (state.refreshing) stringResource(R.string.settings_refreshing) else stringResource(R.string.settings_refresh),
                Modifier.fillMaxWidth(),
                enabled = info != null && !state.refreshing,
            ) { scope.launch { model.refresh() } }
        }
        val actions = ButtonDefaults.textButtonColors(contentColor = SpoolTagTheme.colors.accentText)
        SettingsCard {
            Text(stringResource(R.string.settings_version, stringResource(R.string.app_name), BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.settings_licenses), color = secondary)
            TextButton(
                onClick = { uriHandler.openUri("https://github.com/ziggornif/spooltag") },
                modifier = Modifier.heightIn(min = 48.dp),
                colors = actions,
            ) { Text(stringResource(R.string.settings_github)) }
        }
        if (BuildConfig.DEBUG) {
            SettingsCard {
                TextButton(onClick = onRawRead, modifier = Modifier.heightIn(min = 48.dp), colors = actions) {
                    Text(stringResource(R.string.settings_debug_read))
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

internal data class SyncStatus(val message: UiText, val detail: UiText? = null)

internal fun syncStatus(outcome: SyncOutcome?): SyncStatus = when (outcome) {
    null -> SyncStatus(UiText.Res(R.string.settings_no_sync))
    SyncOutcome.Updated -> SyncStatus(UiText.Res(R.string.settings_updated))
    SyncOutcome.UpToDate -> SyncStatus(UiText.Res(R.string.settings_up_to_date))
    SyncOutcome.Incompatible -> SyncStatus(UiText.Res(R.string.settings_incompatible))
    is SyncOutcome.Failed -> SyncStatus(
        UiText.Res(R.string.settings_sync_failed),
        outcome.reason.takeIf { it.isNotBlank() }?.let { UiText.Res(R.string.settings_sync_detail, it) },
    )
}

internal fun snapshotDateLabel(info: SnapshotInfo, locale: Locale, zone: ZoneId = ZoneId.systemDefault()): UiText {
    val date = dateFormat(locale, zone).format(info.lastModified)
    return UiText.Res(R.string.common_snapshot_date, date)
}

internal fun lastAttemptLabel(
    instant: Instant,
    locale: Locale,
    zone: ZoneId = ZoneId.systemDefault(),
    today: LocalDate = LocalDate.now(zone),
): UiText {
    val attempt = instant.atZone(zone)
    val time = attempt.format(if (locale.language == "fr") DateTimeFormatter.ofPattern("HH:mm")
        else DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
    if (attempt.toLocalDate() == today) return UiText.Res(R.string.settings_attempt_today, time)
    return UiText.Res(R.string.settings_attempt_date, dateFormat(locale, zone).format(instant), time)
}
