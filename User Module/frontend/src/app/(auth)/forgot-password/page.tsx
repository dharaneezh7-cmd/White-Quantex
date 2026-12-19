import React, { useState, useEffect } from "react"
import { Link, useNavigate } from "react-router"
import { ArrowLeft, RefreshCw, ArrowRight } from "lucide-react"
import { authService } from "@/services/auth/authService"

export default function ForgotPasswordPage() {
  const navigate = useNavigate()
  const [email, setEmail] = useState("")
  const [otp, setOtp] = useState("")
  const [submitted, setSubmitted] = useState(false)
  const [loading, setLoading] = useState(false)
  const [resending, setResending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [message, setMessage] = useState<string | null>(null)
  const [secondsLeft, setSecondsLeft] = useState(60)

  useEffect(() => {
    if (!submitted || secondsLeft <= 0) return
    const timer = setInterval(() => {
      setSecondsLeft((prev) => (prev > 0 ? prev - 1 : 0))
    }, 1000)
    return () => clearInterval(timer)
  }, [submitted, secondsLeft])

  const handleSendOtp = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    setMessage(null)
    if (!email.trim()) {
      setError("Please enter your email address.")
      return
    }
    setLoading(true)
    try {
      await authService.forgotPassword(email.trim())
      setSubmitted(true)
      setSecondsLeft(60)
      setMessage("Verification OTP sent! Check your inbox.")
    } catch (err: any) {
      setError(err.response?.data?.message || "Failed to send OTP. Please try again.")
    } finally {
      setLoading(false)
    }
  }

  const handleResendOtp = async () => {
    setError(null)
    setMessage(null)
    setResending(true)
    try {
      await authService.forgotPassword(email.trim())
      setSecondsLeft(60)
      setMessage("A new 6-digit OTP has been sent to your email.")
    } catch (err: any) {
      setError(err.response?.data?.message || "Failed to resend OTP. Please try again.")
    } finally {
      setResending(false)
    }
  }

  const handleVerifyOtp = async (e: React.FormEvent) => {
    e.preventDefault()
    setError(null)
    if (otp.trim().length < 6) {
      setError("Please enter the 6-digit OTP code.")
      return
    }
    setLoading(true)
    try {
      await authService.verifyOtp(email.trim(), otp.trim())
      navigate(`/reset-password?email=${encodeURIComponent(email.trim())}`)
    } catch (err: any) {
      setError(err.response?.data?.message || "Invalid or expired OTP. Please request a new code.")
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-[80vh] flex items-center justify-center px-4 py-12">
      <div className="w-full max-w-md space-y-6 bg-[var(--wq-bg-surface)] p-8 rounded-2xl border border-[var(--wq-border)] shadow-xl">
        <Link to="/login" className="inline-flex items-center gap-1 text-xs font-semibold text-[var(--wq-fg-muted)] hover:text-[#00d09c]">
          <ArrowLeft className="h-4 w-4" /> Back to Sign In
        </Link>

        <div>
          <h2 className="text-xl font-bold text-[var(--wq-fg)]">Reset Password</h2>
          <p className="text-xs text-[var(--wq-fg-muted)] mt-1">
            {submitted
              ? `Enter the 6-digit OTP sent to ${email}`
              : "Enter your registered email to receive an OTP verification code."}
          </p>
        </div>

        {error && (
          <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/20 text-xs font-semibold text-rose-400">
            {error}
          </div>
        )}

        {message && (
          <div className="p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/20 text-xs font-semibold text-[#00d09c]">
            {message}
          </div>
        )}

        {submitted ? (
          <form onSubmit={handleVerifyOtp} className="space-y-4">
            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">6-Digit OTP Code</label>
              <input
                type="text"
                required
                maxLength={6}
                value={otp}
                onChange={(e) => setOtp(e.target.value.replace(/\D/g, ""))}
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] font-mono text-center tracking-[0.5em] text-lg font-bold text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>

            <div className="flex items-center justify-between p-3 rounded-xl bg-[var(--wq-bg-elevated)] border border-[var(--wq-border)] text-[11px]">
              <span className={secondsLeft > 0 ? "text-[var(--wq-fg-muted)]" : "text-rose-400 font-semibold"}>
                {secondsLeft > 0
                  ? `OTP expires in 0:${String(secondsLeft).padStart(2, "0")}`
                  : "OTP expired (valid for 1 minute)"}
              </span>
              <button
                type="button"
                onClick={handleResendOtp}
                disabled={resending || secondsLeft > 0}
                className="font-bold text-[#00d09c] hover:underline disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
              >
                {resending ? "Sending..." : "Resend OTP"}
              </button>
            </div>

            <button
              type="submit"
              disabled={loading || otp.length < 6}
              className="w-full py-3 rounded-xl bg-[#00d09c] text-black font-extrabold text-xs hover:bg-[#00b888] transition-all flex items-center justify-center gap-2 disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer"
            >
              {loading ? (
                <>
                  <RefreshCw className="h-4 w-4 animate-spin" />
                  <span>Verifying OTP...</span>
                </>
              ) : (
                <>
                  <span>Verify OTP</span>
                  <ArrowRight className="h-4 w-4" />
                </>
              )}
            </button>
          </form>
        ) : (
          <form onSubmit={handleSendOtp} className="space-y-4">
            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">Email Address</label>
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                className="w-full px-4 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>
            <button
              type="submit"
              disabled={loading}
              className="w-full py-3 rounded-xl bg-[#00d09c] text-black font-extrabold text-xs hover:bg-[#00b888] transition-all flex items-center justify-center gap-2 disabled:opacity-50 cursor-pointer"
            >
              {loading ? (
                <>
                  <RefreshCw className="h-4 w-4 animate-spin" />
                  <span>Sending OTP...</span>
                </>
              ) : (
                <span>Send Reset OTP</span>
              )}
            </button>
          </form>
        )}
      </div>
    </div>
  )
}
