package com.whitequantex.app.data.model

import com.google.gson.annotations.SerializedName

// Models and DTOs for the Profile Screen & Investor Dashboard.
// Maps directly to Spring Boot backend (:8080/api/auth and :8080/api/explore).

data class UserProfileData(
    @SerializedName("id")
    val rawId: String? = null,
    val userId: String? = null,
    val email: String = "",
    val firstName: String? = null,
    val lastName: String? = null,
    val displayName: String? = null,
    val username: String? = null,
    val primaryRole: String? = null,
    val role: String? = null,
    val accountType: String? = null,
    val verificationLevel: String? = null,
    val kycStatus: String? = null,
    val trustScore: Int = 85,
    val headline: String? = null,
    val bio: String? = null,
    val specializations: String? = null,
    val location: String? = null,
    val website: String? = null,
    val twitterUrl: String? = null,
    val linkedinUrl: String? = null,
    val githubUrl: String? = null,
) {
    val effectiveUserId: String
        get() = userId?.takeIf { it.isNotBlank() } ?: rawId.orEmpty()

    val effectiveDisplayName: String
        get() = displayName?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(firstName, lastName).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { username?.takeIf { it.isNotBlank() } ?: email.split("@").firstOrNull().orEmpty() }

    val effectiveUsername: String
        get() = username?.takeIf { it.isNotBlank() }
            ?: email.split("@").firstOrNull().orEmpty().ifBlank { "user" }

    val effectiveHandle: String
        get() = if (effectiveUsername.startsWith("@")) effectiveUsername else "@$effectiveUsername"

    val effectiveRole: String
        get() = primaryRole?.takeIf { it.isNotBlank() }
            ?: role?.takeIf { it.isNotBlank() }
            ?: "INVESTOR"

    val effectiveVerificationLevel: String
        get() = verificationLevel?.takeIf { it.isNotBlank() } ?: "NONE"

    val effectiveKycStatus: String
        get() = kycStatus?.takeIf { it.isNotBlank() } ?: "NOT_STARTED"

    val specializationsList: List<String>
        get() = specializations?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()

    fun toUserSession(token: String? = null): UserSession {
        return UserSession(
            id = effectiveUserId,
            userId = effectiveUserId,
            email = email,
            firstName = firstName,
            lastName = lastName,
            displayName = effectiveDisplayName,
            username = effectiveUsername,
            primaryRole = effectiveRole,
            role = effectiveRole,
            accountType = accountType ?: "INDIVIDUAL",
            verificationLevel = effectiveVerificationLevel,
            token = token,
        )
    }
}

data class UpdateProfileRequest(
    val displayName: String? = null,
    val username: String? = null,
    val headline: String? = null,
    val bio: String? = null,
    val specializations: String? = null,
    val location: String? = null,
    val website: String? = null,
    val twitterUrl: String? = null,
    val linkedinUrl: String? = null,
    val githubUrl: String? = null,
    val primaryRole: String? = null,
)

data class UserSessionActivity(
    val id: String = "",
    val action: String = "",
    val ipAddress: String = "",
    val userAgent: String = "",
    val createdAt: String = "",
)

data class UserDeviceSession(
    val id: String = "",
    val sessionId: String = "",
    val deviceName: String = "",
    val ipAddress: String = "",
    val lastActiveAt: String = "",
    val isCurrent: Boolean = false,
) {
    val effectiveSessionId: String
        get() = sessionId.ifBlank { id }
}

data class DashboardKpiSummary(
    val totalInvested: Double = 0.0,
    val portfolioValue: Double = 0.0,
    val unrealizedGain: Double = 0.0,
    val totalReturnPercent: Double = 0.0,
    val cashBalance: Double = 0.0,
) {
    companion object {
        fun calculate(positions: List<HoldingItem>, cashBalance: Double): DashboardKpiSummary {
            val totalInvested = positions.sumOf { it.costBasis }
            val portfolioValue = positions.sumOf { it.currentValue }
            val unrealizedGain = portfolioValue - totalInvested
            val totalReturnPercent = if (totalInvested > 0.0) {
                (unrealizedGain / totalInvested) * 100.0
            } else 0.0

            return DashboardKpiSummary(
                totalInvested = totalInvested,
                portfolioValue = portfolioValue,
                unrealizedGain = unrealizedGain,
                totalReturnPercent = totalReturnPercent,
                cashBalance = cashBalance,
            )
        }
    }
}
