package io.github.ziggornif.spooltag.ui

import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.ziggornif.spooltag.SpooltagApplication
import io.github.ziggornif.spooltag.draft.TagDraft
import io.github.ziggornif.spooltag.ui.debug.RawReadScreen
import io.github.ziggornif.spooltag.ui.draft.DraftScreen
import io.github.ziggornif.spooltag.ui.draft.DraftViewModel
import io.github.ziggornif.spooltag.ui.draft.loadDraft
import io.github.ziggornif.spooltag.ui.home.HomeScreen
import io.github.ziggornif.spooltag.ui.library.LibraryScreen
import io.github.ziggornif.spooltag.ui.library.LibraryViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DRAFT_ROUTE = "draft/{materialSlug}?package={packageSlug}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpooltagApp() {
    val context = LocalContext.current
    val container = (context.applicationContext as SpooltagApplication).container
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= 31 && dark -> dynamicDarkColorScheme(context)
        Build.VERSION.SDK_INT >= 31 -> dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = colors) {
        val nav = rememberNavController()
        val entry by nav.currentBackStackEntryAsState()
        val route = entry?.destination?.route ?: "home"
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(when (route) {
                            "library" -> "Bibliothèque"
                            DRAFT_ROUTE -> "Vérifier la bobine"
                            "scan/write" -> "Écrire sur un tag"
                            "scan/read" -> "Lire un tag"
                            "settings" -> "Réglages"
                            "debug" -> "Lecture brute (debug)"
                            else -> "spooltag"
                        })
                    },
                    navigationIcon = {
                        if (route != "home") TextButton(onClick = { nav.navigateUp() }) { Text("Retour") }
                    },
                )
            },
        ) { padding ->
            NavHost(nav, startDestination = "home", modifier = Modifier.padding(padding)) {
                composable("home") { HomeScreen { nav.navigate(it) } }
                composable("library") {
                    val model = viewModel { LibraryViewModel(container.materials) }
                    LibraryScreen(model) { material, pkg ->
                        val query = pkg?.let { "?package=${Uri.encode(it)}" }.orEmpty()
                        nav.navigate("draft/${Uri.encode(material)}$query")
                    }
                }
                composable(
                    DRAFT_ROUTE,
                    arguments = listOf(
                        navArgument("materialSlug") { type = NavType.StringType },
                        navArgument("packageSlug") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { backStack ->
                    val material = checkNotNull(backStack.arguments?.getString("materialSlug"))
                    val pkg = backStack.arguments?.getString("packageSlug")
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
                    when (val result = loaded) {
                        LoadDraft.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                        LoadDraft.Unavailable -> CenteredText("Brouillon indisponible")
                        is LoadDraft.Ready -> {
                            val model = viewModel { DraftViewModel(result.draft, container.spec) }
                            DraftScreen(model) {
                                container.draftStore.set(it)
                                nav.navigate("scan/write")
                            }
                        }
                    }
                }
                composable("debug") {
                    val activity = LocalActivity.current as ComponentActivity
                    RawReadScreen(activity, onBack = { nav.navigateUp() })
                }
                listOf("scan/write", "scan/read", "settings").forEach { placeholder ->
                    composable(placeholder) { CenteredText("Bientôt") }
                }
            }
        }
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
