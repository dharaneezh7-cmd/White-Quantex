import React, { useCallback, useEffect, useMemo, useState } from "react"
import { Link, useNavigate } from "react-router"
import {
  ShieldCheck,
  Users,
  Lock,
  Unlock,
  RefreshCw,
  Search,
  LogOut,
  Compass,
  Briefcase,
  TrendingUp,
  Wallet,
  MessageSquare,
  CheckCircle2,
  XCircle,
  Eye,
  Ban,
  Trash2,
  UserCheck,
  X,
  FileCheck2,
  Globe,
  Heart,
  ExternalLink,
  Clock,
  AlertTriangle,
  Layers,
  ArrowUpRight,
} from "lucide-react"
import {
  adminService,
  AdminUserSummary,
  SectionControlItem,
  SectionKey,
  setAdminToken,
  adminAuthHeaders,
} from "@/services/admin/adminService"
import { kycService } from "@/services/kyc/kycService"
import { communityService } from "@/services/community/communityService"
import { nodeApi } from "@/services/api/client"
import { Community, KycApplicationData, Post } from "@/types"
import { useAuthStore } from "@/stores/auth-store"
import { useSectionControlStore } from "@/stores/section-control-store"

const SECTION_ICONS: Record<SectionKey, React.ReactNode> = {
  explore: <Compass className="h-5 w-5" />,
  venture: <Briefcase className="h-5 w-5" />,
  market: <TrendingUp className="h-5 w-5" />,
  holding: <Wallet className="h-5 w-5" />,
  community: <MessageSquare className="h-5 w-5" />,
}

export default function AdminDashboardPage() {
  const navigate = useNavigate()
  const { user, clearAuth } = useAuthStore()
  const { setSectionsMap } = useSectionControlStore()

  const isAdmin = user?.primaryRole?.toUpperCase() === "ADMIN"

  const [users, setUsers] = useState<AdminUserSummary[]>([])
  const [totalUsers, setTotalUsers] = useState<number>(0)
  const [activeUsers, setActiveUsers] = useState<number>(0)
  const [sections, setSections] = useState<SectionControlItem[]>([])
  const [loading, setLoading] = useState<boolean>(true)
  const [togglingKey, setTogglingKey] = useState<SectionKey | null>(null)
  const [searchQuery, setSearchQuery] = useState("")
  const [error, setError] = useState<string | null>(null)
  const [statusBanner, setStatusBanner] = useState<string | null>(null)
  const [selectedUser, setSelectedUser] = useState<AdminUserSummary | null>(null)
  const [confirmDeleteUser, setConfirmDeleteUser] = useState<AdminUserSummary | null>(null)
  const [actionUserId, setActionUserId] = useState<string | null>(null)

  const [kycApplications, setKycApplications] = useState<KycApplicationData[]>([])
  const [kycUnavailable, setKycUnavailable] = useState<boolean>(false)

  const [communities, setCommunities] = useState<Community[]>([])
  const [recentPosts, setRecentPosts] = useState<Post[]>([])
  const [communityUnavailable, setCommunityUnavailable] = useState<boolean>(false)
  const [hubSearchQuery, setHubSearchQuery] = useState("")
  const [confirmDeleteHub, setConfirmDeleteHub] = useState<Community | null>(null)
  const [deletingHubId, setDeletingHubId] = useState<string | null>(null)

  const loadAdminData = useCallback(async () => {
    if (!isAdmin) {
      setLoading(false)
      return
    }
    setLoading(true)
    setError(null)
    try {
      const [usersData, sectionsData] = await Promise.all([
        adminService.getAllUsers(),
        adminService.getSectionControls(),
      ])
      setUsers(usersData?.users || [])
      setTotalUsers(usersData?.totalUsers ?? 0)
      setActiveUsers(usersData?.activeUsers ?? 0)
      setSections(sectionsData?.sections || [])
      if (sectionsData?.statusMap) {
        setSectionsMap(sectionsData.statusMap)
      }
    } catch (err: any) {
      setError(
        err?.response?.data?.message ||
          err?.message ||
          "Failed to load admin data. Please sign in as administrator."
      )
    } finally {
      setLoading(false)
    }

    // Non-blocking KYC Compliance Queue fetch
    try {
      const kycData = await kycService.getAdminApplications("ALL")
      setKycApplications(Array.isArray(kycData) ? kycData : [])
      setKycUnavailable(false)
    } catch {
      setKycApplications([])
      setKycUnavailable(true)
    }

    // Non-blocking Community Hubs & Recent Posts fetch (Node backend)
    try {
      const [hubsData, feedData] = await Promise.all([
        nodeApi.get("/communities", { headers: adminAuthHeaders() }).then((r) => r.data),
        communityService.getFeed(0, 10),
      ])
      setCommunities(Array.isArray(hubsData) ? hubsData : [])
      setRecentPosts(Array.isArray(feedData?.content) ? feedData.content.slice(0, 10) : [])
      setCommunityUnavailable(false)
    } catch {
      setCommunities([])
      setRecentPosts([])
      setCommunityUnavailable(true)
    }
  }, [isAdmin, setSectionsMap])

  useEffect(() => {
    loadAdminData()
  }, [loadAdminData])

  const handleToggleSection = async (section: SectionControlItem) => {
    const nextEnabled = !section.enabled
    setTogglingKey(section.sectionKey)
    setError(null)
    setStatusBanner(null)
    try {
      const updated = await adminService.updateSectionStatus(section.sectionKey, nextEnabled)
      if (updated?.sections) {
        setSections(updated.sections)
      }
      if (updated?.statusMap) {
        setSectionsMap(updated.statusMap)
      }
      setStatusBanner(
        `${section.label} section is now ${nextEnabled ? "ENABLED" : "DISABLED"} for users.`
      )
    } catch (err: any) {
      setError(err?.response?.data?.message || "Failed to update section status.")
    } finally {
      setTogglingKey(null)
    }
  }

  const handleAdminSignOut = () => {
    setAdminToken(null)
    clearAuth()
    navigate("/admin/login")
  }

  const handleViewUser = async (u: AdminUserSummary) => {
    setSelectedUser(u)
    try {
      const detail = await adminService.getUserDetail(u.id)
      if (detail) {
        setSelectedUser(detail)
      }
    } catch {
      // Keep summary data if refresh fails
    }
  }

  const handleToggleBan = async (u: AdminUserSummary) => {
    const willBan = Boolean(u.isActive)
    setActionUserId(u.id)
    setError(null)
    setStatusBanner(null)
    try {
      const res = await adminService.setUserBanStatus(u.id, willBan)
      const updatedUser = res?.user || { ...u, isActive: !willBan }
      setUsers((prev) => prev.map((item) => (item.id === u.id ? updatedUser : item)))
      setActiveUsers((prev) => (willBan ? Math.max(0, prev - 1) : prev + 1))
      if (selectedUser?.id === u.id) {
        setSelectedUser(updatedUser)
      }
      setStatusBanner(
        `User @${u.username} has been ${willBan ? "BANNED" : "UNBANNED"}.`
      )
    } catch (err: any) {
      setError(err?.response?.data?.message || "Failed to update user ban status.")
    } finally {
      setActionUserId(null)
    }
  }

  const handleDeleteUser = async (u: AdminUserSummary) => {
    setActionUserId(u.id)
    setError(null)
    setStatusBanner(null)
    try {
      await adminService.deleteUser(u.id)
      setUsers((prev) => prev.filter((item) => item.id !== u.id))
      setTotalUsers((prev) => Math.max(0, prev - 1))
      if (u.isActive) {
        setActiveUsers((prev) => Math.max(0, prev - 1))
      }
      if (selectedUser?.id === u.id) {
        setSelectedUser(null)
      }
      setConfirmDeleteUser(null)
      setStatusBanner(`User @${u.username} has been permanently deleted.`)
    } catch (err: any) {
      setError(err?.response?.data?.message || "Failed to delete user.")
    } finally {
      setActionUserId(null)
    }
  }

  const handleDeleteHub = async (hub: Community) => {
    setDeletingHubId(hub.id)
    setError(null)
    setStatusBanner(null)
    try {
      await nodeApi.delete(`/communities/${hub.id}`, {
        headers: adminAuthHeaders(),
      })
      setCommunities((prev) => prev.filter((item) => item.id !== hub.id))
      setRecentPosts((prev) => prev.filter((post) => post.communityId !== hub.id))
      setConfirmDeleteHub(null)
      setStatusBanner(`Community hub "${hub.name}" has been permanently deleted.`)
    } catch (err: any) {
      setError(err?.response?.data?.message || "Failed to delete community hub.")
      setConfirmDeleteHub(null)
    } finally {
      setDeletingHubId(null)
    }
  }

  const filteredUsers = useMemo(() => {
    const q = searchQuery.trim().toLowerCase()
    if (!q) return users
    return users.filter(
      (u) =>
        (u.username || "").toLowerCase().includes(q) ||
        (u.displayName || "").toLowerCase().includes(q) ||
        (u.email || "").toLowerCase().includes(q) ||
        (u.primaryRole || "").toLowerCase().includes(q)
    )
  }, [users, searchQuery])

  const filteredHubs = useMemo(() => {
    const q = hubSearchQuery.trim().toLowerCase()
    if (!q) return communities
    return communities.filter(
      (h) =>
        (h.name || "").toLowerCase().includes(q) ||
        (h.slug || "").toLowerCase().includes(q) ||
        (h.ownerName || "").toLowerCase().includes(q) ||
        (h.ownerUsername || "").toLowerCase().includes(q) ||
        (h.categories || []).some((cat) => cat.toLowerCase().includes(q))
    )
  }, [communities, hubSearchQuery])

  const kycUnderReviewCount = kycApplications.filter(
    (a) => a.status === "UNDER_REVIEW" || a.status === "SUBMITTED"
  ).length
  const kycActionRequiredCount = kycApplications.filter(
    (a) => a.status === "ACTION_REQUIRED"
  ).length
  const kycApprovedCount = kycApplications.filter((a) => a.status === "APPROVED").length
  const kycRejectedCount = kycApplications.filter((a) => a.status === "REJECTED").length

  const totalHubs = communities.length
  const publicHubsCount = communities.filter((h) => !h.isPrivate).length
  const privateHubsCount = communities.filter((h) => Boolean(h.isPrivate)).length
  const totalHubMembers = communities.reduce(
    (sum, h) => sum + (h.memberCount ?? h.membersCount ?? 0),
    0
  )
  const totalHubPosts = communities.reduce((sum, h) => sum + (h.postCount ?? 0), 0)

  const enabledCount = sections.filter((s) => s.enabled).length
  const disabledCount = sections.length - enabledCount

  if (!isAdmin) {
    return (
      <div className="min-h-[calc(100dvh-4rem)] flex items-center justify-center px-4 py-12">
        <div className="max-w-md w-full rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-8 text-center space-y-4">
          <div className="mx-auto h-12 w-12 rounded-2xl bg-amber-500/10 border border-amber-500/30 flex items-center justify-center text-amber-500">
            <Lock className="h-6 w-6" />
          </div>
          <h1 className="text-xl font-extrabold text-[var(--wq-fg)]">
            Administrator Access Required
          </h1>
          <p className="text-xs text-[var(--wq-fg-muted)]">
            Please sign in through the Admin Login portal to view user counts, usernames, and section controls.
          </p>
          <Link
            to="/admin/login"
            className="inline-flex items-center justify-center gap-2 rounded-xl bg-emerald-500 hover:bg-emerald-600 text-white font-bold text-sm px-5 py-2.5 transition-colors"
          >
            Go to Admin Login
          </Link>
        </div>
      </div>
    )
  }

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-8 w-full">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-500/10 border border-emerald-500/30 px-3 py-1 text-[11px] font-bold text-emerald-500">
            <ShieldCheck className="h-3.5 w-3.5" />
            Administrator Control Center
          </span>
          <h1 className="text-2xl sm:text-3xl font-extrabold text-[var(--wq-fg)] mt-2">
            Platform Users &amp; Section Access
          </h1>
          <p className="text-xs text-[var(--wq-fg-muted)] mt-0.5">
            Signed in as <span className="font-semibold text-[var(--wq-fg)]">{user?.email}</span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <Link
            to="/verification/admin"
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-500 hover:bg-emerald-600 px-3.5 py-2 text-xs font-bold text-white transition-colors"
          >
            <FileCheck2 className="h-3.5 w-3.5" />
            KYC Review Portal
          </Link>
          <button
            onClick={loadAdminData}
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] px-3.5 py-2 text-xs font-semibold text-[var(--wq-fg)] hover:border-emerald-500/50 transition-colors cursor-pointer"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? "animate-spin" : ""}`} />
            Refresh
          </button>
          <button
            onClick={handleAdminSignOut}
            className="inline-flex items-center gap-1.5 rounded-xl border border-red-500/30 bg-red-500/10 px-3.5 py-2 text-xs font-semibold text-red-400 hover:bg-red-500/20 transition-colors cursor-pointer"
          >
            <LogOut className="h-3.5 w-3.5" />
            Admin Logout
          </button>
        </div>
      </div>

      {error && (
        <div className="rounded-xl border border-red-500/30 bg-red-500/10 px-4 py-3 text-xs text-red-400">
          {error}
        </div>
      )}

      {statusBanner && (
        <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-4 py-3 text-xs text-emerald-400 font-medium">
          {statusBanner}
        </div>
      )}

      {/* KPI Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-5">
          <div className="flex items-center justify-between text-xs text-[var(--wq-fg-muted)]">
            <span>Total Users</span>
            <Users className="h-4 w-4 text-emerald-500" />
          </div>
          <div className="mt-2 text-3xl font-black text-[var(--wq-fg)]">{totalUsers}</div>
          <p className="text-[11px] text-[var(--wq-fg-muted)] mt-1">Registered in database</p>
        </div>

        <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-5">
          <div className="flex items-center justify-between text-xs text-[var(--wq-fg-muted)]">
            <span>Active Users</span>
            <CheckCircle2 className="h-4 w-4 text-emerald-500" />
          </div>
          <div className="mt-2 text-3xl font-black text-[var(--wq-fg)]">{activeUsers}</div>
          <p className="text-[11px] text-[var(--wq-fg-muted)] mt-1">Accounts enabled</p>
        </div>

        <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-5">
          <div className="flex items-center justify-between text-xs text-[var(--wq-fg-muted)]">
            <span>Enabled Sections</span>
            <Unlock className="h-4 w-4 text-emerald-500" />
          </div>
          <div className="mt-2 text-3xl font-black text-emerald-500">
            {enabledCount} / {sections.length || 5}
          </div>
          <p className="text-[11px] text-[var(--wq-fg-muted)] mt-1">Accessible to users</p>
        </div>

        <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-5">
          <div className="flex items-center justify-between text-xs text-[var(--wq-fg-muted)]">
            <span>Disabled Sections</span>
            <Lock className="h-4 w-4 text-red-400" />
          </div>
          <div className="mt-2 text-3xl font-black text-red-400">{disabledCount}</div>
          <p className="text-[11px] text-[var(--wq-fg-muted)] mt-1">Blocked in user UI</p>
        </div>
      </div>

      {/* KYC Compliance Queue Summary */}
      <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <FileCheck2 className="h-4 w-4 text-emerald-500" />
              <h2 className="text-lg font-bold text-[var(--wq-fg)]">
                KYC Compliance Queue Summary
              </h2>
            </div>
            <p className="text-xs text-[var(--wq-fg-muted)] mt-0.5">
              {kycUnavailable
                ? "KYC compliance service is currently unreachable."
                : `${kycApplications.length} total statutory verification applications on record.`}
            </p>
          </div>
          <Link
            to="/verification/admin"
            className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-3.5 py-2 text-xs font-bold text-emerald-500 hover:bg-emerald-500/20 transition-colors self-start sm:self-auto"
          >
            <span>Open KYC Review Portal</span>
            <ArrowUpRight className="h-3.5 w-3.5" />
          </Link>
        </div>

        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
          <div className="rounded-xl border border-amber-500/25 bg-amber-500/5 p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-amber-400">
              <span>Under Review</span>
              <Clock className="h-3.5 w-3.5" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">
              {kycUnderReviewCount}
            </div>
          </div>

          <div className="rounded-xl border border-orange-500/25 bg-orange-500/5 p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-orange-400">
              <span>Action Required</span>
              <AlertTriangle className="h-3.5 w-3.5" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">
              {kycActionRequiredCount}
            </div>
          </div>

          <div className="rounded-xl border border-emerald-500/25 bg-emerald-500/5 p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-emerald-500">
              <span>Approved</span>
              <CheckCircle2 className="h-3.5 w-3.5" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">
              {kycApprovedCount}
            </div>
          </div>

          <div className="rounded-xl border border-red-500/25 bg-red-500/5 p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-red-400">
              <span>Rejected</span>
              <XCircle className="h-3.5 w-3.5" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">
              {kycRejectedCount}
            </div>
          </div>
        </div>
      </div>

      {/* Section Controls */}
      <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-6 space-y-4">
        <div>
          <h2 className="text-lg font-bold text-[var(--wq-fg)]">
            Section Access Controls
          </h2>
          <p className="text-xs text-[var(--wq-fg-muted)]">
            Disable any section below to immediately block users from accessing its UI and navigation links.
          </p>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {sections.map((section) => {
            const isToggling = togglingKey === section.sectionKey
            return (
              <div
                key={section.sectionKey}
                className={`rounded-xl border p-4 flex flex-col justify-between gap-4 transition-colors ${
                  section.enabled
                    ? "border-emerald-500/25 bg-[var(--wq-bg)]"
                    : "border-red-500/30 bg-red-500/5"
                }`}
              >
                <div className="flex items-start justify-between gap-3">
                  <div className="flex items-center gap-3">
                    <div
                      className={`h-10 w-10 rounded-xl flex items-center justify-center ${
                        section.enabled
                          ? "bg-emerald-500/10 text-emerald-500"
                          : "bg-red-500/10 text-red-400"
                      }`}
                    >
                      {SECTION_ICONS[section.sectionKey]}
                    </div>
                    <div>
                      <h3 className="text-sm font-bold text-[var(--wq-fg)]">{section.label}</h3>
                      <span
                        className={`inline-flex items-center gap-1 text-[11px] font-bold ${
                          section.enabled ? "text-emerald-500" : "text-red-400"
                        }`}
                      >
                        {section.enabled ? (
                          <>
                            <CheckCircle2 className="h-3 w-3" /> Enabled
                          </>
                        ) : (
                          <>
                            <XCircle className="h-3 w-3" /> Disabled
                          </>
                        )}
                      </span>
                    </div>
                  </div>
                </div>

                <p className="text-xs text-[var(--wq-fg-muted)] leading-relaxed">
                  {section.description}
                </p>

                <button
                  type="button"
                  disabled={isToggling}
                  onClick={() => handleToggleSection(section)}
                  className={`w-full rounded-xl py-2 px-3 text-xs font-bold transition-colors cursor-pointer disabled:opacity-50 ${
                    section.enabled
                      ? "bg-red-500/10 hover:bg-red-500/20 text-red-400 border border-red-500/30"
                      : "bg-emerald-500 hover:bg-emerald-600 text-white"
                  }`}
                >
                  {isToggling
                    ? "Updating..."
                    : section.enabled
                    ? `Disable ${section.label}`
                    : `Enable ${section.label}`}
                </button>
              </div>
            )
          })}
        </div>
      </div>

      {/* All Users Table */}
      <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-6 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <h2 className="text-lg font-bold text-[var(--wq-fg)]">
              Registered Users ({totalUsers})
            </h2>
            <p className="text-xs text-[var(--wq-fg-muted)]">
              Complete list of platform users and their usernames.
            </p>
          </div>

          <div className="relative w-full sm:w-72">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--wq-fg-muted)]" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Search username, name, email..."
              className="w-full rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] pl-9 pr-3 py-2 text-xs text-[var(--wq-fg)] outline-none focus:border-emerald-500"
            />
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="border-b border-[var(--wq-border)] text-[11px] uppercase tracking-wider text-[var(--wq-fg-muted)]">
                <th className="py-3 px-3">#</th>
                <th className="py-3 px-3">Username</th>
                <th className="py-3 px-3">User Name</th>
                <th className="py-3 px-3">Email</th>
                <th className="py-3 px-3">Role</th>
                <th className="py-3 px-3">Status</th>
                <th className="py-3 px-3">Joined</th>
                <th className="py-3 px-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[var(--wq-border)] text-xs">
              {filteredUsers.length === 0 ? (
                <tr>
                  <td colSpan={8} className="py-8 text-center text-[var(--wq-fg-muted)]">
                    {loading ? "Loading users..." : "No matching users found."}
                  </td>
                </tr>
              ) : (
                filteredUsers.map((u, idx) => {
                  const isRowAdmin = u.primaryRole?.toUpperCase() === "ADMIN"
                  const isBusy = actionUserId === u.id
                  return (
                  <tr key={u.id} className="hover:bg-[var(--wq-bg)]/60">
                    <td className="py-3 px-3 text-[var(--wq-fg-muted)]">{idx + 1}</td>
                    <td className="py-3 px-3 font-mono font-semibold text-emerald-500">
                      @{u.username}
                    </td>
                    <td className="py-3 px-3 font-semibold text-[var(--wq-fg)]">
                      {u.displayName || `${u.firstName || ""} ${u.lastName || ""}`.trim() || u.username}
                    </td>
                    <td className="py-3 px-3 text-[var(--wq-fg-muted)]">{u.email}</td>
                    <td className="py-3 px-3">
                      <span
                        className={`inline-flex rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                          isRowAdmin
                            ? "bg-purple-500/15 text-purple-400 border border-purple-500/30"
                            : "bg-slate-500/15 text-[var(--wq-fg-muted)] border border-[var(--wq-border)]"
                        }`}
                      >
                        {isRowAdmin ? "ADMIN" : "USER"}
                      </span>
                    </td>
                    <td className="py-3 px-3">
                      <span
                        className={`inline-flex rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                          u.isActive
                            ? "bg-emerald-500/15 text-emerald-500"
                            : "bg-red-500/15 text-red-400"
                        }`}
                      >
                        {u.isActive ? "Active" : "Banned"}
                      </span>
                    </td>
                    <td className="py-3 px-3 text-[var(--wq-fg-muted)]">
                      {u.createdAt ? new Date(u.createdAt).toLocaleDateString() : "—"}
                    </td>
                    <td className="py-3 px-3">
                      <div className="flex items-center justify-end gap-1.5">
                        <button
                          type="button"
                          onClick={() => handleViewUser(u)}
                          title="View User Details"
                          className="inline-flex items-center gap-1 rounded-lg border border-[var(--wq-border)] bg-[var(--wq-bg)] px-2 py-1 text-[11px] font-semibold text-[var(--wq-fg)] hover:border-emerald-500/50 transition-colors cursor-pointer"
                        >
                          <Eye className="h-3.5 w-3.5 text-emerald-500" />
                          <span>View</span>
                        </button>
                        {!isRowAdmin && (
                          <>
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => handleToggleBan(u)}
                              title={u.isActive ? "Ban User" : "Unban User"}
                              className={`inline-flex items-center gap-1 rounded-lg border px-2 py-1 text-[11px] font-semibold transition-colors cursor-pointer disabled:opacity-50 ${
                                u.isActive
                                  ? "border-amber-500/30 bg-amber-500/10 text-amber-400 hover:bg-amber-500/20"
                                  : "border-emerald-500/30 bg-emerald-500/10 text-emerald-500 hover:bg-emerald-500/20"
                              }`}
                            >
                              {u.isActive ? (
                                <>
                                  <Ban className="h-3.5 w-3.5" />
                                  <span>Ban</span>
                                </>
                              ) : (
                                <>
                                  <UserCheck className="h-3.5 w-3.5" />
                                  <span>Unban</span>
                                </>
                              )}
                            </button>
                            <button
                              type="button"
                              disabled={isBusy}
                              onClick={() => setConfirmDeleteUser(u)}
                              title="Delete User"
                              className="inline-flex items-center gap-1 rounded-lg border border-red-500/30 bg-red-500/10 px-2 py-1 text-[11px] font-semibold text-red-400 hover:bg-red-500/20 transition-colors cursor-pointer disabled:opacity-50"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                              <span>Delete</span>
                            </button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                )})
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Community Hubs & Activity */}
      <div className="rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-6 space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
          <div>
            <div className="flex items-center gap-2">
              <Layers className="h-4 w-4 text-emerald-500" />
              <h2 className="text-lg font-bold text-[var(--wq-fg)]">
                Community Hubs &amp; Activity
              </h2>
            </div>
            <p className="text-xs text-[var(--wq-fg-muted)] mt-0.5">
              {communityUnavailable
                ? "Community Node service is currently unreachable — hub and feed data unavailable."
                : "Overview of all platform community hubs, member counts, and recent posts."}
            </p>
          </div>
        </div>

        {/* Community Summary Pills/Cards */}
        <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
          <div className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-[var(--wq-fg-muted)]">
              <span>Total Hubs</span>
              <Layers className="h-3.5 w-3.5 text-emerald-500" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">{totalHubs}</div>
          </div>

          <div className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-[var(--wq-fg-muted)]">
              <span>Public vs Private</span>
              <Globe className="h-3.5 w-3.5 text-emerald-500" />
            </div>
            <div className="mt-1.5 text-lg font-black text-[var(--wq-fg)]">
              <span className="text-emerald-500">{publicHubsCount}</span> Public{" "}
              <span className="text-[var(--wq-fg-muted)] font-normal">/</span>{" "}
              <span className="text-amber-400">{privateHubsCount}</span> Private
            </div>
          </div>

          <div className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-[var(--wq-fg-muted)]">
              <span>Total Hub Members</span>
              <Users className="h-3.5 w-3.5 text-emerald-500" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">{totalHubMembers}</div>
          </div>

          <div className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] p-4">
            <div className="flex items-center justify-between text-[11px] font-semibold text-[var(--wq-fg-muted)]">
              <span>Total Hub Posts</span>
              <MessageSquare className="h-3.5 w-3.5 text-emerald-500" />
            </div>
            <div className="mt-1.5 text-2xl font-black text-[var(--wq-fg)]">{totalHubPosts}</div>
          </div>
        </div>

        {/* All Community Hubs Table */}
        <div className="space-y-3">
          <div className="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
            <h3 className="text-sm font-bold text-[var(--wq-fg)]">
              All Community Hubs ({communities.length})
            </h3>
            <div className="relative w-full sm:w-72">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--wq-fg-muted)]" />
              <input
                type="text"
                value={hubSearchQuery}
                onChange={(e) => setHubSearchQuery(e.target.value)}
                placeholder="Search hub name, slug, category, owner..."
                className="w-full rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] pl-9 pr-3 py-2 text-xs text-[var(--wq-fg)] outline-none focus:border-emerald-500"
              />
            </div>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left border-collapse">
              <thead>
                <tr className="border-b border-[var(--wq-border)] text-[11px] uppercase tracking-wider text-[var(--wq-fg-muted)]">
                  <th className="py-3 px-3">Name</th>
                  <th className="py-3 px-3">Categories / Slug</th>
                  <th className="py-3 px-3">Owner</th>
                  <th className="py-3 px-3">Visibility</th>
                  <th className="py-3 px-3">Members</th>
                  <th className="py-3 px-3">Posts</th>
                  <th className="py-3 px-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--wq-border)] text-xs">
                {filteredHubs.length === 0 ? (
                  <tr>
                    <td colSpan={7} className="py-8 text-center text-[var(--wq-fg-muted)]">
                      {communityUnavailable
                        ? "Community service offline."
                        : "No matching community hubs found."}
                    </td>
                  </tr>
                ) : (
                  filteredHubs.map((hub) => {
                    const members = hub.memberCount ?? hub.membersCount ?? 0
                    const posts = hub.postCount ?? 0
                    const isDeleting = deletingHubId === hub.id
                    return (
                      <tr key={hub.id} className="hover:bg-[var(--wq-bg)]/60">
                        <td className="py-3 px-3 font-semibold text-[var(--wq-fg)]">
                          {hub.name}
                        </td>
                        <td className="py-3 px-3">
                          <div className="flex flex-wrap items-center gap-1">
                            {hub.slug && (
                              <span className="font-mono text-[11px] text-[var(--wq-fg-muted)]">
                                /{hub.slug}
                              </span>
                            )}
                            {(hub.categories || []).slice(0, 2).map((cat) => (
                              <span
                                key={cat}
                                className="inline-flex rounded-full bg-slate-500/15 border border-[var(--wq-border)] px-2 py-0.5 text-[10px] font-semibold text-[var(--wq-fg-muted)]"
                              >
                                {cat}
                              </span>
                            ))}
                          </div>
                        </td>
                        <td className="py-3 px-3 text-[var(--wq-fg-muted)]">
                          {hub.ownerName ||
                            (hub.ownerUsername ? `@${hub.ownerUsername}` : null) ||
                            hub.createdBy ||
                            "—"}
                        </td>
                        <td className="py-3 px-3">
                          <span
                            className={`inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-[10px] font-bold ${
                              hub.isPrivate
                                ? "bg-amber-500/15 text-amber-400 border border-amber-500/30"
                                : "bg-emerald-500/15 text-emerald-500 border border-emerald-500/30"
                            }`}
                          >
                            {hub.isPrivate ? (
                              <>
                                <Lock className="h-2.5 w-2.5" /> Private
                              </>
                            ) : (
                              <>
                                <Globe className="h-2.5 w-2.5" /> Public
                              </>
                            )}
                          </span>
                        </td>
                        <td className="py-3 px-3 font-semibold text-[var(--wq-fg)]">
                          {members}
                        </td>
                        <td className="py-3 px-3 font-semibold text-[var(--wq-fg)]">
                          {posts}
                        </td>
                        <td className="py-3 px-3">
                          <div className="flex items-center justify-end gap-1.5">
                            <Link
                              to={`/community/${hub.id}`}
                              className="inline-flex items-center gap-1 rounded-lg border border-[var(--wq-border)] bg-[var(--wq-bg)] px-2.5 py-1 text-[11px] font-semibold text-[var(--wq-fg)] hover:border-emerald-500/50 transition-colors"
                            >
                              <span>Open Hub</span>
                              <ExternalLink className="h-3 w-3 text-emerald-500" />
                            </Link>
                            <button
                              type="button"
                              disabled={isDeleting}
                              onClick={() => setConfirmDeleteHub(hub)}
                              title="Delete Community Hub"
                              className="inline-flex items-center gap-1 rounded-lg border border-red-500/30 bg-red-500/10 px-2.5 py-1 text-[11px] font-semibold text-red-400 hover:bg-red-500/20 transition-colors cursor-pointer disabled:opacity-50"
                            >
                              <Trash2 className="h-3 w-3" />
                              <span>Delete</span>
                            </button>
                          </div>
                        </td>
                      </tr>
                    )
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>

        {/* Recent Community Posts (Top 10) */}
        <div className="space-y-3 pt-2 border-t border-[var(--wq-border)]">
          <h3 className="text-sm font-bold text-[var(--wq-fg)]">
            Recent Community Posts (Top 10)
          </h3>
          {recentPosts.length === 0 ? (
            <div className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] p-6 text-center text-xs text-[var(--wq-fg-muted)]">
              {communityUnavailable
                ? "Unable to load recent posts while community service is offline."
                : "No recent community posts found."}
            </div>
          ) : (
            <div className="divide-y divide-[var(--wq-border)] rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)]">
              {recentPosts.map((post) => {
                const authorName =
                  post.author?.displayName ||
                  post.author?.username ||
                  "Community Member"
                const preview = (post.content || "").trim() || "(Media / Link post)"
                return (
                  <div
                    key={post.id}
                    className="p-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3 hover:bg-[var(--wq-bg-surface)]/50 transition-colors"
                  >
                    <div className="space-y-1 min-w-0">
                      <div className="flex flex-wrap items-center gap-2 text-xs">
                        <span className="font-bold text-[var(--wq-fg)]">{authorName}</span>
                        {post.author?.username && (
                          <span className="font-mono text-[11px] text-emerald-500">
                            @{post.author.username}
                          </span>
                        )}
                        {post.communityName && (
                          <span className="rounded-full bg-emerald-500/10 border border-emerald-500/25 px-2 py-0.5 text-[10px] font-semibold text-emerald-500">
                            {post.communityName}
                          </span>
                        )}
                      </div>
                      <p className="text-xs text-[var(--wq-fg-muted)] line-clamp-2">
                        {preview}
                      </p>
                    </div>

                    <div className="flex items-center gap-4 shrink-0 text-[11px] text-[var(--wq-fg-muted)]">
                      <span className="inline-flex items-center gap-1">
                        <Heart className="h-3.5 w-3.5 text-rose-400" />
                        {post.likesCount ?? 0}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <MessageSquare className="h-3.5 w-3.5 text-emerald-500" />
                        {post.commentsCount ?? 0}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <Clock className="h-3.5 w-3.5" />
                        {post.createdAt ? new Date(post.createdAt).toLocaleString() : "—"}
                      </span>
                    </div>
                  </div>
                )
              })}
            </div>
          )}
        </div>
      </div>

      {/* View User Details Modal */}
      {selectedUser && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-xs p-4">
          <div className="w-full max-w-lg rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-6 shadow-2xl space-y-5">
            <div className="flex items-start justify-between gap-3 border-b border-[var(--wq-border)] pb-3">
              <div>
                <span className="text-[10px] font-bold uppercase tracking-wider text-emerald-500">
                  User Profile
                </span>
                <h3 className="text-lg font-extrabold text-[var(--wq-fg)]">
                  {selectedUser.displayName || `${selectedUser.firstName || ""} ${selectedUser.lastName || ""}`.trim() || selectedUser.username}
                </h3>
                <p className="text-xs font-mono text-emerald-500">@{selectedUser.username}</p>
              </div>
              <button
                type="button"
                onClick={() => setSelectedUser(null)}
                className="rounded-lg p-1.5 text-[var(--wq-fg-muted)] hover:bg-[var(--wq-bg)] hover:text-[var(--wq-fg)] cursor-pointer"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-3 text-xs">
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Email</span>
                <span className="font-semibold text-[var(--wq-fg)] break-all">{selectedUser.email}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Role &amp; Status</span>
                <span className="font-semibold text-[var(--wq-fg)]">
                  {selectedUser.primaryRole?.toUpperCase() === "ADMIN" ? "ADMIN" : "USER"} ·{" "}
                  <span className={selectedUser.isActive ? "text-emerald-500" : "text-red-400"}>
                    {selectedUser.isActive ? "Active" : "Banned"}
                  </span>
                </span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Age</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.age ?? "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Date of Birth</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.dateOfBirth || "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Gender</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.gender || "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Occupation</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.occupation || "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">City</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.city || "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">State</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.state || "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Country</span>
                <span className="font-semibold text-[var(--wq-fg)]">{selectedUser.country || "—"}</span>
              </div>
              <div>
                <span className="text-[10px] uppercase text-[var(--wq-fg-muted)] block font-bold">Joined</span>
                <span className="font-semibold text-[var(--wq-fg)]">
                  {selectedUser.createdAt ? new Date(selectedUser.createdAt).toLocaleString() : "—"}
                </span>
              </div>
            </div>

            <div className="flex items-center justify-end gap-2 border-t border-[var(--wq-border)] pt-3">
              {selectedUser.primaryRole?.toUpperCase() !== "ADMIN" && (
                <>
                  <button
                    type="button"
                    disabled={actionUserId === selectedUser.id}
                    onClick={() => handleToggleBan(selectedUser)}
                    className={`inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-xs font-bold cursor-pointer ${
                      selectedUser.isActive
                        ? "bg-amber-500/15 text-amber-400 border border-amber-500/30 hover:bg-amber-500/25"
                        : "bg-emerald-500 text-white hover:bg-emerald-600"
                    }`}
                  >
                    {selectedUser.isActive ? "Ban User" : "Unban User"}
                  </button>
                  <button
                    type="button"
                    disabled={actionUserId === selectedUser.id}
                    onClick={() => setConfirmDeleteUser(selectedUser)}
                    className="inline-flex items-center gap-1.5 rounded-xl bg-red-500/15 border border-red-500/30 px-3.5 py-2 text-xs font-bold text-red-400 hover:bg-red-500/25 cursor-pointer"
                  >
                    Delete User
                  </button>
                </>
              )}
              <button
                type="button"
                onClick={() => setSelectedUser(null)}
                className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] px-4 py-2 text-xs font-semibold text-[var(--wq-fg)] cursor-pointer"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Confirm Delete Modal */}
      {confirmDeleteUser && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-xs p-4">
          <div className="w-full max-w-sm rounded-2xl border border-red-500/30 bg-[var(--wq-bg-surface)] p-6 shadow-2xl space-y-4">
            <h3 className="text-base font-extrabold text-[var(--wq-fg)]">
              Delete User Account?
            </h3>
            <p className="text-xs text-[var(--wq-fg-muted)] leading-relaxed">
              This will permanently delete <span className="font-bold text-[var(--wq-fg)]">@{confirmDeleteUser.username}</span> ({confirmDeleteUser.email}). This action cannot be undone.
            </p>
            <div className="flex items-center justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setConfirmDeleteUser(null)}
                className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] px-3.5 py-2 text-xs font-semibold text-[var(--wq-fg)] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={actionUserId === confirmDeleteUser.id}
                onClick={() => handleDeleteUser(confirmDeleteUser)}
                className="rounded-xl bg-red-500 hover:bg-red-600 px-3.5 py-2 text-xs font-bold text-white cursor-pointer disabled:opacity-50"
              >
                {actionUserId === confirmDeleteUser.id ? "Deleting..." : "Confirm Delete"}
              </button>
            </div>
          </div>
        </div>
      )}
      {/* Confirm Delete Hub Modal */}
      {confirmDeleteHub && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-xs p-4">
          <div className="w-full max-w-sm rounded-2xl border border-red-500/30 bg-[var(--wq-bg-surface)] p-6 shadow-2xl space-y-4">
            <h3 className="text-base font-extrabold text-[var(--wq-fg)]">
              Delete Community Hub?
            </h3>
            <p className="text-xs text-[var(--wq-fg-muted)] leading-relaxed">
              This will permanently delete{" "}
              <span className="font-bold text-[var(--wq-fg)]">{confirmDeleteHub.name}</span>{" "}
              {confirmDeleteHub.slug ? `(/${confirmDeleteHub.slug})` : ""}. This action cannot be undone.
            </p>
            <div className="flex items-center justify-end gap-2 pt-2">
              <button
                type="button"
                onClick={() => setConfirmDeleteHub(null)}
                className="rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] px-3.5 py-2 text-xs font-semibold text-[var(--wq-fg)] cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deletingHubId === confirmDeleteHub.id}
                onClick={() => handleDeleteHub(confirmDeleteHub)}
                className="rounded-xl bg-red-500 hover:bg-red-600 px-3.5 py-2 text-xs font-bold text-white cursor-pointer disabled:opacity-50"
              >
                {deletingHubId === confirmDeleteHub.id ? "Deleting..." : "Confirm Delete"}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
