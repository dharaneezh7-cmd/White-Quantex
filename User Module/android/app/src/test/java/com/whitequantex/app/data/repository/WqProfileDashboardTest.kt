package com.whitequantex.app.data.repository

import com.whitequantex.app.data.FakeWqRemoteSource
import com.whitequantex.app.data.FakeWqSettings
import com.whitequantex.app.data.model.DashboardKpiSummary
import com.whitequantex.app.data.model.HoldingItem
import com.whitequantex.app.data.model.UpdateProfileRequest
import com.whitequantex.app.data.model.UserProfileData
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WqProfileDashboardTest {

    private lateinit var settings: FakeWqSettings
    private lateinit var remote: FakeWqRemoteSource
    private lateinit var repository: WqRepository

    @Before
    fun setUp() {
        settings = FakeWqSettings()
        remote = FakeWqRemoteSource(online = true)
        repository = WqRepository(settings = settings, remote = remote)
    }

    @Test
    fun `dashboard kpi summary calculates zero positions edge case correctly`() {
        val summary = DashboardKpiSummary.calculate(emptyList(), cashBalance = 500_000.0)

        assertEquals(0.0, summary.totalInvested, 0.001)
        assertEquals(0.0, summary.portfolioValue, 0.001)
        assertEquals(0.0, summary.unrealizedGain, 0.001)
        assertEquals(0.0, summary.totalReturnPercent, 0.001)
        assertEquals(500_000.0, summary.cashBalance, 0.001)
    }

    @Test
    fun `dashboard kpi summary calculates active positions math correctly`() {
        val positions = listOf(
            HoldingItem(
                id = "h1",
                symbol = "RELIANCE",
                name = "Reliance Industries",
                quantity = 10,
                avgPrice = 2000.0,
                currentPrice = 2500.0,
                investedAmount = 20_000.0,
                currentValue = 25_000.0,
                pnl = 5000.0,
                pnlPercent = 25.0,
            ),
            HoldingItem(
                id = "h2",
                symbol = "TCS",
                name = "Tata Consultancy",
                quantity = 5,
                avgPrice = 4000.0,
                currentPrice = 3600.0,
                investedAmount = 20_000.0,
                currentValue = 18_000.0,
                pnl = -2000.0,
                pnlPercent = -10.0,
            )
        )

        val summary = DashboardKpiSummary.calculate(positions, cashBalance = 100_000.0)

        assertEquals(40_000.0, summary.totalInvested, 0.001)
        assertEquals(43_000.0, summary.portfolioValue, 0.001)
        assertEquals(3_000.0, summary.unrealizedGain, 0.001)
        assertEquals(7.5, summary.totalReturnPercent, 0.001)
    }

    @Test
    fun `user profile data fallback formatting works`() {
        val profile = UserProfileData(
            rawId = "usr-101",
            email = "alex@whitequantex.com",
            firstName = "Alex",
            lastName = "Rivera",
            username = "arivera",
            specializations = "Fintech, AI & ML, Quant",
        )

        assertEquals("usr-101", profile.effectiveUserId)
        assertEquals("Alex Rivera", profile.effectiveDisplayName)
        assertEquals("@arivera", profile.effectiveHandle)
        assertEquals(listOf("Fintech", "AI & ML", "Quant"), profile.specializationsList)
    }

    @Test
    fun `offline repository handles profile update and session revocation safely`() = runTest {
        remote.online = false

        val updated = repository.updateProfile(UpdateProfileRequest(displayName = "New Name"))
        val revoked = repository.revokeSession("sess-1")

        assertNull(updated)
        assertFalse(revoked)
    }
}
