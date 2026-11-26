package io.github.ziggornif.spooltag.ui.settings

import io.github.ziggornif.spooltag.data.SnapshotInfo
import io.github.ziggornif.spooltag.data.SyncOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SettingsViewModelTest {
    @Test fun settingsRefreshShowsOutcome() = runBlocking {
        val info = SnapshotInfo(Instant.EPOCH, "embedded", 42)
        val failure = SyncOutcome.Failed("Hors ligne")
        val model = SettingsViewModel({ info }, { null }, { failure })
        model.load()
        model.refresh()
        assertEquals(failure, model.state.value.outcome)
        assertEquals(info, model.state.value.info)
    }
}
