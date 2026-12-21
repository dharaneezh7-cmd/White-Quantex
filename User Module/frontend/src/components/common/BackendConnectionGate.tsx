import React, { useEffect, useState } from "react"
import { springApi } from "@/services/api/client"
import { useSectionControlStore } from "@/stores/section-control-store"

export function BackendConnectionGate({ children }: { children: React.ReactNode }) {
  const [connected, setConnected] = useState(false)
  const [attempt, setAttempt] = useState(1)

  useEffect(() => {
    let active = true
    let retryTimer: ReturnType<typeof setTimeout> | null = null

    const checkBackend = async () => {
      try {
        const res = await springApi.get("/sections/status", { timeout: 4000 })
        if (!active) return
        const sections = res?.data?.data?.sections
        if (sections) {
          useSectionControlStore.getState().setSectionsMap(sections)
        }
        setConnected(true)
      } catch {
        if (!active) return
        setAttempt((prev) => prev + 1)
        retryTimer = setTimeout(checkBackend, 2000)
      }
    }

    checkBackend()

    return () => {
      active = false
      if (retryTimer) {
        clearTimeout(retryTimer)
      }
    }
  }, [])

  if (!connected) {
    return (
      <div className="flex min-h-dvh w-full flex-col items-center justify-center bg-black px-6 text-center">
        <div className="relative flex items-center justify-center w-20 h-20 mb-6">
          <div className="absolute inset-0 rounded-full bg-[#00d09c]/15 animate-ping" />
          <div className="absolute inset-0 rounded-full border-2 border-dashed border-[#00d09c]/30 animate-[spin_4s_linear_infinite]" />
          <div className="absolute inset-1.5 rounded-full border-2 border-t-[#00d09c] border-r-transparent border-b-[#00d09c]/40 border-l-transparent animate-spin" />
          <div className="w-10 h-10 rounded-full bg-[#00d09c]/10 border border-[#00d09c]/40 flex items-center justify-center shadow-[0_0_16px_rgba(0,208,156,0.3)]">
            <span className="text-xs font-black tracking-widest text-[#00d09c]">WQ</span>
          </div>
        </div>

        <h2 className="text-lg font-extrabold tracking-tight text-white">
          Good Things Take Time.
        </h2>
        <p className="mt-1.5 text-xs font-semibold tracking-wider uppercase text-zinc-400 animate-pulse">
          Loading...
        </p>
      </div>
    )
  }

  return <>{children}</>
}
