package io.github.ziggornif.spooltag.ui.draft

import io.github.ziggornif.spooltag.draft.TagDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class DraftStore {
    private val pending = MutableStateFlow<TagDraft?>(null)
    val draft = pending.asStateFlow()

    fun set(draft: TagDraft?) {
        pending.value = draft
    }
}
