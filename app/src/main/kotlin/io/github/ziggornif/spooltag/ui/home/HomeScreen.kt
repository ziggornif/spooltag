package io.github.ziggornif.spooltag.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.ziggornif.spooltag.ui.brand.SpooltagLogo

@Composable
fun HomeScreen(navigate: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        SpooltagLogo(Modifier.align(Alignment.CenterHorizontally))
        Button(onClick = { navigate("library") }, modifier = Modifier.fillMaxWidth()) {
            Text("Écrire une bobine")
        }
        OutlinedButton(onClick = { navigate("scan/read") }, modifier = Modifier.fillMaxWidth()) {
            Text("Lire un tag")
        }
        OutlinedButton(onClick = { navigate("settings") }, modifier = Modifier.fillMaxWidth()) {
            Text("Réglages")
        }
        TextButton(onClick = { navigate("debug") }) { Text("Lecture brute (debug)") }
    }
}
