package com.ronaldcolocho.taskly.ui.screen.music

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.domain.model.MusicRelease
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class MusicReleasesViewModel @Inject constructor(private val onlineMusic: OnlineMusicRepository) : ViewModel() {
    private val _releases = MutableStateFlow<Result<List<MusicRelease>>?>(null)
    internal val releases = _releases.asStateFlow()
    private var request: Job? = null
    private var loadedAt = 0L

    internal fun load() {
        if (request?.isActive == true) return
        if (_releases.value?.isSuccess == true && SystemClock.elapsedRealtime() - loadedAt < 5 * 60_000L) return
        val hasReleases = _releases.value?.isSuccess == true
        if (!hasReleases) _releases.value = null
        request = viewModelScope.launch {
            try {
                val entries = withContext(Dispatchers.IO) { onlineMusic.newReleases() }
                loadedAt = SystemClock.elapsedRealtime()
                _releases.value = Result.success(entries)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (!hasReleases) _releases.value = Result.failure(error)
            }
        }
    }

}
