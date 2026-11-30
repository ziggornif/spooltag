package io.github.ziggornif.spooltag.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.ziggornif.spooltag.BuildConfig
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.data.GENERIC_MATERIAL_PREFIX
import io.github.ziggornif.spooltag.SpooltagApplication
import io.github.ziggornif.spooltag.data.SnapshotSync
import io.github.ziggornif.spooltag.draft.DraftSection
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.ui.components.TopBar
import io.github.ziggornif.spooltag.ui.debug.RawReadScreen
import io.github.ziggornif.spooltag.ui.draft.DraftScreen
import io.github.ziggornif.spooltag.ui.draft.DraftViewModel
import io.github.ziggornif.spooltag.ui.draft.SectionEditScreen
import io.github.ziggornif.spooltag.ui.draft.loadDraft
import io.github.ziggornif.spooltag.ui.home.HomeScreen
import io.github.ziggornif.spooltag.ui.home.HomeViewModel
import io.github.ziggornif.spooltag.ui.library.LibraryScreen
import io.github.ziggornif.spooltag.ui.library.LibraryViewModel
import io.github.ziggornif.spooltag.ui.nfc.NfcReaderController
import io.github.ziggornif.spooltag.ui.nfc.ScanScreen
import io.github.ziggornif.spooltag.ui.nfc.TagOperation
import io.github.ziggornif.spooltag.ui.nfc.TagOperationViewModel
import io.github.ziggornif.spooltag.ui.settings.SettingsScreen
import io.github.ziggornif.spooltag.ui.settings.SettingsViewModel
import io.github.ziggornif.spooltag.ui.tag.AuxEditScreen
import io.github.ziggornif.spooltag.ui.tag.TagDetailsScreen
import io.github.ziggornif.spooltag.ui.tag.TagFlow
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

private const val DRAFT_ROUTE = "draft/{materialSlug}?package={packageSlug}&reuse={reuse}"
private const val DRAFT_SECTION_ROUTE = "draft/section/{section}"
private const val LIBRARY_ROUTE = "library?query={query}"

@Composable
internal fun SpooltagApp(reader: NfcReaderController) {
    val context = LocalContext.current
    val application = context.applicationContext as SpooltagApplication
    val container = application.container
    val tagFlow = viewModel { TagFlow() }
    val homeModel = viewModel { HomeViewModel(application) }
    val lastSpoolStore = homeModel.lastSpoolStore
    var scanBusy by remember { mutableStateOf(false) }
    SpoolTagTheme {
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route ?: "home"
        Scaffold(
            topBar = { AppTopBar(route, backEnabled = !scanBusy, onBack = { nav.navigateUp() }) },
        ) { padding ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding)) {
                composable("home") {
                    val lastSpool by lastSpoolStore.spool.collectAsState()
                    val snapshotDate by produceState<Instant?>(null) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { application.databaseHolder.info().lastModified }.getOrNull()
                        }
                    }
                    HomeScreen(lastSpool, snapshotDate, Modifier.consumeWindowInsets(padding)) { nav.navigate(it) }
                }
                for (libraryRoute in listOf(LIBRARY_ROUTE, "library/reuse")) {
                    val isReuse = libraryRoute == "library/reuse"
                    val arguments = if (isReuse) emptyList() else listOf(
                        navArgument("query") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                    )
                    composable(libraryRoute, arguments = arguments) { libraryEntry ->
                        val model = viewModel {
                            LibraryViewModel(container.materials, initialQuery = libraryEntry.arguments?.getString("query").orEmpty())
                        }
                        LibraryScreen(
                            model,
                            onBack = { nav.navigateUp() },
                            modifier = Modifier.consumeWindowInsets(padding),
                        ) { material, pkg ->
                            val query = pkg?.let { "&package=${Uri.encode(it)}" }.orEmpty()
                            nav.navigate("draft/${Uri.encode(material)}?reuse=$isReuse$query")
                        }
                    }
                }
                for (draftRoute in listOf(DRAFT_ROUTE, DRAFT_SECTION_ROUTE)) {
                    val editingSection = draftRoute == DRAFT_SECTION_ROUTE
                    val arguments = if (editingSection) listOf(
                        navArgument("section") { type = NavType.StringType },
                    ) else listOf(
                        navArgument("materialSlug") { type = NavType.StringType },
                        navArgument("packageSlug") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("reuse") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    )
                    composable(draftRoute, arguments = arguments) { backStack ->
                        val owner = remember(backStack) {
                            if (editingSection) nav.getBackStackEntry(DRAFT_ROUTE) else backStack
                        }
                        val material = checkNotNull(owner.arguments?.getString("materialSlug"))
                        val pkg = owner.arguments?.getString("packageSlug")
                        val loaded by produceState<LoadDraft>(LoadDraft.Loading, material, pkg) {
                            value = try {
                                withContext(Dispatchers.IO) {
                                    LoadDraft.Ready(loadDraft(container.materials, container.spec, material, pkg))
                                }
                            } catch (_: NoSuchElementException) {
                                LoadDraft.Unavailable
                            } catch (_: android.database.SQLException) {
                                LoadDraft.Unavailable
                            }
                        }
                        Box(Modifier.fillMaxSize().consumeWindowInsets(padding)) {
                            when (val result = loaded) {
                                LoadDraft.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                                LoadDraft.Unavailable -> CenteredText(stringResource(R.string.draft_unavailable))
                                is LoadDraft.Ready -> {
                                    val model = viewModel(viewModelStoreOwner = owner) {
                                        DraftViewModel(
                                            result.draft,
                                            container.spec,
                                            manual = material.startsWith(GENERIC_MATERIAL_PREFIX),
                                        )
                                    }
                                    if (editingSection) {
                                        val section = DraftSection.valueOf(checkNotNull(backStack.arguments?.getString("section")))
                                        SectionEditScreen(model, section) { nav.navigateUp() }
                                    } else {
                                        DraftScreen(
                                            model,
                                            onBack = { nav.navigateUp() },
                                            onEdit = { nav.navigate("draft/section/${it.name}") },
                                        ) {
                                            container.draftStore.set(it)
                                            nav.navigate(if (owner.arguments?.getBoolean("reuse") == true) "scan/reuse" else "scan/write")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (BuildConfig.DEBUG) composable("debug") { backStack ->
                    RawReadScreen(reader, visible = entry == backStack, isCurrent = { nav.currentBackStackEntry == backStack },
                        onBack = { nav.navigateUp() })
                }
                for (operation in TagOperation.entries) {
                    val scanRoute = "scan/${operation.name.lowercase()}"
                    composable(scanRoute) { backStack ->
                        val draft by container.draftStore.draft.collectAsState()
                        val input = when (operation) {
                            TagOperation.AUX -> tagFlow.auxPatch
                            TagOperation.READ -> null
                            else -> draft?.current
                        }
                        val expected = when (operation) {
                            TagOperation.AUX -> tagFlow.details?.uidMsbFirst
                            TagOperation.REUSE -> tagFlow.reuseUid
                            else -> null
                        }
                        if ((operation != TagOperation.READ && input == null) ||
                            (operation in setOf(TagOperation.AUX, TagOperation.REUSE) && expected == null)
                        ) {
                            CenteredText(stringResource(R.string.scan_unavailable))
                        } else {
                            val model = viewModel {
                                TagOperationViewModel(
                                    operation, container.spec, input, expected, lastSpoolStore,
                                    auxSource = tagFlow.details.takeIf { operation == TagOperation.AUX },
                                )
                            }
                            ScanScreen(
                                model, reader, visible = entry == backStack,
                                isCurrent = { nav.currentBackStackEntry == backStack },
                                onRead = { content ->
                                    tagFlow.details = content
                                    nav.navigate("tag") { popUpTo("home") }
                                },
                                onReuse = { content ->
                                    tagFlow.selectForReuse(content)
                                    nav.navigate("scan/reuse") { popUpTo(scanRoute) { inclusive = true } }
                                },
                                onDone = { nav.popBackStack("home", false) },
                                onReadAgain = { nav.navigate("scan/read") { popUpTo("home") } },
                                onBusy = { scanBusy = it },
                                material = if (operation == TagOperation.AUX) {
                                    tagFlow.details?.record?.readMain()?.section
                                } else input,
                                materialLabel = if (operation == TagOperation.WRITE || operation == TagOperation.REUSE) {
                                    draft?.let { LocalResources.current.draftTemplateLabel(it, "material_name") }
                                } else null,
                                onCancel = { nav.navigateUp() },
                            )
                        }
                    }
                }
                composable("tag") {
                    val details = tagFlow.details
                    if (details == null) CenteredText(stringResource(R.string.tag_read_again))
                    else TagDetailsScreen(details, container.spec,
                        onAux = { nav.navigate("tag/aux") },
                        onReuse = {
                            tagFlow.selectForReuse(details)
                            nav.navigate("library/reuse")
                        },
                    )
                }
                composable("tag/aux") {
                    val details = tagFlow.details
                    if (details?.record?.aux == null) CenteredText(stringResource(R.string.tag_tracking_unavailable))
                    else AuxEditScreen(details, container.spec) { patch ->
                        tagFlow.auxPatch = patch
                        nav.navigate("scan/aux")
                    }
                }
                composable("settings") {
                    val model = viewModel {
                        val sync = SnapshotSync(application.databaseHolder, OkHttpClient())
                        SettingsViewModel(application.databaseHolder::info, sync::lastOutcome, sync::syncNow, sync::lastAttempt)
                    }
                    SettingsScreen(model) { nav.navigate("debug") }
                }
            }
        }
    }
}

@Composable
internal fun AppTopBar(route: String, backEnabled: Boolean, onBack: () -> Unit) {
    val title = when (route) {
        "tag" -> stringResource(R.string.tag_scanned_spool)
        "tag/aux" -> stringResource(R.string.tag_update_weight)
        "scan/write" -> stringResource(R.string.draft_write)
        "scan/read" -> stringResource(R.string.scan_read_title)
        "scan/reuse" -> stringResource(R.string.scan_reuse_title)
        "scan/aux" -> stringResource(R.string.tag_update_weight)
        "settings" -> stringResource(R.string.settings_title)
        "debug" -> stringResource(R.string.settings_debug_read)
        else -> null
    }
    if (title != null) {
        TopBar(title, onBack = onBack, backEnabled = backEnabled)
    }
}

private sealed interface LoadDraft {
    data object Loading : LoadDraft
    data object Unavailable : LoadDraft
    data class Ready(val draft: TagDraft) : LoadDraft
}

@Composable
private fun CenteredText(message: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(message) }
}

@Composable
internal fun ColorSwatch(hex: String?) {
    val digits = hex?.trim()?.removePrefix("#").orEmpty()
    val value = digits.takeIf { it.length == 6 || it.length == 8 }?.toLongOrNull(16)
    val color = when {
        value == null -> Color.Transparent
        digits.length == 6 -> Color(value or 0xFF000000)
        else -> Color((value ushr 8) or ((value and 0xFF) shl 24))
    }
    Box(Modifier.size(24.dp).background(color, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}
