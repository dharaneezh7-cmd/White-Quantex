import React, { useState } from "react"
import { Link, useNavigate } from "react-router"
import { ArrowRight, Eye, EyeOff } from "lucide-react"
import { authService } from "@/services/auth/authService"
import { useAuthStore } from "@/stores/auth-store"

function calculateAgeFromDob(dobString: string): string {
  if (!dobString) return ""
  const dob = new Date(dobString)
  if (Number.isNaN(dob.getTime())) return ""
  const today = new Date()
  let age = today.getFullYear() - dob.getFullYear()
  const monthDiff = today.getMonth() - dob.getMonth()
  if (monthDiff < 0 || (monthDiff === 0 && today.getDate() < dob.getDate())) {
    age -= 1
  }
  return age >= 0 && age <= 130 ? String(age) : ""
}

export default function RegisterPage() {
  const [name, setName] = useState("")
  const [age, setAge] = useState("")
  const [occupation, setOccupation] = useState("")
  const [dateOfBirth, setDateOfBirth] = useState("")
  const [gender, setGender] = useState("")
  const [city, setCity] = useState("")
  const [stateName, setStateName] = useState("")
  const [country, setCountry] = useState("")
  const [email, setEmail] = useState("")
  const [password, setPassword] = useState("")
  const [confirmPassword, setConfirmPassword] = useState("")
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(false)
  const [termsAccepted, setTermsAccepted] = useState(false)

  const { setUser, setCurrentSession } = useAuthStore()
  const navigate = useNavigate()

  const handleDobChange = (val: string) => {
    setDateOfBirth(val)
    const computed = calculateAgeFromDob(val)
    if (computed) {
      setAge(computed)
    }
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError("")

    const trimmedName = name.trim()
    const trimmedOccupation = occupation.trim()
    const trimmedCity = city.trim()
    const trimmedState = stateName.trim()
    const trimmedCountry = country.trim()
    const trimmedEmail = email.trim()
    const parsedAge = Number(age)

    if (!trimmedName || trimmedName.length < 2) {
      setError("Full name must be at least 2 characters.")
      return
    }

    if (!dateOfBirth) {
      setError("Date of birth is required.")
      return
    }

    if (!age || Number.isNaN(parsedAge) || parsedAge < 13 || parsedAge > 120) {
      setError("Please enter a valid age between 13 and 120.")
      return
    }

    if (!gender) {
      setError("Please select your gender.")
      return
    }

    if (!trimmedOccupation) {
      setError("Occupation is required.")
      return
    }

    if (!trimmedCity) {
      setError("City is required.")
      return
    }

    if (!trimmedState) {
      setError("State is required.")
      return
    }

    if (!trimmedCountry) {
      setError("Country name is required.")
      return
    }

    const emailRegex = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
    if (!trimmedEmail || !emailRegex.test(trimmedEmail)) {
      setError("Please enter a valid email address.")
      return
    }

    // Strong password validation
    if (password.length < 12) {
      setError("Password must be at least 12 characters long.")
      return
    }
    if (/\s/.test(password)) {
      setError("Password must not contain spaces.")
      return
    }
    if (!/[A-Z]/.test(password)) {
      setError("Password must contain at least one uppercase letter.")
      return
    }
    if (!/[a-z]/.test(password)) {
      setError("Password must contain at least one lowercase letter.")
      return
    }
    if (!/[0-9]/.test(password)) {
      setError("Password must contain at least one number.")
      return
    }
    if (!/[!@#$%^&*(),.?":{}|<>_\-\\[\]\/+=;'`~]/.test(password)) {
      setError("Password must contain at least one special character.")
      return
    }

    if (!confirmPassword) {
      setError("Please confirm your password.")
      return
    }

    if (password !== confirmPassword) {
      setError("Passwords do not match.")
      return
    }

    if (!termsAccepted) {
      setError("Please accept the Terms of Service and Privacy Notice to proceed.")
      return
    }

    const nameParts = trimmedName.split(/\s+/)
    const firstName = nameParts[0]
    const lastName = nameParts.slice(1).join(" ")

    setLoading(true)
    try {
      const user = await authService.register({
        name: trimmedName,
        firstName,
        lastName,
        email: trimmedEmail,
        password,
        role: "USER",
        age: parsedAge,
        occupation: trimmedOccupation,
        dateOfBirth,
        gender,
        city: trimmedCity,
        state: trimmedState,
        country: trimmedCountry,
      })

      setUser(user)
      authService.getCurrentSession().then((s) => s && setCurrentSession(s))
      navigate(`/verify-otp?email=${encodeURIComponent(trimmedEmail)}`)
    } catch (err: any) {
      setError(
        err.response?.data?.message ||
          "Registration failed. Please check your inputs."
      )
    } finally {
      setLoading(false)
    }
  }

  return (
    <div className="min-h-[80vh] flex items-center justify-center px-4 sm:px-6 lg:px-8 py-12">
      <div className="w-full max-w-lg space-y-6 bg-[var(--wq-bg-surface)] p-8 rounded-2xl border border-[var(--wq-border)] shadow-xl">
        {/* Header */}
        <div className="text-center space-y-2">
          <Link to="/" className="inline-flex items-center gap-2 group">
            <span className="font-sans text-lg font-extrabold text-[var(--wq-fg)]">
              WHITE <span className="text-[#00d09c]">QUANTEX</span>
            </span>
          </Link>

          <h2 className="text-xl font-bold text-[var(--wq-fg)]">
            Create New Account
          </h2>

          <p className="text-xs text-[var(--wq-fg-muted)]">
            Permanent WQ UUID Generation Authority
          </p>
        </div>

        {/* Registration Form */}
        <form onSubmit={handleSubmit} className="space-y-4">
          {/* Full Name */}
          <div>
            <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
              Name
            </label>
            <input
              type="text"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Alex Vance"
              autoComplete="name"
              className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
            />
          </div>

          {/* Date of Birth & Age */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                Date of Birth
              </label>
              <input
                type="date"
                required
                value={dateOfBirth}
                onChange={(e) => handleDobChange(e.target.value)}
                max={new Date().toISOString().split("T")[0]}
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>

            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                Age
              </label>
              <input
                type="number"
                required
                min={13}
                max={120}
                value={age}
                onChange={(e) => setAge(e.target.value)}
                placeholder="25"
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>
          </div>

          {/* Gender & Occupation */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                Gender
              </label>
              <select
                required
                value={gender}
                onChange={(e) => setGender(e.target.value)}
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              >
                <option value="">Select gender</option>
                <option value="Male">Male</option>
                <option value="Female">Female</option>
                <option value="Non-binary">Non-binary</option>
                <option value="Prefer not to say">Prefer not to say</option>
              </select>
            </div>

            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                Occupation
              </label>
              <input
                type="text"
                required
                value={occupation}
                onChange={(e) => setOccupation(e.target.value)}
                placeholder="Software Engineer"
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>
          </div>

          {/* City, State, Country */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                City
              </label>
              <input
                type="text"
                required
                value={city}
                onChange={(e) => setCity(e.target.value)}
                placeholder="Chennai"
                autoComplete="address-level2"
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>

            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                State
              </label>
              <input
                type="text"
                required
                value={stateName}
                onChange={(e) => setStateName(e.target.value)}
                placeholder="Tamil Nadu"
                autoComplete="address-level1"
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>

            <div>
              <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
                Country Name
              </label>
              <input
                type="text"
                required
                value={country}
                onChange={(e) => setCountry(e.target.value)}
                placeholder="India"
                autoComplete="country-name"
                className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />
            </div>
          </div>

          {/* Email */}
          <div>
            <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
              Email Address
            </label>
            <input
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="alex@company.com"
              autoComplete="email"
              className="w-full px-3.5 py-2.5 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
            />
          </div>

          {/* Password */}
          <div>
            <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
              Password
            </label>

            <div className="relative">
              <input
                type={showPassword ? "text" : "password"}
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Create a strong password"
                autoComplete="new-password"
                minLength={12}
                className="w-full px-3.5 py-2.5 pr-11 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />

              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-[var(--wq-fg-muted)] hover:text-[#00d09c] transition-colors"
                aria-label={showPassword ? "Hide password" : "Show password"}
              >
                {showPassword ? (
                  <EyeOff className="h-4 w-4" />
                ) : (
                  <Eye className="h-4 w-4" />
                )}
              </button>
            </div>

            <p className="text-[10px] text-[var(--wq-fg-muted)] mt-1.5">
              12+ characters • Uppercase • Lowercase • Number • Special character
            </p>
          </div>

          {/* Confirm Password */}
          <div>
            <label className="block text-xs font-bold text-[var(--wq-fg)] mb-1">
              Confirm Password
            </label>

            <div className="relative">
              <input
                type={showConfirmPassword ? "text" : "password"}
                required
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Re-enter your password"
                autoComplete="new-password"
                minLength={12}
                className="w-full px-3.5 py-2.5 pr-11 rounded-xl border border-[var(--wq-border)] bg-[var(--wq-bg-elevated)] text-xs text-[var(--wq-fg)] focus:outline-none focus:border-[#00d09c]"
              />

              <button
                type="button"
                onClick={() => setShowConfirmPassword((prev) => !prev)}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-[var(--wq-fg-muted)] hover:text-[#00d09c] transition-colors"
                aria-label={
                  showConfirmPassword
                    ? "Hide confirm password"
                    : "Show confirm password"
                }
              >
                {showConfirmPassword ? (
                  <EyeOff className="h-4 w-4" />
                ) : (
                  <Eye className="h-4 w-4" />
                )}
              </button>
            </div>

            {confirmPassword && password !== confirmPassword && (
              <p className="text-[11px] text-rose-400 mt-1">
                Passwords do not match.
              </p>
            )}

            {confirmPassword && password === confirmPassword && (
              <p className="text-[11px] text-emerald-400 mt-1">
                Passwords match.
              </p>
            )}
          </div>

          {/* Terms & Privacy Checkbox */}
          <div className="pt-1">
            <label className="flex items-start gap-2.5 text-xs text-[var(--wq-fg-muted)] cursor-pointer">
              <input
                type="checkbox"
                checked={termsAccepted}
                onChange={(e) => setTermsAccepted(e.target.checked)}
                className="mt-0.5 rounded border-slate-300 text-emerald-600 focus:ring-emerald-500 cursor-pointer"
              />
              <span className="leading-relaxed">
                I agree to the{" "}
                <Link to="/terms" className="text-[#00d09c] hover:underline font-semibold">
                  Terms of Service
                </Link>{" "}
                and acknowledge the{" "}
                <Link to="/privacy" className="text-[#00d09c] hover:underline font-semibold">
                  Privacy Notice
                </Link>
                .
              </span>
            </label>
          </div>

          {/* Error */}
          {error && (
            <div className="p-3 rounded-xl bg-rose-500/10 border border-rose-500/20 text-xs font-semibold text-rose-400">
              {error}
            </div>
          )}

          {/* Submit */}
          <button
            type="submit"
            disabled={loading}
            className="w-full py-3 rounded-xl bg-[#00d09c] text-black font-extrabold text-xs hover:bg-[#00b888] shadow-lg shadow-[#00d09c]/20 transition-all flex items-center justify-center gap-2 disabled:opacity-50 disabled:cursor-not-allowed cursor-pointer"
          >
            {loading
              ? "Generating WQ Identity..."
              : "Create Account & Get WQ UUID"}

            <ArrowRight className="h-4 w-4" />
          </button>
        </form>

        {/* Login Link */}
        <p className="text-center text-xs text-[var(--wq-fg-muted)] pt-2 border-t border-[var(--wq-border)]">
          Already registered?{" "}
          <Link to="/login" className="font-bold text-[#00d09c] hover:underline">
            Sign In
          </Link>
        </p>
      </div>
    </div>
  )
}
