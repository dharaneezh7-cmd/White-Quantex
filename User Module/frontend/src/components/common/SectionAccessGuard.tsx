import React, { useEffect } from "react"
import { Link, useLocation } from "react-router"
import { Lock, ShieldAlert, ArrowLeft } from "lucide-react"
import { getSectionKeyForPath, useSectionControlStore } from "@/stores/section-control-store"
import { useAuthStore } from "@/stores/auth-store"

const SECTION_LABELS: Record<string, string> = {
  explore: "Explore",
  venture: "Venture",
  market: "Market",
  holding: "Holding",
  community: "Community",
}

export function SectionAccessGuard({ children }: { children: React.ReactNode }) {
  const location = useLocation()
  const { sections, userBanned, fetchSectionStatus } = useSectionControlStore()
  const { user } = useAuthStore()

  useEffect(() => {
    fetchSectionStatus(user?.id)
  }, [location.pathname, user?.id, fetchSectionStatus])

  const sectionKey = getSectionKeyForPath(location.pathname)
  const isDisabled = sectionKey !== null && sections[sectionKey] === false
  const isCommunityBanned = sectionKey === "community" && (userBanned || user?.isActive === false)

  if ((isDisabled || isCommunityBanned) && sectionKey) {
    const label = SECTION_LABELS[sectionKey] || sectionKey
    const isAdmin = user?.primaryRole?.toUpperCase() === "ADMIN"

    return (
      <div className="min-h-[calc(100dvh-8rem)] flex items-center justify-center px-4 py-12">
        <div className="max-w-md w-full rounded-2xl border border-red-500/30 bg-[var(--wq-bg-surface)] p-8 text-center shadow-xl space-y-4">
          <div className="mx-auto h-14 w-14 rounded-2xl bg-red-500/10 border border-red-500/30 flex items-center justify-center text-red-400">
            <Lock className="h-7 w-7" />
          </div>
          <span className="inline-flex items-center gap-1.5 rounded-full bg-red-500/10 border border-red-500/30 px-3 py-1 text-[11px] font-bold text-red-400">
            <ShieldAlert className="h-3.5 w-3.5" />
            Access Restricted
          </span>
          <h1 className="text-2xl font-extrabold text-[var(--wq-fg)]">
            {isCommunityBanned ? "Community Unavailable" : `${label} Section Disabled`}
          </h1>
          <p className="text-sm text-[var(--wq-fg-muted)] leading-relaxed">
            {isCommunityBanned ? (
              "Community is currently unavailable for your account."
            ) : (
              <>
                The <span className="font-semibold text-[var(--wq-fg)]">{label}</span> section is currently disabled by the administrator. Users cannot access this section&apos;s UI until it is re-enabled.
              </>
            )}
          </p>
          <div className="pt-2 flex flex-wrap items-center justify-center gap-3">
            <Link
              to="/dashboard"
              className="inline-flex items-center gap-1.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] px-4 py-2 text-xs font-semibold text-[var(--wq-fg)] hover:border-emerald-500/50 transition-colors"
            >
              <ArrowLeft className="h-3.5 w-3.5" />
              Go to Dashboard
            </Link>
            {isAdmin && (
              <Link
                to="/dashboard/admin"
                className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-500 hover:bg-emerald-600 px-4 py-2 text-xs font-bold text-white transition-colors"
              >
                Open Admin Controls
              </Link>
            )}
          </div>
        </div>
      </div>
    )
  }

  return <>{children}</>
}
