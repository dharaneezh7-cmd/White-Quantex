import React from "react"
import { QueryClientProvider } from "@tanstack/react-query"
import { queryClient } from "../lib/query-client"
import { ThemeProvider } from "../context/ThemeContext"
import { Navbar } from "./layout/Navbar"
import { Footer } from "./layout/Footer"
import { BottomNavigation } from "./layout/BottomNavigation"
import { PageProgressBar, PageTransitionWrapper } from "./common/PageLoader"
import { SectionAccessGuard } from "./common/SectionAccessGuard"
import { BackendConnectionGate } from "./common/BackendConnectionGate"
import { useActivityTracker } from "../hooks/useActivityTracker"

function ActivityTrackerListener() {
  useActivityTracker()
  return null
}

export function Providers({ children }: { children: React.ReactNode }) {
  return (
    <QueryClientProvider client={queryClient}>
      <ThemeProvider>
        <BackendConnectionGate>
          <div className="flex min-h-dvh flex-col bg-[var(--wq-bg)] text-[var(--wq-fg)]">
            <PageProgressBar />
            <ActivityTrackerListener />
            <Navbar />
            <main className="w-full flex-1 pt-16 pb-16 md:pb-0 flex flex-col">
              <PageTransitionWrapper>
                <SectionAccessGuard>{children}</SectionAccessGuard>
              </PageTransitionWrapper>
            </main>
            <Footer />
            <BottomNavigation />
          </div>
        </BackendConnectionGate>
      </ThemeProvider>
    </QueryClientProvider>
  )
}
