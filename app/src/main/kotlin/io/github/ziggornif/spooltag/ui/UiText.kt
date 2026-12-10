package io.github.ziggornif.spooltag.ui

import android.content.Context
import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import java.text.NumberFormat
import java.util.Locale

internal sealed interface UiText {
    class Res(@StringRes val id: Int, vararg val args: Any) : UiText
    class Plural(@PluralsRes val id: Int, val count: Int, vararg val args: Any) : UiText
    data class UngroupedNumber(val value: Double) : UiText
    data class Raw(val value: String) : UiText

    @Composable
    fun asString(): String = asString(LocalResources.current)

    fun asString(context: Context): String = asString(context.resources)

    private fun asString(resources: Resources): String = when (this) {
        is Res -> if (args.isEmpty()) resources.getString(id) else resources.getString(id, *resolveArgs(args, resources))
        is Plural -> if (args.isEmpty()) resources.getQuantityString(id, count)
            else resources.getQuantityString(id, count, *resolveArgs(args, resources))
        is UngroupedNumber -> NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
            isGroupingUsed = false
        }.format(value)
        is Raw -> value
    }

    private fun resolveArgs(args: Array<out Any>, resources: Resources): Array<Any> =
        args.map { if (it is UiText) it.asString(resources) else it }.toTypedArray()
}

@Composable
internal fun currentUiLocale(): Locale {
    val locales = LocalConfiguration.current.locales
    return (0 until locales.size()).asSequence()
        .map { locales[it] }
        .firstOrNull { it.language == "en" || it.language == "fr" }
        ?: Locale.US
}
