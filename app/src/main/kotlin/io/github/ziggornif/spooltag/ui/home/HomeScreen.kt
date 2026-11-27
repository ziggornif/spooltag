package io.github.ziggornif.spooltag.ui.home

import android.icu.text.RelativeDateTimeFormatter
import android.icu.util.ULocale
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.data.LastSpool
import io.github.ziggornif.spooltag.ui.brand.SpooltagLogo
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.components.SpoolSwatch
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeScreen(
    lastSpool: LastSpool? = null,
    snapshotDate: Instant? = null,
    modifier: Modifier = Modifier,
    navigate: (String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val openLibrary = {
        val trimmed = query.trim()
        navigate(if (trimmed.isEmpty()) "library" else "library?query=${Uri.encode(trimmed)}")
    }
    val colors = MaterialTheme.colorScheme
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { SpooltagLogo() },
                actions = {
                    IconButton(
                        onClick = { navigate("settings") },
                        modifier = Modifier.semantics { contentDescription = "Réglages" },
                    ) { SettingsIcon() }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ScanIllustration(Modifier.align(Alignment.CenterHorizontally))
                    Text("Scanner une bobine", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Approche le téléphone de la bobine",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    PillButton("Scanner", Modifier.fillMaxWidth()) { navigate("scan/read") }
                }
            }
            Surface(shape = MaterialTheme.shapes.large) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Écrire une nouvelle bobine", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Rechercher un filament") },
                        shape = MaterialTheme.shapes.small,
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedLabelColor = SpoolTagTheme.colors.accentText,
                            focusedBorderColor = SpoolTagTheme.colors.accentText,
                            cursorColor = SpoolTagTheme.colors.accentText,
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { openLibrary() }),
                        trailingIcon = {
                            IconButton(onClick = openLibrary, modifier = Modifier.semantics {
                                contentDescription = "Ouvrir la bibliothèque"
                            }) { SearchIcon() }
                        },
                    )
                }
            }
            if (lastSpool != null) {
                Text("Dernière bobine lue", style = MaterialTheme.typography.labelSmall)
                LastSpoolRow(lastSpool) { navigate("scan/read") }
            }
            snapshotDate?.let {
                val date = DateTimeFormatter.ofPattern("dd/MM/uuuu").withZone(ZoneId.systemDefault()).format(it)
                Text(
                    "Base de matériaux du $date",
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LastSpoolRow(spool: LastSpool, onClick: () -> Unit) {
    val rgba = spool.color?.takeIf { it.length == 8 }?.toLongOrNull(16)
    val color = rgba?.let { Color((it ushr 8) or ((it and 0xFF) shl 24)) }
    val relativeTime = frenchRelativeTime(spool.readAtMillis)
    val details = listOfNotNull(spool.brand, relativeTime).joinToString(" · ")
    Surface(onClick = onClick, shape = MaterialTheme.shapes.large) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpoolSwatch(color, 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(spool.materialName ?: "Bobine sans nom", style = MaterialTheme.typography.titleMedium)
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val remaining = spool.remainingGrams
                val total = spool.totalGrams
                if (remaining != null && total != null && total > 0) {
                    Text("${formatNumber(remaining)} g restants", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { (remaining / total).coerceIn(0.0, 1.0).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
        }
    }
}

private fun frenchRelativeTime(readAtMillis: Long): String {
    val minutes = (System.currentTimeMillis() - readAtMillis).coerceAtLeast(0) / 60_000
    val (amount, unit) = when {
        minutes == 0L -> return "À l’instant"
        minutes < 60 -> minutes to RelativeDateTimeFormatter.RelativeUnit.MINUTES
        minutes < 1_440 -> minutes / 60 to RelativeDateTimeFormatter.RelativeUnit.HOURS
        minutes < 43_200 -> minutes / 1_440 to RelativeDateTimeFormatter.RelativeUnit.DAYS
        minutes < 525_600 -> minutes / 43_200 to RelativeDateTimeFormatter.RelativeUnit.MONTHS
        else -> minutes / 525_600 to RelativeDateTimeFormatter.RelativeUnit.YEARS
    }
    return RelativeDateTimeFormatter.getInstance(ULocale.FRENCH)
        .format(amount.toDouble(), RelativeDateTimeFormatter.Direction.LAST, unit)
}

@Composable
private fun ScanIllustration(modifier: Modifier) {
    val accent = SpoolTagTheme.colors.accentText
    val colors = MaterialTheme.colorScheme
    Canvas(modifier.size(96.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(colors.surfaceVariant)
        drawCircle(accent, radius = size.width * .34f, style = stroke)
        drawCircle(accent, radius = size.width * .12f, style = stroke)
        drawArc(accent, 210f, 100f, false, Offset(size.width * .23f, size.height * .23f),
            Size(size.width * .54f, size.height * .54f), style = stroke)
    }
}

@Composable
private fun SettingsIcon() {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(24.dp)) {
        val unit = size.width / 24
        val stroke = Stroke(2 * unit)
        drawCircle(ink, radius = 7 * unit, style = stroke)
        drawCircle(ink, radius = 2 * unit, style = stroke)
        for (tooth in 0 until 8) {
            val angle = tooth * Math.PI / 4
            val direction = Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
            drawLine(ink, center + direction * (7 * unit), center + direction * (10 * unit), 2 * unit, StrokeCap.Round)
        }
    }
}

@Composable
private fun SearchIcon() {
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(Modifier.size(24.dp)) {
        val unit = size.width / 24
        drawCircle(ink, 6 * unit, Offset(10 * unit, 10 * unit), style = Stroke(2 * unit))
        drawLine(ink, Offset(14.5f * unit, 14.5f * unit), Offset(20 * unit, 20 * unit), 2 * unit, StrokeCap.Round)
    }
}
