package io.github.ziggornif.spooltag.ui.settings

import android.content.res.Configuration
import io.github.ziggornif.spooltag.data.SnapshotInfo
import io.github.ziggornif.spooltag.data.SyncOutcome
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "fr-rFR")
class SettingsViewModelTest {
    private val context get() = RuntimeEnvironment.getApplication()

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
        val english = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.US)
        })
        val frenchDate = snapshotDateLabel(info, Locale.FRANCE, ZoneOffset.UTC)
        val englishDate = snapshotDateLabel(info, Locale.US, ZoneOffset.UTC)
        assertEquals("Données du 27/11/2026", frenchDate.asString(context))
        assertEquals("Data from Nov 27, 2026", englishDate.asString(english))
        assertEquals("Sync has yet to run", syncStatus(null).message.asString(english))
    }

    @Test fun syncFailedShowsFriendlyMessage() {
        val status = syncStatus(SyncOutcome.Failed("HTTP 404"))
        assertEquals("Base en ligne indisponible pour le moment. La base embarquée reste utilisée.", status.message.asString(context))
        assertEquals("Détail : HTTP 404", status.detail?.asString(context))

        val attempt = Instant.parse("2026-11-27T10:53:00Z")
        assertEquals("Dernière tentative : aujourd’hui 10:53",
            lastAttemptLabel(attempt, Locale.FRANCE, ZoneOffset.UTC, LocalDate.of(2026, 11, 27)).asString(context))
        assertEquals("Dernière tentative : 27/11/2026 10:53",
            lastAttemptLabel(attempt, Locale.FRANCE, ZoneOffset.UTC, LocalDate.of(2026, 11, 28)).asString(context))
    }
}
