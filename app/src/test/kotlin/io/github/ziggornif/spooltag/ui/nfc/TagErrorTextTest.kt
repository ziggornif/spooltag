package io.github.ziggornif.spooltag.ui.nfc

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
import io.github.ziggornif.spooltag.ui.UiText
import java.io.IOException
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class TagErrorTextTest {
    @Test fun everyTagErrorMapsToAResource() {
        val cases: List<Pair<TagError, Int>> = listOf(
            UnsupportedTag(listOf("NfcA")) to R.string.error_unsupported_tag,
            TagNotBlank() to R.string.error_tag_not_blank,
            NoAuxRegion() to R.string.error_no_aux_region,
            TagNotReusable() to R.string.error_irreversible,
            PasswordRequired() to R.string.error_password_required,
            WrongPassword() to R.string.error_wrong_password,
            BlocksLocked(setOf(1234, 2)) to R.string.error_blocks_locked,
            WriteRejected(IOException()) to R.string.error_write_rejected,
            IncompleteWrite(byteArrayOf()) to R.string.error_incomplete_write,
        )
        for ((error, id) in cases) {
            assertEquals(id, error.toUiText(Locale.US).id)
        }
    }

    @Test fun ioErrorsMapToResourcesWithoutExposingExceptionMessages() {
        val cases = listOf(
            TagConnectionLost() to R.string.error_connection_lost,
            TagCommandError(5) to R.string.error_command,
            InvalidTagResponse() to R.string.error_invalid_response,
            IOException("transport detail") to R.string.error_operation_failed,
        )
        for ((error, id) in cases) {
            assertEquals(id, (error.toUiText(Locale.FRANCE) as UiText.Res).id)
        }
        assertEquals(listOf("05"), (TagCommandError(5).toUiText(Locale.FRANCE) as UiText.Res).args.toList())
    }
}
