import { springApi } from "@/services/api/client"

export type SectionKey = "explore" | "venture" | "market" | "holding" | "community"

export interface AdminUserSummary {
  id: string
  username: string
  displayName: string
  firstName: string
  lastName: string
  email: string
  primaryRole: string
  isActive: boolean
  age?: number
  occupation?: string
  dateOfBirth?: string
  gender?: string
  city?: string
  state?: string
  country?: string
  location?: string
  verificationLevel?: string
  kycStatus: string
  trustScore?: number
  isEmailVerified?: boolean
  createdAt: string
  updatedAt?: string
}

export interface AdminUsersResponse {
  totalUsers: number
  activeUsers: number
  users: AdminUserSummary[]
}

export interface SectionControlItem {
  sectionKey: SectionKey
  label: string
  description: string
  enabled: boolean
  updatedAt: string
  updatedBy?: string
}

export interface SectionControlsResponse {
  sections: SectionControlItem[]
  statusMap: Record<SectionKey, boolean>
}

const ADMIN_TOKEN_KEY = "wq_admin_token"

export function getAdminToken(): string | null {
  if (typeof window === "undefined") return null
  return localStorage.getItem(ADMIN_TOKEN_KEY)
}

export function setAdminToken(token: string | null) {
  if (typeof window === "undefined") return
  if (token) {
    localStorage.setItem(ADMIN_TOKEN_KEY, token)
  } else {
    localStorage.removeItem(ADMIN_TOKEN_KEY)
  }
}

export function adminAuthHeaders() {
  const token = getAdminToken()
  return token ? { Authorization: `Bearer ${token}` } : {}
}

export const adminService = {
  async adminLogin(identifier: string, password: string) {
    const res = await springApi.post("/admin/login", { identifier, password })
    const data = res.data?.data
    if (data?.token) {
      setAdminToken(data.token)
    }
    return data
  },

  async getAllUsers(): Promise<AdminUsersResponse> {
    const res = await springApi.get("/admin/users", { headers: adminAuthHeaders() })
    return res.data?.data
  },

  async getSectionControls(): Promise<SectionControlsResponse> {
    const res = await springApi.get("/admin/sections", { headers: adminAuthHeaders() })
    return res.data?.data
  },

  async updateSectionStatus(sectionKey: SectionKey, enabled: boolean): Promise<SectionControlsResponse> {
    const res = await springApi.put(
      `/admin/sections/${sectionKey}`,
      { enabled },
      { headers: adminAuthHeaders() }
    )
    return res.data?.data
  },

  async getPublicSectionStatus(userId?: string): Promise<Record<SectionKey, boolean>> {
    const query = userId ? `?userId=${encodeURIComponent(userId)}` : ""
    const res = await springApi.get(`/sections/status${query}`)
    return res.data?.data?.sections
  },

  async getPublicAccessStatus(userId?: string): Promise<{ sections: Record<SectionKey, boolean>; userBanned: boolean }> {
    const query = userId ? `?userId=${encodeURIComponent(userId)}` : ""
    const res = await springApi.get(`/sections/status${query}`)
    return {
      sections: res.data?.data?.sections,
      userBanned: Boolean(res.data?.data?.userBanned),
    }
  },

  async getUserDetail(userId: string): Promise<AdminUserSummary> {
    const res = await springApi.get(`/admin/users/${userId}`, { headers: adminAuthHeaders() })
    return res.data?.data?.user
  },

  async setUserBanStatus(userId: string, banned: boolean): Promise<{ user: AdminUserSummary; banned: boolean }> {
    const res = await springApi.patch(
      `/admin/users/${userId}/ban`,
      { banned },
      { headers: adminAuthHeaders() }
    )
    return res.data?.data
  },

  async deleteUser(userId: string): Promise<{ deletedUserId: string }> {
    const res = await springApi.delete(`/admin/users/${userId}`, { headers: adminAuthHeaders() })
    return res.data?.data
  },
}
