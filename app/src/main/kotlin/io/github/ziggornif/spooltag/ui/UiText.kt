package io.github.ziggornif.spooltag.ui

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import java.util.Locale

internal sealed interface UiText {
    class Res(@StringRes val id: Int, vararg val args: Any) : UiText
    class Plural(@PluralsRes val id: Int, val count: Int, vararg val args: Any) : UiText
    data class Raw(val value: String) : UiText

    @Composable
    fun asString(): String = when (this) {
        is Res -> if (args.isEmpty()) stringResource(id) else stringResource(id, *args)
        is Plural -> if (args.isEmpty()) pluralStringResource(id, count) else pluralStringResource(id, count, *args)
        is Raw -> value
    }

    fun asString(context: Context): String = when (this) {
        is Res -> if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
        is Plural -> if (args.isEmpty()) context.resources.getQuantityString(id, count)
            else context.resources.getQuantityString(id, count, *args)
        is Raw -> value
    }
}

@Composable
internal fun currentUiLocale(): Locale {
    val locales = LocalConfiguration.current.locales
    return (0 until locales.size()).asSequence()
        .map { locales[it] }
        .firstOrNull { it.language == "en" || it.language == "fr" }
        ?: Locale.US
}
