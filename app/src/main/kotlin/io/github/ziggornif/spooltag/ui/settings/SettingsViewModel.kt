package io.github.ziggornif.spooltag.ui.settings

import androidx.lifecycle.ViewModel
import java.time.Instant
import io.github.ziggornif.spooltag.data.SnapshotInfo
import io.github.ziggornif.spooltag.data.SyncOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

internal data class SettingsState(
    val info: SnapshotInfo? = null,
    val outcome: SyncOutcome? = null,
    val refreshing: Boolean = false,
    val attemptedAt: Instant? = null,
)

internal class SettingsViewModel(
    private val info: () -> SnapshotInfo,
    private val lastOutcome: () -> SyncOutcome?,
    private val syncNow: suspend () -> SyncOutcome,
    private val lastAttempt: () -> Instant? = { null },
) : ViewModel() {
    private val mutex = Mutex()
    private val current = MutableStateFlow(SettingsState())
    val state = current.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        try {
            current.value = SettingsState(info(), lastOutcome(), attemptedAt = lastAttempt())
        } finally {
            mutex.unlock()
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        current.value = current.value.copy(refreshing = true)
        try {
            val outcome = syncNow()
            current.value = SettingsState(info(), outcome, attemptedAt = lastAttempt())
        } finally {
            current.value = current.value.copy(refreshing = false)
            mutex.unlock()
        }
    }
}
