package io.github.ziggornif.spooltag.ui.tag

import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.nfc.parseTagPassword
import io.github.ziggornif.spooltag.ui.theme.SpoolTagTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PasswordDialog(onDismiss: () -> Unit, onSubmit: (String) -> Boolean) {
    val password = remember { TextFieldState() }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text("Mot de passe d’écriture") },
        text = {
            OutlinedSecureTextField(
                state = password,
                label = { Text("8 caractères hexadécimaux") },
                supportingText = { Text("Saisis le code imprimé sur la bobine, dans l’ordre indiqué.") },
                textObfuscationMode = TextObfuscationMode.Hidden,
                shape = MaterialTheme.shapes.small,
            )
        },
        confirmButton = {
            PillButton(
                "Valider",
                enabled = parseTagPassword(password.text.toString()) != null,
                onClick = { onSubmit(password.text.toString()) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler", color = SpoolTagTheme.colors.accentText)
            }
        },
    )
}
