import React, { useState } from "react"
import { Link, useNavigate } from "react-router"
import { ShieldCheck, Lock, Mail, Eye, EyeOff, ArrowRight, AlertCircle } from "lucide-react"
import { adminService } from "@/services/admin/adminService"
import { useAuthStore } from "@/stores/auth-store"

export default function AdminLoginPage() {
  const navigate = useNavigate()
  const { setUser } = useAuthStore()
  const [identifier, setIdentifier] = useState("admin@whitequantex.com")
  const [password, setPassword] = useState("")
  const [showPassword, setShowPassword] = useState(false)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    setLoading(true)
    try {
      const result = await adminService.adminLogin(identifier.trim(), password)
      if (result?.user) {
        setUser(result.user)
        navigate("/dashboard/admin")
      } else {
        setError("Unexpected response from admin authentication server.")
      }
    } catch (err: any) {
      const msg =
        err?.response?.data?.message ||
        err?.message ||
        "Invalid administrator credentials."
      setError(msg)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-[calc(100dvh-4rem)] flex items-center justify-center px-4 py-12 bg-[var(--wq-bg)]">
      <div className="w-full max-w-md rounded-2xl border border-[var(--wq-border)] bg-[var(--wq-bg-surface)] p-8 shadow-xl space-y-6">
        <div className="flex flex-col items-center text-center space-y-2">
          <div className="h-12 w-12 rounded-2xl bg-emerald-500/10 border border-emerald-500/30 flex items-center justify-center text-emerald-500">
            <ShieldCheck className="h-6 w-6" />
          </div>
          <span className="text-[11px] font-bold uppercase tracking-widest text-emerald-500">
            White Quantex Control Plane
          </span>
          <h1 className="text-2xl font-extrabold text-[var(--wq-fg)]">
            Administrator Login
          </h1>
          <p className="text-xs text-[var(--wq-fg-muted)]">
            Sign in with an administrator account to inspect users and manage section access.
          </p>
        </div>

        {error && (
          <div className="flex items-start gap-2.5 rounded-xl border border-red-500/30 bg-red-500/10 px-3.5 py-3 text-xs text-red-400">
            <AlertCircle className="h-4 w-4 shrink-0 mt-0.5" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="space-y-1.5">
            <label className="text-xs font-semibold text-[var(--wq-fg)]">
              Admin Email or Username
            </label>
            <div className="relative">
              <Mail className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--wq-fg-muted)]" />
              <input
                type="text"
                required
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                placeholder="admin@whitequantex.com"
                className="w-full rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] pl-10 pr-3 py-2.5 text-sm text-[var(--wq-fg)] outline-none focus:border-emerald-500"
              />
            </div>
          </div>

          <div className="space-y-1.5">
            <label className="text-xs font-semibold text-[var(--wq-fg)]">
              Password
            </label>
            <div className="relative">
              <Lock className="absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-[var(--wq-fg-muted)]" />
              <input
                type={showPassword ? "text" : "password"}
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Enter administrator password"
                className="w-full rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg)] pl-10 pr-10 py-2.5 text-sm text-[var(--wq-fg)] outline-none focus:border-emerald-500"
              />
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-[var(--wq-fg-muted)] hover:text-[var(--wq-fg)]"
              >
                {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
          </div>

          <button
            type="submit"
            disabled={loading}
            className="w-full flex items-center justify-center gap-2 rounded-xl bg-emerald-500 hover:bg-emerald-600 disabled:opacity-60 text-white font-bold text-sm py-2.5 transition-colors cursor-pointer"
          >
            {loading ? "Authenticating..." : "Sign In to Admin Portal"}
            <ArrowRight className="h-4 w-4" />
          </button>
        </form>

        <div className="pt-2 border-t border-[var(--wq-border)] flex items-center justify-between text-xs text-[var(--wq-fg-muted)]">
          <span>Default: admin@whitequantex.com / Admin@123</span>
          <Link to="/login" className="text-emerald-500 hover:underline font-medium">
            User Login
          </Link>
        </div>
      </div>
    </div>
  )
}
