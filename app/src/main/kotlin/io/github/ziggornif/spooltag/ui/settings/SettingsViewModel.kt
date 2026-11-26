package io.github.ziggornif.spooltag.ui.settings

import androidx.lifecycle.ViewModel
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
)

internal class SettingsViewModel(
    private val info: () -> SnapshotInfo,
    private val lastOutcome: () -> SyncOutcome?,
    private val syncNow: suspend () -> SyncOutcome,
) : ViewModel() {
    private val mutex = Mutex()
    private val current = MutableStateFlow(SettingsState())
    val state = current.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        try {
            current.value = SettingsState(info(), lastOutcome())
        } finally {
            mutex.unlock()
        }
    }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        current.value = current.value.copy(refreshing = true)
        try {
            val outcome = syncNow()
            current.value = SettingsState(info(), outcome)
        } finally {
            current.value = current.value.copy(refreshing = false)
            mutex.unlock()
        }
    }
}
