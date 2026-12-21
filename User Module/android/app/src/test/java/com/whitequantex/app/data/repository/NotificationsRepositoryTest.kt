package com.whitequantex.app.data.repository

import com.whitequantex.app.data.FakeWqRemoteSource
import com.whitequantex.app.data.FakeWqSettings
import com.whitequantex.app.data.model.NotificationActor
import com.whitequantex.app.data.model.NotificationItem
import com.whitequantex.app.data.remote.WqSocketManager
import com.whitequantex.app.ui.viewmodel.WqMainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsRepositoryTest {

    private lateinit var testDispatcher: TestDispatcher
    private lateinit var settings: FakeWqSettings
    private lateinit var remote: FakeWqRemoteSource
    private lateinit var repository: WqRepository
    private lateinit var socketManager: WqSocketManager
    private lateinit var chatRepository: WqChatRepository
    private lateinit var viewModel: WqMainViewModel

    private val sampleNotifications = listOf(
        NotificationItem(
            id = "n1",
            type = "LIKE",
            actor = NotificationActor(name = "Alice", role = "FOUNDER"),
            message = "liked your post",
            time = "5m ago",
            read = false,
        ),
        NotificationItem(
            id = "n2",
            type = "COMMENT",
            actor = NotificationActor(name = "Bob", role = "ANALYST"),
            message = "mentioned you in a comment",
            time = "15m ago",
            read = false,
        ),
        NotificationItem(
            id = "n3",
            type = "FOLLOW",
            actor = NotificationActor(name = "Charlie", role = "INVESTOR"),
            message = "started following you",
            time = "1h ago",
            read = true,
        ),
        NotificationItem(
            id = "n4",
            type = "VENTURE",
            actor = NotificationActor(name = "Quantex Capital", role = "PARTNER"),
            message = "new venture round announced",
            time = "2h ago",
            read = false,
        ),
        NotificationItem(
            id = "n5",
            type = "ORDER",
            actor = NotificationActor(name = "White Quantex Engine", role = "SYSTEM"),
            message = "Order BUY 10 x TCS executed",
            time = "3h ago",
            read = true,
        ),
        NotificationItem(
            id = "n6",
            type = "KYC",
            actor = NotificationActor(name = "Compliance Desk", role = "SYSTEM"),
            message = "Verification level updated",
            time = "1d ago",
            read = false,
        ),
    )

    @Before
    fun setUp() {
        testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        settings = FakeWqSettings()
        remote = FakeWqRemoteSource(online = true)
        remote.notificationsList = sampleNotifications
        repository = WqRepository(settings = settings, remote = remote)
        socketManager = WqSocketManager(settings = settings)
        chatRepository = WqChatRepository(
            networkClient = repository.networkClient,
            socketManager = socketManager,
            settings = settings,
        )
        viewModel = WqMainViewModel(repository = repository, chatRepository = chatRepository, settings = settings)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `offline repository loadNotifications returns failure without injecting fake data`() = runTest {
        remote.online = false
        val result = repository.fetchNotifications("all")

        assertTrue(result.isFailure)
        assertTrue(repository.isOffline.value)
    }

    @Test
    fun `online repository loadNotifications returns api data and marks online`() = runTest {
        remote.online = true
        remote.notificationsList = sampleNotifications

        val result = repository.fetchNotifications("all")

        assertTrue(result.isSuccess)
        val list = result.getOrNull().orEmpty()
        assertEquals(6, list.size)
        assertTrue(remote.notificationsCalls >= 1)
        assertFalse(repository.isOffline.value)
    }

    @Test
    fun `filtering notifications by all activity mentions orders`() = runTest {
        remote.online = true
        remote.notificationsList = sampleNotifications

        val allList = repository.fetchNotifications("all").getOrNull().orEmpty()
        assertEquals(6, allList.size)

        val activityList = repository.fetchNotifications("activity").getOrNull().orEmpty()
        assertEquals(3, activityList.size)
        assertTrue(activityList.all { it.type in setOf("LIKE", "FOLLOW", "VENTURE") })

        val mentionsList = repository.fetchNotifications("mentions").getOrNull().orEmpty()
        assertEquals(1, mentionsList.size)
        assertEquals("COMMENT", mentionsList.first().type)

        val ordersList = repository.fetchNotifications("orders").getOrNull().orEmpty()
        assertEquals(2, ordersList.size)
        assertTrue(ordersList.all { it.type in setOf("ORDER", "KYC") })
    }

    @Test
    fun `unread count calculation in viewModel`() = runTest {
        remote.online = true
        remote.notificationsList = sampleNotifications

        viewModel.loadNotifications("all")
        advanceUntilIdle()

        val state = viewModel.notificationsState.value
        assertEquals(6, state.notifications.size)

        val unreadCount = viewModel.unreadNotificationsCount.value
        // sampleNotifications has 4 unread items (n1, n2, n4, n6)
        assertEquals(4, unreadCount)
    }

    @Test
    fun `optimistic mark as read updates state and unread count`() = runTest {
        remote.online = true
        remote.notificationsList = sampleNotifications

        viewModel.loadNotifications("all")
        advanceUntilIdle()

        assertEquals(4, viewModel.unreadNotificationsCount.value)

        // Mark "n1" as read
        viewModel.markNotificationAsRead("n1")
        advanceUntilIdle()

        val updatedItem = viewModel.notificationsState.value.notifications.find { it.id == "n1" }
        assertTrue(updatedItem?.read == true)
        assertEquals(3, viewModel.unreadNotificationsCount.value)
        assertEquals(1, remote.markReadCalls)
    }

    @Test
    fun `optimistic mark all read marks all visible notifications as read`() = runTest {
        remote.online = true
        remote.notificationsList = sampleNotifications

        viewModel.loadNotifications("all")
        advanceUntilIdle()

        assertEquals(4, viewModel.unreadNotificationsCount.value)

        viewModel.markAllNotificationsAsRead()
        advanceUntilIdle()

        val currentList = viewModel.notificationsState.value.notifications
        assertTrue(currentList.all { it.read })
        assertEquals(0, viewModel.unreadNotificationsCount.value)
        assertEquals(1, remote.markAllReadCalls)
    }
}
