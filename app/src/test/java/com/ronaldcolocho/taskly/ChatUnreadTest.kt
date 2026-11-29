package com.ronaldcolocho.taskly

import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.model.ChatMessage
import com.ronaldcolocho.taskly.domain.model.ConversationReceipt
import com.ronaldcolocho.taskly.domain.model.MessageStatus
import com.ronaldcolocho.taskly.ui.screen.chat.VisibleRead
import com.ronaldcolocho.taskly.ui.screen.chat.readFromViewport
import com.ronaldcolocho.taskly.ui.screen.chat.unreadBoundaryId
import com.ronaldcolocho.taskly.ui.state.ChatUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatUnreadTest {
    private val earlier = ChatMessage("earlier", "peer", "", MessageStatus.SENT, 100)
    private val incoming = earlier.copy(id = "incoming", createdAt = 200)
    private val outgoing = incoming.copy(id = "outgoing", senderId = "me", createdAt = 300)
    private val messages = listOf(outgoing, incoming, earlier)
    private val chat = ChatUiState.Success(
        ChatConversation("group", listOf("me", "peer"), emptyMap(), 2, "", 300, 0, true, "Grupo"),
        currentUserId = "me",
        messages = messages
    )

    @Test fun markerMovesWithReadCursorAndDisappearsWhenCleared() {
        assertEquals("earlier", unreadBoundaryId(messages, "me", 2, 0))
        assertEquals("incoming", unreadBoundaryId(messages, "me", 2, 100))
        assertNull(unreadBoundaryId(messages, "me", 2, 200))
        assertNull(unreadBoundaryId(messages, "me", 0, 0))
        assertNull(unreadBoundaryId(listOf(incoming.copy(threadRootId = "earlier"), earlier), "me", 1, 0))
    }

    @Test fun seeingLatestIncomingClearsThroughOutgoingTail() {
        assertEquals(VisibleRead("outgoing", 300, true),
            chat.readFromViewport(setOf("incoming"), 100, null, recentIncomingAt = 200))
        assertNull(chat.readFromViewport(setOf("outgoing"), 100, null, recentIncomingAt = 200))
    }

    @Test fun olderViewportOrUnloadedTailCannotClearNewUnread() {
        assertEquals(VisibleRead("earlier", 100, false),
            chat.readFromViewport(setOf("earlier"), 0, null, recentIncomingAt = 200))
        assertEquals(VisibleRead("incoming", 200, false), chat.copy(conversation = chat.conversation.copy(lastMessageAt = 400))
            .readFromViewport(setOf("incoming"), 0, null, recentIncomingAt = 200))
    }

    @Test fun confirmedReceiptRepairsStaleBadgeEvenAtSameTimestamp() {
        val receipt = ConversationReceipt("me", lastReadAt = 300, lastReadMessageId = "outgoing")
        assertEquals(VisibleRead("outgoing", 300, true),
            chat.readFromViewport(emptySet(), 300, receipt, recentIncomingAt = null))
    }
}
