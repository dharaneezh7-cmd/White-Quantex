package com.whitequantex.app.data.repository

import com.whitequantex.app.data.FakeWqSettings
import com.whitequantex.app.data.model.ConversationItem
import com.whitequantex.app.data.model.MessageItem
import com.whitequantex.app.data.remote.WqNetworkClient
import com.whitequantex.app.data.remote.WqSocketManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WqChatRepositoryTest {

    private lateinit var settings: FakeWqSettings
    private lateinit var networkClient: WqNetworkClient
    private lateinit var socketManager: WqSocketManager
    private lateinit var repository: WqChatRepository

    @Before
    fun setUp() {
        settings = FakeWqSettings()
        networkClient = WqNetworkClient(settings)
        socketManager = WqSocketManager(settings)
        repository = WqChatRepository(networkClient, socketManager, settings)
    }

    @Test
    fun `conversation sorting puts pinned first then updatedAt descending`() {
        val conv1 = ConversationItem(conversationId = "1", isPinned = false, updatedAt = "2026-03-01T10:00:00Z")
        val conv2 = ConversationItem(conversationId = "2", isPinned = true, updatedAt = "2026-02-01T10:00:00Z")
        val conv3 = ConversationItem(conversationId = "3", isPinned = false, updatedAt = "2026-03-02T10:00:00Z")

        val sorted = repository.sortConversations(listOf(conv1, conv2, conv3))

        assertEquals("2", sorted[0].conversationId) // Pinned
        assertEquals("3", sorted[1].conversationId) // Newer timestamp
        assertEquals("1", sorted[2].conversationId) // Older timestamp
    }

    @Test
    fun `message deduplication removes duplicate IDs and sorts by timestamp`() {
        val msg1 = MessageItem(id = "m1", createdAt = "2026-03-01T10:00:00Z", content = "First")
        val msg2 = MessageItem(id = "m2", createdAt = "2026-03-01T10:05:00Z", content = "Second")
        val msg1Duplicate = MessageItem(id = "m1", createdAt = "2026-03-01T10:00:00Z", content = "First Dup")

        val result = repository.deduplicateAndSortMessages(listOf(msg2, msg1, msg1Duplicate))

        assertEquals(2, result.size)
        assertEquals("m1", result[0].id)
        assertEquals("m2", result[1].id)
    }

    @Test
    fun `send message rejects blank content`() = runTest {
        val sent = repository.sendMessage(
            conversationId = "conv-1",
            recipientWqUserId = "usr-partner",
            content = "   ",
        )

        assertNull(sent)
    }

    @Test
    fun `edit message rejects blank content`() = runTest {
        val edited = repository.editMessage(messageId = "m1", newContent = "")

        assertFalse(edited)
    }
}
