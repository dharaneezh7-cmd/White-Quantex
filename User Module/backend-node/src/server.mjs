try {
  if (typeof process.loadEnvFile === "function") {
    process.loadEnvFile()
  }
} catch {}
import http from "http"
import mongoose from "mongoose"
import app from "./app.mjs"
import { connectDB } from "./config/database.mjs"
import { syncCommentCounts } from "./sync_comment_counts.mjs"
import { initSocketIO } from "./services/socketService.mjs"

const PORT = process.env.PORT || 3001

async function startServer() {
  await connectDB()
  await syncCommentCounts()

  const server = http.createServer(app)
  // Explicit timeouts to mitigate slowloris / hung connections
  server.requestTimeout = 30_000
  server.headersTimeout = 15_000
  server.keepAliveTimeout = 65_000

  const io = initSocketIO(server)

  const keepAliveTimer = startKeepAlive()

  server.listen(PORT, "0.0.0.0", 4096, () => {
    console.log(`[Node Backend] Running on http://127.0.0.1:${PORT} with Socket.IO enabled`)
  })

  const shutdown = (signal) => {
    console.log(`[Node Backend] Received ${signal}, shutting down gracefully...`)
    if (keepAliveTimer) {
      clearInterval(keepAliveTimer)
    }
    if (io && typeof io.close === "function") {
      io.close()
    }
    server.close(async () => {
      try {
        await mongoose.connection.close()
      } catch {}
      process.exit(0)
    })
    setTimeout(() => process.exit(1), 10_000).unref()
  }

  process.on("SIGTERM", () => shutdown("SIGTERM"))
  process.on("SIGINT", () => shutdown("SIGINT"))
}

function startKeepAlive() {
  const springUrl = (process.env.SPRING_BOOT_URL || "").trim().replace(/\/+$/, "")
  const explicit = process.env.KEEP_ALIVE_ENABLED
  const enabled =
    explicit === "true" ||
    (explicit !== "false" && process.env.NODE_ENV === "production" && springUrl.startsWith("https://"))

  if (!enabled || !springUrl) {
    return null
  }

  const intervalMs = Math.max(60_000, Number(process.env.KEEP_ALIVE_INTERVAL_MS) || 10 * 60 * 1000)
  const targetUrl = `${springUrl}/actuator/health/readiness`

  const ping = async () => {
    try {
      const res = await fetch(targetUrl, {
        method: "GET",
        signal: AbortSignal.timeout(15_000),
      })
      console.log(`[KeepAlive] Pinged ${targetUrl} -> HTTP ${res.status}`)
    } catch (err) {
      console.warn(`[KeepAlive] Ping to ${targetUrl} failed: ${err.message}`)
    }
  }

  const timer = setInterval(ping, intervalMs)
  timer.unref()
  console.log(`[KeepAlive] Enabled: pinging ${targetUrl} every ${Math.round(intervalMs / 60_000)}m`)
  return timer
}

startServer()
