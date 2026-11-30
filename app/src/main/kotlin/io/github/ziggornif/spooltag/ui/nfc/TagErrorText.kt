package io.github.ziggornif.spooltag.ui.nfc

import androidx.compose.runtime.Composable
import io.github.ziggornif.spooltag.R
import io.github.ziggornif.spooltag.nfc.BlocksLocked
import io.github.ziggornif.spooltag.nfc.IncompleteWrite
import io.github.ziggornif.spooltag.nfc.InvalidTagResponse
import io.github.ziggornif.spooltag.nfc.NoAuxRegion
import io.github.ziggornif.spooltag.nfc.PasswordRequired
import io.github.ziggornif.spooltag.nfc.TagCommandError
import io.github.ziggornif.spooltag.nfc.TagConnectionLost
import io.github.ziggornif.spooltag.nfc.TagError
import io.github.ziggornif.spooltag.nfc.TagNotBlank
import io.github.ziggornif.spooltag.nfc.TagNotReusable
import io.github.ziggornif.spooltag.nfc.UnsupportedTag
import io.github.ziggornif.spooltag.nfc.WriteRejected
import io.github.ziggornif.spooltag.nfc.WrongPassword
import io.github.ziggornif.spooltag.opt.container.EncodedTooLarge
import io.github.ziggornif.spooltag.opt.container.NoOptRecord
import io.github.ziggornif.spooltag.opt.container.UnsupportedTagFormat
import io.github.ziggornif.spooltag.ui.UiText
import io.github.ziggornif.spooltag.ui.currentUiLocale
import io.github.ziggornif.spooltag.ui.draft.formatNumber
import java.io.IOException
import java.util.Locale

internal fun TagError.toUiText(locale: Locale): UiText.Res = when (this) {
    is UnsupportedTag -> UiText.Res(R.string.error_unsupported_tag, techs.joinToString())
    is TagNotBlank -> UiText.Res(R.string.error_tag_not_blank)
    is NoAuxRegion -> UiText.Res(R.string.error_no_aux_region)
    is TagNotReusable -> UiText.Res(R.string.error_irreversible)
    is PasswordRequired -> UiText.Res(R.string.error_password_required)
    is WrongPassword -> UiText.Res(R.string.error_wrong_password)
    is BlocksLocked -> UiText.Res(
        R.string.error_blocks_locked,
        blocks.sorted().joinToString { formatNumber(it, locale) },
    )
    is WriteRejected -> UiText.Res(R.string.error_write_rejected)
    is IncompleteWrite -> UiText.Res(R.string.error_incomplete_write)
}

internal fun Throwable.toUiText(locale: Locale): UiText.Res = when (this) {
    is TagError -> toUiText(locale)
    is IOException -> when (this) {
        is TagConnectionLost -> UiText.Res(R.string.error_connection_lost)
        is TagCommandError -> UiText.Res(R.string.error_command, code.toString(16).padStart(2, '0'))
        is InvalidTagResponse -> UiText.Res(R.string.error_invalid_response)
        else -> UiText.Res(R.string.error_operation_failed)
    }
    is UnsupportedTagFormat -> UiText.Res(R.string.error_unsupported_format, message.orEmpty())
    is NonEmptyTag -> UiText.Res(R.string.error_non_empty_tag)
    is NoOptRecord -> UiText.Res(R.string.error_no_opt_record)
    is EncodedTooLarge -> UiText.Res(
        R.string.error_encoded_too_large,
        formatNumber(encoded, locale),
        formatNumber(available, locale),
    )
    else -> UiText.Res(R.string.error_operation_failed)
}

@Composable
internal fun Throwable.scanErrorMessage(pending: Boolean): String {
    val detail = toUiText(currentUiLocale()).asString()
    val message = if (this is IncompleteWrite) {
        UiText.Res(R.string.error_operation_failed_detail, detail).asString()
    } else detail
    return when {
        pending -> UiText.Res(R.string.error_pending_write, message).asString()
        this is WrongPassword || this is EncodedTooLarge || this is BlocksLocked || this is WriteRejected ->
            UiText.Res(R.string.error_nothing_written, message).asString()
        else -> message
    }
}
