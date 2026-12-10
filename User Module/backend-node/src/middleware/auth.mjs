export function extractUser(req) {
  const userId = req.headers["x-wq-user-id"] || req.headers["x-user-id"]
  
  if (!userId || userId === "undefined" || userId === "null" || userId.trim() === "") {
    if (req.body?.authorAccountType === "COMPANY" || req.body?.authorAccountType === "VENTURE") {
      const orgName = req.body.authorName || req.body.companyId || "Corporate Issuer"
      const orgTicker = req.body.ticker || "WQX"
      return {
        id: `org-${orgTicker.toLowerCase()}`,
        email: `${orgTicker.toLowerCase()}@corporate.wq.io`,
        name: orgName,
        username: orgTicker.toLowerCase(),
        avatarUrl: "",
        headline: req.body.authorHeadline || `Corporate Account @ ${orgName}`,
        role: "CORPORATE",
        accountType: req.body.authorAccountType,
        verificationLevel: "PLATINUM",
      }
    }
    return null
  }

  const email = req.headers["x-wq-user-email"] || req.headers["x-user-email"] || ""
  const name = req.headers["x-wq-user-name"] || req.headers["x-user-name"] || ""
  const username = req.headers["x-wq-user-username"] || req.headers["x-user-username"] || (email ? email.split("@")[0] : "user")
  const avatarUrl = req.headers["x-wq-user-avatar"] || req.headers["x-user-avatar"] || ""
  const headline = req.headers["x-wq-user-headline"] || req.headers["x-user-headline"] || "Verified Ecosystem Member"
  const role = req.headers["x-wq-user-role"] || req.headers["x-user-role"] || "FOUNDER"
  const accountType = req.headers["x-wq-user-account-type"] || req.headers["x-user-account-type"] || "INDIVIDUAL"
  const verificationLevel = req.headers["x-wq-user-verification"] || req.headers["x-user-verification"] || "GOLD"

  return {
    id: userId.trim(),
    email: email.trim(),
    name: name.trim() || username || "Verified User",
    username: username.trim(),
    avatarUrl: avatarUrl.trim(),
    headline: headline.trim(),
    role: role.trim(),
    accountType: accountType.trim(),
    verificationLevel: verificationLevel.trim(),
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

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const banCache = new Map()
const BAN_CACHE_TTL_MS = 2000

async function isUserBannedInSpring(userId) {
  if (!userId || !UUID_REGEX.test(userId)) return false
  const cached = banCache.get(userId)
  if (cached && Date.now() - cached.checkedAt < BAN_CACHE_TTL_MS) {
    return cached.banned
  }
  const springUrl = process.env.SPRING_BOOT_URL || "http://127.0.0.1:8080"
  try {
    const controller = new AbortController()
    const timer = setTimeout(() => controller.abort(), 2000)
    const res = await fetch(`${springUrl}/api/sections/status?userId=${encodeURIComponent(userId)}`, {
      signal: controller.signal,
    })
    clearTimeout(timer)
    if (res.ok) {
      const json = await res.json()
      const banned = Boolean(json?.data?.userBanned)
      banCache.set(userId, { banned, checkedAt: Date.now() })
      return banned
    }
  } catch {
    // Do not block community if Spring Boot is momentarily unreachable
  }
  return false
}

export async function requireNotBanned(req, res, next) {
  const userId = (req.headers["x-wq-user-id"] || req.headers["x-user-id"] || "").toString().trim()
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
  let authHeader = req?.headers?.authorization
  if (!authHeader || typeof authHeader !== "string" || !authHeader.trim()) {
    const cookieHeader = req?.headers?.cookie || ""
    const match = cookieHeader.match(/(?:^|;\s*)wq_auth_token=([^;]+)/)
    if (match && match[1]) {
      const token = decodeURIComponent(match[1].trim())
      if (token) {
        authHeader = `Bearer ${token}`
      }
    }
  }

  if (!authHeader || typeof authHeader !== "string" || !authHeader.trim()) {
    return false
  }

  const springUrl = process.env.SPRING_BOOT_URL || "http://127.0.0.1:8080"
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 3000)
  try {
    const res = await fetch(`${springUrl}/api/admin/sections`, {
      method: "GET",
      headers: {
        Authorization: authHeader.trim(),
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
