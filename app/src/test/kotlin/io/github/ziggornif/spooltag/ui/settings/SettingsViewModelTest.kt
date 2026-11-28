package io.github.ziggornif.spooltag.ui.settings

import io.github.ziggornif.spooltag.data.SnapshotInfo
import io.github.ziggornif.spooltag.data.SyncOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class SettingsViewModelTest {
    @Test fun settingsRefreshShowsOutcome() = runBlocking {
        val info = SnapshotInfo(Instant.EPOCH, "embedded", 42, Instant.EPOCH)
        val failure = SyncOutcome.Failed("Hors ligne")
        val attempt = Instant.parse("2026-11-27T10:53:00Z")
        val model = SettingsViewModel({ info }, { null }, { failure }, { attempt })
        model.load()
        model.refresh()
        assertEquals(failure, model.state.value.outcome)
        assertEquals(info, model.state.value.info)
        assertEquals(attempt, model.state.value.attemptedAt)
    }

    @Test fun settingsShowsDataDate() {
        val info = SnapshotInfo(
            builtAt = Instant.parse("2026-11-28T12:00:00Z"),
            dataHash = "embedded",
            materialCount = 42,
            lastModified = Instant.parse("2026-11-27T12:00:00Z"),
        )
        assertEquals("Données du 27/11/2026", snapshotDateLabel(info, ZoneOffset.UTC))
    }

    @Test fun syncFailedShowsFriendlyMessage() {
        val status = syncStatus(SyncOutcome.Failed("HTTP 404"))
        assertEquals("Base en ligne indisponible pour le moment. La base embarquée reste utilisée.", status.message)
        assertEquals("Détail : HTTP 404", status.detail)

        val attempt = Instant.parse("2026-11-27T10:53:00Z")
        assertEquals("Dernière tentative : aujourd’hui 10:53",
            lastAttemptLabel(attempt, ZoneOffset.UTC, LocalDate.of(2026, 11, 27)))
        assertEquals("Dernière tentative : 27/11/2026 10:53",
            lastAttemptLabel(attempt, ZoneOffset.UTC, LocalDate.of(2026, 11, 28)))
    }
}
