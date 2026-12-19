import { io, Socket } from "socket.io-client"
import { ConnectionStatus, SyncResponsePayload } from "./socketTypes"

let socketInstance: Socket | null = null
let connectedUserId: string | null = null
const statusListeners = new Set<(status: ConnectionStatus) => void>()
let currentStatus: ConnectionStatus = "disconnected"

function updateStatus(status: ConnectionStatus) {
  currentStatus = status
  statusListeners.forEach((fn) => {
    try {
      fn(status)
    } catch {}
  })
}

export function subscribeConnectionStatus(callback: (status: ConnectionStatus) => void): () => void {
  statusListeners.add(callback)
  callback(currentStatus)
  return () => {
    statusListeners.delete(callback)
  }
}

export function getSocket(wqUserId?: string, username?: string): Socket {
  // Resolve from localStorage session if not passed
  let effectiveUserId = wqUserId
  let effectiveUsername = username

  if (!effectiveUserId && typeof window !== "undefined") {
    try {
      const saved = localStorage.getItem("wq_user_session")
      if (saved) {
        const u = JSON.parse(saved)
        effectiveUserId = u.id || u.wqUserId
        effectiveUsername = u.username
      }
    } catch {}
  }

  // Reconnect cleanly if the active user changed (e.g., login/switch account)
  if (socketInstance && effectiveUserId && connectedUserId && connectedUserId !== effectiveUserId) {
    socketInstance.disconnect()
    socketInstance = null
    connectedUserId = null
  }

  if (socketInstance && (socketInstance.connected || socketInstance.active)) {
    return socketInstance
  }

  if (!effectiveUserId) {
    // Return an inert non-auto-connecting socket when unauthenticated
    return io(typeof window !== "undefined" ? window.location.origin : "http://localhost:3001", {
      autoConnect: false,
    })
  }

  const backendUrl =
    import.meta.env.VITE_NODE_URL ||
    (typeof window !== "undefined" &&
    window.location.hostname !== "localhost" &&
    window.location.hostname !== "127.0.0.1"
      ? window.location.origin
      : "http://localhost:3001")
  connectedUserId = effectiveUserId
  updateStatus("connecting")

  socketInstance = io(backendUrl, {
    transports: ["polling", "websocket"],
    auth: {
      wqUserId: effectiveUserId,
      username: effectiveUsername || "member",
    },
    query: {
      wqUserId: effectiveUserId,
      username: effectiveUsername || "member",
    },
    reconnection: true,
    reconnectionAttempts: 15,
    reconnectionDelay: 1000,
    reconnectionDelayMax: 5000,
    timeout: 10000,
  })

  socketInstance.on("connect", () => {
    updateStatus("connected")
  })

  socketInstance.on("disconnect", (reason) => {
    updateStatus(reason === "io server disconnect" ? "disconnected" : "reconnecting")
  })

  socketInstance.on("connect_error", () => {
    updateStatus("reconnecting")
  })

  return socketInstance
}

export function disconnectSocket() {
  if (socketInstance) {
    socketInstance.disconnect()
    socketInstance = null
    connectedUserId = null
    updateStatus("disconnected")
  }
}

export function emitTypingStart(conversationId: string) {
  const socket = getSocket()
  socket.emit("typing:start", { conversationId })
}

export function emitTypingStop(conversationId: string) {
  const socket = getSocket()
  socket.emit("typing:stop", { conversationId })
}

export function emitMessageDelivered(conversationId: string, messageId: string) {
  const socket = getSocket()
  socket.emit("message:delivered", { conversationId, messageId })
}

export function emitMessageRead(conversationId: string, messageIds: string[]) {
  const socket = getSocket()
  socket.emit("message:read", { conversationId, messageIds })
}

export function requestConversationSync(conversationId: string, since: string): Promise<SyncResponsePayload | null> {
  return new Promise((resolve) => {
    const socket = getSocket()
    if (!socket.connected) {
      resolve(null)
      return
    }
    socket.emit("sync:request", { conversationId, since }, (res: SyncResponsePayload) => {
      resolve(res)
    })
    setTimeout(() => resolve(null), 3500)
  })
}

export function queryPresence(userIds: string[]): Promise<Record<string, { isOnline: boolean; lastSeen: string | null }>> {
  return new Promise((resolve) => {
    const socket = getSocket()
    if (!socket.connected) {
      resolve({})
      return
    }
    socket.emit("presence:query", { userIds }, (res: Record<string, { isOnline: boolean; lastSeen: string | null }>) => {
      resolve(res || {})
    })
    setTimeout(() => resolve({}), 2500)
  })
}
