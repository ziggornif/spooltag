package io.github.ziggornif.spooltag.ui.tag

import androidx.lifecycle.ViewModel
import io.github.ziggornif.spooltag.nfc.TagContent
import io.github.ziggornif.spooltag.opt.section.Section

/** Holds the scanned identity while navigation moves between tag, library and draft. */
internal class TagFlow : ViewModel() {
    var details: TagContent? = null
    var reuseUid: ByteArray? = null
        private set
    var auxPatch: Section? = null

    fun selectForReuse(content: TagContent) {
        reuseUid = content.uidMsbFirst.copyOf()
    }
}
