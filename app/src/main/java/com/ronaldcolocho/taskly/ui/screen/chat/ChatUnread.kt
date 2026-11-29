package com.ronaldcolocho.taskly.ui.screen.chat

import com.ronaldcolocho.taskly.domain.model.ChatMessage
import com.ronaldcolocho.taskly.domain.model.ConversationReceipt
import com.ronaldcolocho.taskly.domain.model.MessageStatus
import com.ronaldcolocho.taskly.ui.state.ChatUiState

internal fun unreadBoundaryId(
    messages: List<ChatMessage>, userId: String, unreadCount: Int, readAt: Long
): String? = messages.asSequence()
    .filter { it.senderId != userId && it.createdAt > readAt }
    .take(unreadCount.coerceAtLeast(0))
    .lastOrNull { it.threadRootId == null }
    ?.id

internal data class VisibleRead(val messageId: String, val timestamp: Long, val clearUnread: Boolean)

internal fun ChatUiState.Success.readFromViewport(
    visibleIds: Set<String>, lastReadAt: Long, receipt: ConversationReceipt?, recentIncomingAt: Long?
): VisibleRead? {
    val visibleIncoming = messages.firstOrNull { it.senderId != currentUserId && it.id in visibleIds }
    val latestTimestamp = conversation.lastMessageAt
    if (conversation.unreadCount > 0 && latestTimestamp > 0L) {
        if (receipt?.lastReadMessageId != null && receipt.lastReadAt >= latestTimestamp) {
            return VisibleRead(receipt.lastReadMessageId, receipt.lastReadAt, clearUnread = true)
        }
        val latestCommitted = messages.firstOrNull {
            it.status != MessageStatus.SENDING && it.status != MessageStatus.FAILED
        }
        if (latestCommitted?.createdAt == latestTimestamp && recentIncomingAt != null &&
            maxOf(lastReadAt, visibleIncoming?.createdAt ?: 0L) >= recentIncomingAt
        ) {
            return VisibleRead(latestCommitted.id, latestTimestamp, clearUnread = true)
        }
    }
    return visibleIncoming?.takeIf { it.createdAt > lastReadAt }?.let {
        VisibleRead(it.id, it.createdAt, clearUnread = false)
    }
}
