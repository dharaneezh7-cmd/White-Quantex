import crypto from "crypto"

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const banCache = new Map()
const BAN_CACHE_TTL_MS = 2000
const MAX_BAN_CACHE_SIZE = 5000
let warnedMissingJwtSecret = false

function base64UrlToBuffer(str) {
  const padded = str.replace(/-/g, "+").replace(/_/g, "/")
  const padLen = (4 - (padded.length % 4)) % 4
  return Buffer.from(padded + "=".repeat(padLen), "base64")
}

function extractBearerOrCookieToken(req) {
  const authHeader = req?.headers?.authorization
  if (typeof authHeader === "string" && authHeader.startsWith("Bearer ")) {
    const token = authHeader.slice(7).trim()
    if (token) return token
  }
  const cookieHeader = req?.headers?.cookie || ""
  const match = cookieHeader.match(/(?:^|;\s*)wq_auth_token=([^;]+)/)
  if (match && match[1]) {
    const token = decodeURIComponent(match[1].trim())
    if (token) return token
  }
  return null
}

/**
 * Verifies an HS256 JWT issued by Spring Boot using Node's built-in crypto module.
 * Enforces alg === "HS256", valid timing-safe HMAC signature, and non-expired exp.
 */
export function verifyHs256Jwt(token, secret) {
  if (!token || !secret) return null
  const parts = token.split(".")
  if (parts.length !== 3) return null

  try {
    const [headerB64, payloadB64, sigB64] = parts
    const header = JSON.parse(base64UrlToBuffer(headerB64).toString("utf8"))
    if (header.alg !== "HS256") return null

    const expected = crypto
      .createHmac("sha256", secret)
      .update(`${headerB64}.${payloadB64}`)
      .digest()
    const actual = base64UrlToBuffer(sigB64)
    if (expected.length !== actual.length || !crypto.timingSafeEqual(expected, actual)) {
      return null
    }

    const payload = JSON.parse(base64UrlToBuffer(payloadB64).toString("utf8"))
    if (typeof payload.exp === "number" && Date.now() / 1000 >= payload.exp) {
      return null
    }
    if (!payload.sub) return null
    return payload
  } catch {
    return null
  }
}

export function extractUser(req) {
  const jwtSecret = process.env.JWT_SECRET
  const token = extractBearerOrCookieToken(req)

  if (jwtSecret && jwtSecret.trim() !== "") {
    if (!token) return null
    const claims = verifyHs256Jwt(token, jwtSecret)
    if (!claims) return null
    const email = (claims.email || "").toString().trim()
    const username = email ? email.split("@")[0] : "member"
    return {
      id: String(claims.sub).trim(),
      email,
      name: (claims.name || username).toString().trim(),
      username,
      avatarUrl: "",
      headline: "Verified Ecosystem Member",
      role: (claims.role || "INVESTOR").toString().trim().toUpperCase(),
      accountType: "INDIVIDUAL",
      verificationLevel: "VERIFIED",
    }
  }

  // Fail closed in production when JWT_SECRET is missing
  if (process.env.NODE_ENV === "production") {
    return null
  }

  if (!warnedMissingJwtSecret) {
    warnedMissingJwtSecret = true
    console.warn("[auth] JWT_SECRET is not set; falling back to x-wq-user-* headers in non-production mode only.")
  }

  const userId = req.headers["x-wq-user-id"] || req.headers["x-user-id"]
  if (!userId || userId === "undefined" || userId === "null" || String(userId).trim() === "") {
    return null
  }

  const email = req.headers["x-wq-user-email"] || req.headers["x-user-email"] || ""
  const name = req.headers["x-wq-user-name"] || req.headers["x-user-name"] || ""
  const username = req.headers["x-wq-user-username"] || req.headers["x-user-username"] || (email ? String(email).split("@")[0] : "user")
  const avatarUrl = req.headers["x-wq-user-avatar"] || req.headers["x-user-avatar"] || ""
  const headline = req.headers["x-wq-user-headline"] || req.headers["x-user-headline"] || "Verified Ecosystem Member"
  const role = req.headers["x-wq-user-role"] || req.headers["x-user-role"] || "INVESTOR"
  const accountType = req.headers["x-wq-user-account-type"] || req.headers["x-user-account-type"] || "INDIVIDUAL"
  const verificationLevel = req.headers["x-wq-user-verification"] || req.headers["x-user-verification"] || "NONE"

  return {
    id: String(userId).trim(),
    email: String(email).trim(),
    name: String(name).trim() || String(username) || "Verified User",
    username: String(username).trim(),
    avatarUrl: String(avatarUrl).trim(),
    headline: String(headline).trim(),
    role: String(role).trim(),
    accountType: String(accountType).trim(),
    verificationLevel: String(verificationLevel).trim(),
  }
}

export function authMiddleware(req, res, next) {
  req.user = extractUser(req)
  req.isAuthenticated = Boolean(req.user && req.user.id)
  next()
}

export function requireAuth(req, res, next) {
  req.user = extractUser(req)
  req.isAuthenticated = Boolean(req.user && req.user.id)

  if (!req.isAuthenticated) {
    return res.status(401).json({
      success: false,
      message: "Authentication required. Please sign in to perform this action.",
    })
  }

  next()
}

function setBanCache(userId, banned) {
  if (banCache.size >= MAX_BAN_CACHE_SIZE) {
    const oldestKey = banCache.keys().next().value
    if (oldestKey !== undefined) banCache.delete(oldestKey)
  }
  banCache.set(userId, { banned, checkedAt: Date.now() })
}

async function isUserBannedInSpring(userId) {
  if (!userId || !UUID_REGEX.test(userId)) return false
  const cached = banCache.get(userId)
  if (cached && Date.now() - cached.checkedAt < BAN_CACHE_TTL_MS) {
    return cached.banned
  }
  const springUrl = process.env.SPRING_BOOT_URL || "http://127.0.0.1:8080"
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 2000)
  try {
    const res = await fetch(`${springUrl}/api/sections/status?userId=${encodeURIComponent(userId)}`, {
      signal: controller.signal,
    })
    if (res.ok) {
      const json = await res.json()
      const banned = Boolean(json?.data?.userBanned)
      setBanCache(userId, banned)
      return banned
    }
  } catch {
    // Do not block reads if Spring Boot is momentarily unreachable
  } finally {
    clearTimeout(timer)
  }
  return false
}

export async function requireNotBanned(req, res, next) {
  const user = extractUser(req)
  const userId = user?.id || ""
  if (userId && (await isUserBannedInSpring(userId))) {
    return res.status(403).json({
      success: false,
      message: "Community is currently unavailable for your account.",
    })
  }
  next()
}

/**
 * Verify that the caller holds a valid admin token by checking against Spring Boot's
 * admin-protected endpoint. Never trusts X-WQ-User-Role headers alone.
 */
export async function isVerifiedAdmin(req) {
  const token = extractBearerOrCookieToken(req)
  if (!token) return false

  const springUrl = process.env.SPRING_BOOT_URL || "http://127.0.0.1:8080"
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 3000)
  try {
    const res = await fetch(`${springUrl}/api/admin/sections`, {
      method: "GET",
      headers: {
        Authorization: `Bearer ${token}`,
      },
      signal: controller.signal,
    })
    return Boolean(res.ok)
  } catch {
    return false
  } finally {
    clearTimeout(timer)
  }
}
