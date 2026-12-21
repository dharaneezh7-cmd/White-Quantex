import React, { useEffect, useRef, useState } from "react"
import { useLocation, useNavigate } from "react-router"
import { X, MessageCircle } from "lucide-react"
import { useAuthStore } from "@/stores/auth-store"
import { getSocket } from "@/services/chat/socketClient"

interface ToastMessage {
  id: string
  conversationId: string
  senderName: string
  senderAvatar?: string
  preview: string
}

function playNotificationChime() {
  try {
    const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext
    if (!AudioCtx) return
    const ctx = new AudioCtx()
    const now = ctx.currentTime

    const osc = ctx.createOscillator()
    const gain = ctx.createGain()
    osc.type = "sine"
    osc.frequency.setValueAtTime(587.33, now) // D5
    osc.frequency.exponentialRampToValueAtTime(880, now + 0.08) // A5

    gain.gain.setValueAtTime(0.001, now)
    gain.gain.exponentialRampToValueAtTime(0.08, now + 0.02)
    gain.gain.exponentialRampToValueAtTime(0.001, now + 0.22)

    osc.connect(gain)
    gain.connect(ctx.destination)
    osc.start(now)
    osc.stop(now + 0.24)
    osc.onended = () => {
      ctx.close().catch(() => {})
    }
  } catch {
    // Ignore audio errors (e.g. autoplay policy)
  }
}

function getInitials(name: string): string {
  const parts = name.trim().split(/\s+/)
  if (parts.length >= 2) {
    return `${parts[0][0]}${parts[1][0]}`.toUpperCase()
  }
  return name.slice(0, 2).toUpperCase() || "?"
}

export function MessagePushListener() {
  const { user, isAuthenticated } = useAuthStore()
  const navigate = useNavigate()
  const location = useLocation()
  const [toast, setToast] = useState<ToastMessage | null>(null)
  const dismissTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const permissionRequestedRef = useRef(false)
  const lastNotifiedIdRef = useRef<string | null>(null)
  const locationRef = useRef(location)
  locationRef.current = location

  // Request browser Notification permission once when authenticated if default
  useEffect(() => {
    if (!isAuthenticated || !user || permissionRequestedRef.current) return
    if (typeof Notification === "undefined" || Notification.permission !== "default") return

    const requestOnce = () => {
      if (permissionRequestedRef.current) return
      permissionRequestedRef.current = true
      Notification.requestPermission().catch(() => {})
      window.removeEventListener("pointerdown", requestOnce)
      window.removeEventListener("keydown", requestOnce)
    }

    window.addEventListener("pointerdown", requestOnce, { once: true })
    window.addEventListener("keydown", requestOnce, { once: true })

    return () => {
      window.removeEventListener("pointerdown", requestOnce)
      window.removeEventListener("keydown", requestOnce)
    }
  }, [isAuthenticated, user])

  useEffect(() => {
    if (!isAuthenticated || !user?.id) return

    const socket = getSocket(user.id, user.username)

    const joinUserRoom = () => {
      socket.emit("join_user", user.id)
      socket.emit("user:join", { userId: user.id })
    }

    if (socket.connected) {
      joinUserRoom()
    }
    socket.on("connect", joinUserRoom)

    const handleNewMessage = (payload: Record<string, unknown>) => {
      const msg = (payload?.message as Record<string, unknown>) || payload
      if (!msg) return

      const senderId = String(msg.senderId ?? msg.senderWqUserId ?? msg.sender_id ?? "")
      if (!senderId || senderId === String(user.id)) return

      const conversationId = String(msg.conversationId ?? msg.conversation_id ?? "")
      if (!conversationId) return

      const senderObj = (msg.sender as Record<string, unknown>) || {}
      const senderName = String(
        msg.senderName ??
          msg.sender_name ??
          senderObj.displayName ??
          senderObj.username ??
          "New Message"
      )
      const senderAvatar =
        typeof (msg.senderAvatar ?? senderObj.avatarUrl ?? senderObj.avatar) === "string"
          ? String(msg.senderAvatar ?? senderObj.avatarUrl ?? senderObj.avatar)
          : undefined

      const rawContent = String(msg.content ?? msg.text ?? msg.body ?? "Sent a message")
      const preview = rawContent.length > 90 ? `${rawContent.slice(0, 87)}...` : rawContent

      const currentLoc = locationRef.current
      const queryConvId = new URLSearchParams(currentLoc.search).get("conversationId") || new URLSearchParams(currentLoc.search).get("conv")
      const pathConvRaw = currentLoc.pathname.startsWith("/messages/")
        ? decodeURIComponent(currentLoc.pathname.slice("/messages/".length))
        : null
      const activeConvId = queryConvId || pathConvRaw
      const isViewingConversation =
        currentLoc.pathname.startsWith("/messages") &&
        activeConvId === conversationId &&
        !document.hidden

      const msgId = String(msg.id ?? "")
      if (msgId && lastNotifiedIdRef.current === msgId) return
      if (msgId) lastNotifiedIdRef.current = msgId

      if (isViewingConversation) return

      playNotificationChime()

      if (
        document.hidden &&
        typeof Notification !== "undefined" &&
        Notification.permission === "granted"
      ) {
        try {
          const notif = new Notification(senderName, { body: preview })
          notif.onclick = () => {
            window.focus()
            navigate(`/messages?conversationId=${encodeURIComponent(conversationId)}`)
            notif.close()
          }
        } catch {
          // Ignore Notification errors
        }
      }

      if (dismissTimerRef.current) {
        clearTimeout(dismissTimerRef.current)
      }

      setToast({
        id: String(msg.id ?? Date.now()),
        conversationId,
        senderName,
        senderAvatar,
        preview,
      })

      dismissTimerRef.current = setTimeout(() => {
        setToast(null)
      }, 6000)
    }

    socket.on("new_message", handleNewMessage)
    socket.on("message:new", handleNewMessage)

    return () => {
      socket.off("connect", joinUserRoom)
      socket.off("new_message", handleNewMessage)
      socket.off("message:new", handleNewMessage)
      if (dismissTimerRef.current) {
        clearTimeout(dismissTimerRef.current)
      }
    }
  }, [isAuthenticated, user?.id, user?.username, navigate])

  if (!toast) return null

  return (
    <div
      role="alert"
      onClick={() => {
        if (dismissTimerRef.current) clearTimeout(dismissTimerRef.current)
        const targetConv = toast.conversationId
        setToast(null)
        navigate(`/messages?conversationId=${encodeURIComponent(targetConv)}`)
      }}
      className="fixed top-4 right-4 z-[9999] flex w-80 max-w-[calc(100vw-2rem)] cursor-pointer items-start gap-3 rounded-2xl border border-emerald-500/30 bg-zinc-900/95 p-3.5 text-zinc-100 shadow-2xl backdrop-blur-md transition-all hover:border-emerald-400/60 hover:bg-zinc-900"
    >
      {toast.senderAvatar ? (
        <img
          src={toast.senderAvatar}
          alt={toast.senderName}
          className="h-10 w-10 shrink-0 rounded-full object-cover ring-2 ring-emerald-500/40"
        />
      ) : (
        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-emerald-500/20 text-xs font-semibold text-emerald-300 ring-2 ring-emerald-500/30">
          {getInitials(toast.senderName)}
        </div>
      )}

      <div className="min-w-0 flex-1">
        <div className="flex items-center gap-1.5">
          <MessageCircle className="h-3.5 w-3.5 shrink-0 text-emerald-400" />
          <p className="truncate text-sm font-semibold text-white">{toast.senderName}</p>
        </div>
        <p className="mt-0.5 line-clamp-2 text-xs text-zinc-300">{toast.preview}</p>
      </div>

      <button
        type="button"
        aria-label="Dismiss notification"
        onClick={(e) => {
          e.stopPropagation()
          if (dismissTimerRef.current) clearTimeout(dismissTimerRef.current)
          setToast(null)
        }}
        className="shrink-0 rounded-lg p-1 text-zinc-400 transition-colors hover:bg-zinc-800 hover:text-white"
      >
        <X className="h-4 w-4" />
      </button>
    </div>
  )
}
