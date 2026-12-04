package com.ronaldcolocho.taskly.ui.screen.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.domain.model.MusicMoodGroup
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class MusicMoodsViewModel @Inject constructor(private val onlineMusic: OnlineMusicRepository) : ViewModel() {
    private val _groups = MutableStateFlow<Result<List<MusicMoodGroup>>?>(null)
    internal val groups = _groups.asStateFlow()

    init { loadGroups() }

    internal fun retry() {
        if (_groups.value?.isFailure == true) loadGroups()
    }

    private fun loadGroups() {
        _groups.value = null
        viewModelScope.launch {
            try {
                _groups.value = Result.success(withContext(Dispatchers.IO) { onlineMusic.moodGroups() })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _groups.value = Result.failure(error)
            }
        }
    }

}
