package eu.kanade.tachiyomi.data.updater

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// KANSHO -->
/** What the update download is doing, shared between [AppUpdateDownloadJob] and the update screen. */
sealed interface UpdateDownload {
    data object Idle : UpdateDownload
    data class Downloading(val doneBytes: Long, val totalBytes: Long) : UpdateDownload {
        val fraction: Float get() = if (totalBytes > 0) (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
    }
    data class Done(val path: String) : UpdateDownload
    data class Failed(val message: String?) : UpdateDownload
}

object AppUpdateState {
    private val _state = MutableStateFlow<UpdateDownload>(UpdateDownload.Idle)
    val state: StateFlow<UpdateDownload> = _state.asStateFlow()

    fun set(value: UpdateDownload) {
        _state.value = value
    }

    /** "12.3 / 45.6 MB" */
    fun megabytes(bytes: Long): Float = bytes / 1_048_576f
}
// <-- KANSHO
