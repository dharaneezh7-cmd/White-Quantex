import { useState, useEffect, useCallback } from "react"

const DEFAULT_STORAGE_KEY = "wq_market_watchlist"
const WATCHLIST_EVENT = "wq-watchlist-updated"

function readWatchlistFromStorage(storageKey: string): string[] {
  if (typeof window === "undefined") return []
  try {
    const stored = localStorage.getItem(storageKey)
    if (stored) {
      const parsed = JSON.parse(stored)
      if (Array.isArray(parsed)) {
        return Array.from(
          new Set(
            parsed
              .map((s) => String(s || "").toUpperCase().trim())
              .filter(Boolean)
          )
        )
      }
    }
  } catch {
    // ignore storage parse errors
  }
  return []
}

function writeWatchlistToStorage(storageKey: string, items: string[]) {
  if (typeof window === "undefined") return
  try {
    localStorage.setItem(storageKey, JSON.stringify(items))
    window.dispatchEvent(new CustomEvent(WATCHLIST_EVENT, { detail: { storageKey } }))
  } catch {
    // ignore storage write errors
  }
}

export function useStockWatchlist(storageKey: string = DEFAULT_STORAGE_KEY) {
  const [watchlist, setWatchlist] = useState<string[]>(() =>
    readWatchlistFromStorage(storageKey)
  )

  useEffect(() => {
    setWatchlist(readWatchlistFromStorage(storageKey))
  }, [storageKey])

  useEffect(() => {
    if (typeof window === "undefined") return

    const handleCustomUpdate = (e: Event) => {
      const customEvent = e as CustomEvent<{ storageKey?: string }>
      if (!customEvent.detail?.storageKey || customEvent.detail.storageKey === storageKey) {
        setWatchlist(readWatchlistFromStorage(storageKey))
      }
    }

    const handleStorageChange = (e: StorageEvent) => {
      if (e.key === storageKey || e.key === null) {
        setWatchlist(readWatchlistFromStorage(storageKey))
      }
    }

    window.addEventListener(WATCHLIST_EVENT, handleCustomUpdate)
    window.addEventListener("storage", handleStorageChange)
    return () => {
      window.removeEventListener(WATCHLIST_EVENT, handleCustomUpdate)
      window.removeEventListener("storage", handleStorageChange)
    }
  }, [storageKey])

  const isWatched = useCallback(
    (symbol: string) => {
      if (!symbol) return false
      return watchlist.includes(symbol.toUpperCase().trim())
    },
    [watchlist]
  )

  const toggleWatchlist = useCallback(
    (symbol: string) => {
      if (!symbol) return
      const clean = symbol.toUpperCase().trim()
      if (!clean) return
      const current = readWatchlistFromStorage(storageKey)
      const next = current.includes(clean)
        ? current.filter((s) => s !== clean)
        : [...current, clean]
      writeWatchlistToStorage(storageKey, next)
      setWatchlist(next)
    },
    [storageKey]
  )

  return {
    watchlist,
    isWatched,
    toggleWatchlist,
  }
}
