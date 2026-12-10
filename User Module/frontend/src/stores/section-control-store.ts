import { create } from "zustand"
import { adminService, SectionKey } from "@/services/admin/adminService"

export type SectionStatusMap = Record<SectionKey, boolean>

const DEFAULT_SECTIONS: SectionStatusMap = {
  explore: true,
  venture: true,
  market: true,
  holding: true,
  community: true,
}

interface SectionControlState {
  sections: SectionStatusMap
  userBanned: boolean
  loaded: boolean
  loading: boolean
  fetchSectionStatus: (userId?: string) => Promise<void>
  setSectionsMap: (statusMap: Partial<Record<SectionKey, boolean>>) => void
}

export const useSectionControlStore = create<SectionControlState>((set) => ({
  sections: { ...DEFAULT_SECTIONS },
  userBanned: false,
  loaded: false,
  loading: false,
  fetchSectionStatus: async (userId?: string) => {
    set({ loading: true })
    try {
      const { sections, userBanned } = await adminService.getPublicAccessStatus(userId)
      if (sections) {
        set({
          sections: {
            explore: sections.explore ?? true,
            venture: sections.venture ?? true,
            market: sections.market ?? true,
            holding: sections.holding ?? true,
            community: sections.community ?? true,
          },
          userBanned,
          loaded: true,
          loading: false,
        })
        return
      }
    } catch {
      // Keep default/current values if backend is momentarily unavailable
    }
    set({ loaded: true, loading: false })
  },
  setSectionsMap: (statusMap) =>
    set((state) => ({
      sections: {
        ...state.sections,
        ...statusMap,
      },
      loaded: true,
    })),
}))

export function getSectionKeyForPath(pathname: string): SectionKey | null {
  const path = pathname.toLowerCase()
  if (path === "/explore" || path.startsWith("/explore/") || path === "/startups" || path.startsWith("/startups/") || path === "/companies" || path.startsWith("/companies/")) {
    return "explore"
  }
  if (path === "/venture" || path.startsWith("/venture/") || path === "/ventures" || path.startsWith("/ventures/")) {
    return "venture"
  }
  if (path === "/market" || path.startsWith("/market/") || path === "/markets" || path.startsWith("/markets/") || path === "/marketspage") {
    return "market"
  }
  if (path === "/holding" || path.startsWith("/holding/") || path === "/holdings" || path.startsWith("/holdings/")) {
    return "holding"
  }
  if (path === "/community" || path.startsWith("/community/")) {
    return "community"
  }
  return null
}
