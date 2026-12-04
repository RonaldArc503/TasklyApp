package com.ronaldcolocho.taskly.ui.screen.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MusicRemixesViewModel @Inject constructor(private val onlineMusic: OnlineMusicRepository) : ViewModel() {
    private val _tracks = MutableStateFlow<Result<List<MusicTrack>>?>(null)
    internal val tracks = _tracks.asStateFlow()

    init { load() }

    internal fun retry() {
        if (_tracks.value?.isFailure == true) load()
    }

    private fun load() {
        _tracks.value = null
        viewModelScope.launch {
            try {
                _tracks.value = Result.success(onlineMusic.versionsAndRemixes())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _tracks.value = Result.failure(error)
            }
        }
    }
}
