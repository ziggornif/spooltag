package io.github.ziggornif.spooltag.data

import android.app.Application
import org.junit.After
import org.junit.Before
import org.robolectric.RuntimeEnvironment
import java.time.Instant

abstract class SnapshotFixture {
    protected lateinit var context: Application
    protected lateinit var holder: DatabaseHolder
    protected lateinit var repository: MaterialRepository

    @Before fun setUpFixture() {
        context = RuntimeEnvironment.getApplication()
        holder = DatabaseHolder(context, ::fixtureFreshness, ::fixtureStream)
        repository = MaterialRepository(holder)
    }

    @After fun closeFixture() {
        holder.close()
    }

    internal fun fixtureFreshness() = SnapshotFreshness(
        Instant.parse(fixtureMetadata("last_modified")),
        fixtureMetadata("data_hash"),
        Instant.parse(fixtureMetadata("built_at")),
    )

    private fun fixtureMetadata(key: String): String =
        checkNotNull(javaClass.getResourceAsStream("/materials.$key")).bufferedReader()
            .use { it.readText().trim() }

    protected fun fixtureStream() = checkNotNull(javaClass.getResourceAsStream("/materials.db"))

    protected companion object {
        const val ASA = "prusament-asa-jet-black"
    }
}
