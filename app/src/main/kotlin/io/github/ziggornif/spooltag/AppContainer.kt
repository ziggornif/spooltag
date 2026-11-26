package io.github.ziggornif.spooltag

import io.github.ziggornif.spooltag.data.DatabaseHolder
import io.github.ziggornif.spooltag.data.MaterialRepository
import io.github.ziggornif.spooltag.opt.spec.SpecConfig
import io.github.ziggornif.spooltag.ui.draft.DraftStore

class AppContainer(database: DatabaseHolder) {
    val materials = MaterialRepository(database)
    val spec by lazy { SpecConfig.bundled() }
    val draftStore = DraftStore()
}
