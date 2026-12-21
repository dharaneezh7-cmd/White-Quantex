package com.whitequantex.app.data.repository

import com.whitequantex.app.data.FakeWqRemoteSource
import com.whitequantex.app.data.FakeWqSettings
import com.whitequantex.app.data.model.CommunityPost
import com.whitequantex.app.data.model.OrderSide
import com.whitequantex.app.data.model.RegisterRequest
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Verifies WqRepository uses live remote data when online and returns empty/error
 * results without injecting fake data when offline.
 */
class WqRepositoryFallbackTest {

    private lateinit var settings: FakeWqSettings
    private lateinit var remote: FakeWqRemoteSource
    private lateinit var repository: WqRepository

    @Before
    fun setUp() {
        settings = FakeWqSettings()
        remote = FakeWqRemoteSource(online = false)
        repository = WqRepository(settings = settings, remote = remote)
    }

    @Test
    fun `offline explore returns empty snapshot and marks offline`() = runTest {
        val snapshot = repository.loadExplore()

        assertFalse(snapshot.isOfflineDemo)
        assertTrue(snapshot.companies.isEmpty())
        assertTrue(snapshot.ventures.isEmpty())
        assertTrue(snapshot.upcoming.isEmpty())
        assertTrue(snapshot.recommendations.isEmpty())
        assertTrue(snapshot.schemes.isEmpty())
        assertTrue(repository.isOffline.value)
    }

    @Test
    fun `online explore uses api data and marks online`() = runTest {
        remote.online = true

        val snapshot = repository.loadExplore()

        assertFalse(snapshot.isOfflineDemo)
        assertEquals(1, snapshot.companies.size)
        assertEquals("live-cmp-1", snapshot.companies.first().id)
        assertEquals("LIVEV", snapshot.ventures.first().ticker)
        assertEquals(1, remote.exploreCalls)
        assertFalse(repository.isOffline.value)
    }

    @Test
    fun `offline markets holdings and community return empty snapshots`() = runTest {
        val markets = repository.loadMarkets()
        assertTrue(markets.quotes.isEmpty())

        val holdings = repository.loadHoldings()
        assertTrue(holdings.holdings.isEmpty())
        assertTrue(holdings.orders.isEmpty())
        assertEquals(0.0, holdings.summary.totalValue, 0.001)

        val community = repository.loadCommunity()
        assertTrue(community.posts.isEmpty())
        assertTrue(community.hubs.isEmpty())
        assertTrue(community.members.isEmpty())
        assertTrue(repository.isOffline.value)
    }

    @Test
    fun `offline login and register fail cleanly without fake session`() = runTest {
        val loginRes = repository.login("user@example.com", "secret")
        assertFalse(loginRes.session.hasIdentity)
        assertTrue(loginRes.message.contains("Unable to reach", ignoreCase = true))

        val regRes = repository.register(
            RegisterRequest(
                firstName = "Ada",
                lastName = "Lovelace",
                email = "ada@example.com",
                password = "secret",
            ),
        )
        assertFalse(regRes.session.hasIdentity)
        assertTrue(regRes.message.contains("Unable to reach", ignoreCase = true))
    }

    @Test
    fun `online login persists session and marks online`() = runTest {
        remote.online = true

        val res = repository.login("ada@example.com", "secret")
        assertTrue(res.session.hasIdentity)
        assertNotNull(repository.currentSession())
        assertFalse(repository.isOffline.value)

        repository.logout()
        assertNull(repository.currentSession())
    }

    @Test
    fun `offline community post and like return failure without fake mutations`() = runTest {
        val postRes = repository.createPost("Title", "Body", "Quant")
        assertFalse(postRes.success)
        assertNull(postRes.post)

        val likeRes = repository.toggleLike(CommunityPost(id = "p1", title = "T", body = "B"))
        assertFalse(likeRes.success)
    }

    @Test
    fun `watchlist starts empty and toggles cleanly`() {
        assertTrue(repository.watchlistSymbols().isEmpty())
        assertTrue(repository.toggleWatchlist("tcs"))
        assertTrue(repository.isWatchlisted("TCS"))
        assertFalse(repository.toggleWatchlist("TCS"))
        assertFalse(repository.isWatchlisted("TCS"))
    }
}
