package com.ronaldcolocho.taskly.ui.state

import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.model.reminder.Reminder

sealed interface HomeUiState {
    object Loading : HomeUiState
    data class Success(
        val currentUserId: String,
        val user: UserProfile?,
        val pendingTasksCount: Int,
        val recentConversation: ChatConversation?,
        val activeReminders: List<Reminder>
    ) : HomeUiState
    data class Error(val message: String) : HomeUiState
}
