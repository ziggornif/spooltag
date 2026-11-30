package io.github.ziggornif.spooltag.ui.tag

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.ui.components.PillButton
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.formatNumber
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
        title = { Text(stringResource(R.string.tag_write_password)) },
        text = {
            OutlinedSecureTextField(
                state = password,
                label = { Text(pluralStringResource(R.plurals.tag_password_format_count, 8, formatNumber(8, currentUiLocale()))) },
                supportingText = { Text(stringResource(R.string.tag_password_instruction)) },
                textObfuscationMode = TextObfuscationMode.Hidden,
                shape = MaterialTheme.shapes.small,
            )
        },
        confirmButton = {
            PillButton(
                stringResource(R.string.common_confirm),
                enabled = parseTagPassword(password.text.toString()) != null,
                onClick = { onSubmit(password.text.toString()) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel), color = SpoolTagTheme.colors.accentText)
            }
        },
    )
}
