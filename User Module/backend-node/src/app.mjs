import express from "express"
import cors from "cors"
import helmet from "helmet"
import rateLimit from "express-rate-limit"

import healthRouter from "./routes/health.mjs"
import postsRouter from "./routes/posts.mjs"
import communitiesRouter from "./routes/communities.mjs"
import followsRouter from "./routes/follows.mjs"
import membersRouter from "./routes/members.mjs"
import notificationsRouter from "./routes/notifications.mjs"
import messagesRouter from "./routes/messages.mjs"
import stockRoutes from "./routes/stockRoutes.mjs"
import holdingRoutes from "./routes/holdingRoutes.mjs"
import tradingRoutes from "./routes/tradingRoutes.mjs"
import mediaRouter from "./routes/media.mjs"
import { requireNotBanned } from "./middleware/auth.mjs"

const app = express()

// Trust local/Vite reverse proxy
app.set("trust proxy", 1)

// ── Security Hardening: Helmet with strict API headers ───────────────────────
app.use(
  helmet({
    contentSecurityPolicy: {
      directives: {
        defaultSrc: ["'none'"],
        frameAncestors: ["'none'"],
      },
    },
  })
)

// ── Security Hardening: Env-driven CORS allow-list ───────────────────────────
const ALLOWED_ORIGINS = new Set([
  ...(process.env.NODE_ENV !== "production"
    ? [
        "http://localhost:7000",
        "http://localhost:5173",
        "http://127.0.0.1:7000",
        "http://127.0.0.1:5173",
        "http://localhost:7001",
        "http://127.0.0.1:7001",
      ]
    : []),
  ...(process.env.FRONTEND_URL ? [process.env.FRONTEND_URL] : []),
  ...(process.env.ALLOWED_ORIGINS
    ? process.env.ALLOWED_ORIGINS.split(",").map((s) => s.trim()).filter(Boolean)
    : []),
])

app.use(
  cors({
    origin: (origin, callback) => {
      // Allow server-to-server or curl requests with no origin
      if (!origin || ALLOWED_ORIGINS.has(origin)) {
        return callback(null, true)
      }
      return callback(new Error(`CORS blocked for unauthorized origin: ${origin}`))
    },
    credentials: true,
    methods: ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"],
    allowedHeaders: [
      "Content-Type",
      "Authorization",
      "X-Requested-With",
      "Accept",
      "X-WQ-User-Id",
      "X-WQ-User-Email",
      "X-WQ-User-Name",
      "X-WQ-User-Username",
      "X-WQ-User-Avatar",
      "X-WQ-User-Headline",
      "X-WQ-User-Role",
      "X-WQ-User-Account-Type",
      "X-WQ-User-Verification",
    ],
  })
)

// ── Security Hardening: Rate Limiting Middleware ──────────────────────────────
const globalLimiter = rateLimit({
  windowMs: 15 * 60 * 1000, // 15 minutes
  limit: 300, // Max 300 requests per 15 minutes per IP
  standardHeaders: "draft-8",
  legacyHeaders: false,
  message: { success: false, message: "Too many requests from this IP, please try again after 15 minutes." },
})

const mutationLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  limit: 60, // Max 60 write actions per 15 min per IP
  standardHeaders: "draft-8",
  legacyHeaders: false,
  message: { success: false, message: "Action rate limit reached. Please wait before creating more content." },
})

app.use("/api/", (req, res, next) => {
  if (req.path.startsWith("/stocks/stream")) return next()
  return globalLimiter(req, res, next)
})
app.use(express.json({ limit: "5mb" }))

// ── Apply routes with mutation rate limiting & ban enforcement ──────────────
app.use("/api/health", healthRouter)
app.use("/api/posts", requireNotBanned, (req, res, next) => {
  if (["POST", "PUT", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, postsRouter)
app.use("/api/communities", requireNotBanned, (req, res, next) => {
  if (["POST", "PUT", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, communitiesRouter)
app.use("/api/follows", requireNotBanned, (req, res, next) => {
  if (["POST", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, followsRouter)
app.use("/api/members", requireNotBanned, membersRouter)
app.use("/api/notifications", requireNotBanned, notificationsRouter)
app.use("/api/media", requireNotBanned, (req, res, next) => {
  if (["POST", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, mediaRouter)
app.use("/api/messages", requireNotBanned, (req, res, next) => {
  if (["POST", "PUT", "PATCH", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, messagesRouter)
app.use("/api/stocks", stockRoutes)
app.use("/api/holdings", requireNotBanned, (req, res, next) => {
  if (["POST", "PUT", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, holdingRoutes)
app.use("/api/trading", requireNotBanned, (req, res, next) => {
  if (["POST", "PUT", "DELETE"].includes(req.method)) return mutationLimiter(req, res, next)
  next()
}, tradingRoutes)

// 404 handler
app.use((req, res) => {
  res.status(404).json({ success: false, message: "Node API route not found" })
})

// Centralized Error Handler (Hides internal details and stack traces on 5xx)
app.use((err, req, res, next) => {
  const isDev = process.env.NODE_ENV === "development"
  const status = err.status || 500
  console.error(`[API Error] ${req.method} ${req.url}:`, err.message)
  res.status(status).json({
    success: false,
    message: status >= 500 && !isDev ? "Internal server error" : err.message || "Internal server error",
    ...(isDev ? { stack: err.stack } : {}),
  })
})

export default app
