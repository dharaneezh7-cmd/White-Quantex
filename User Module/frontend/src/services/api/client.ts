import axios from "axios"

const SPRING_BASE_URL = import.meta.env.VITE_SPRING_BASE_URL || "/api/spring"
const NODE_BASE_URL = import.meta.env.VITE_NODE_BASE_URL || "/api/node"

export const springApi = axios.create({
  baseURL: SPRING_BASE_URL,
  withCredentials: true,
  headers: {
    "Content-Type": "application/json",
  },
})

export const nodeApi = axios.create({
  baseURL: NODE_BASE_URL,
  withCredentials: true,
  headers: {
    "Content-Type": "application/json",
  },
})

// Global Request Interceptor injecting active WQ user identity
const attachUserContext = (config: any) => {
  if (typeof window !== "undefined") {
    try {
      const saved = localStorage.getItem("wq_user_session")
      if (saved) {
        const user = JSON.parse(saved)
        const token = user?.token || user?.accessToken
        if (token) {
          config.headers = config.headers || {}
          if (!config.headers["Authorization"]) {
            config.headers["Authorization"] = `Bearer ${token}`
          }
        }
        const userId = user?.id || user?.wqUserId
        if (userId) {
          config.headers = config.headers || {}
          config.headers["X-WQ-User-Id"] = userId

          if (user?.email) {
            config.headers["X-WQ-User-Email"] = user.email
          }
          const name =
            user?.displayName ||
            [user?.firstName, user?.lastName].filter(Boolean).join(" ") ||
            user?.username ||
            "Verified Member"
          config.headers["X-WQ-User-Name"] = name

          if (user?.username) {
            config.headers["X-WQ-User-Username"] = user.username
          }
          if (user?.avatarUrl) {
            config.headers["X-WQ-User-Avatar"] = user.avatarUrl
          }
          if (user?.headline) {
            config.headers["X-WQ-User-Headline"] = user.headline
          }
          const role = user?.primaryRole || user?.role || "FOUNDER"
          config.headers["X-WQ-User-Role"] = role

          const accountType = user?.accountType || "INDIVIDUAL"
          config.headers["X-WQ-User-Account-Type"] = accountType

          const verification = user?.verificationLevel || "NONE"
          config.headers["X-WQ-User-Verification"] = verification
        }
      }
    } catch {}
  }
  return config
}

springApi.interceptors.request.use(attachUserContext)
nodeApi.interceptors.request.use(attachUserContext)

// Global Response Interceptors for Error Handling
// Only clear local session on explicit auth-session endpoints so a single 401
// from a background query or secondary service (e.g. Node notifications before
// JWT_SECRET sync) does not silently sign the user out on refresh.
const isAuthSessionEndpoint = (url?: string) => {
  if (!url) return false
  return /\/auth\/(me|refresh|session)\b/i.test(url)
}

const clearLocalSessionIfExpired = (error: any) => {
  if (
    error.response?.status === 401 &&
    typeof window !== "undefined" &&
    isAuthSessionEndpoint(error.config?.url)
  ) {
    try {
      localStorage.setItem("wq_logged_out", "true")
      localStorage.removeItem("wq_user_session")
      localStorage.removeItem("wq_user_profile")
      localStorage.removeItem("wq_active_session")
    } catch {}
  }
  return Promise.reject(error)
}

springApi.interceptors.response.use((response) => response, clearLocalSessionIfExpired)
nodeApi.interceptors.response.use((response) => response, clearLocalSessionIfExpired)
