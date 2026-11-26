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
        holder = DatabaseHolder(context, ::fixtureBuiltAt, ::fixtureStream)
        repository = MaterialRepository(holder)
    }

    @After fun closeFixture() {
        holder.close()
    }

    protected fun fixtureBuiltAt(): Instant =
        checkNotNull(javaClass.getResourceAsStream("/materials.built_at")).bufferedReader()
            .use { Instant.parse(it.readText().trim()) }

    protected fun fixtureStream() = checkNotNull(javaClass.getResourceAsStream("/materials.db"))

    protected companion object {
        const val ASA = "prusament-asa-jet-black"
    }
}
