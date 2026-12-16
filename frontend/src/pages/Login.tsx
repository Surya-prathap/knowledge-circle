import { useState } from 'react'
import type { FormEvent } from 'react'
import { clearToken } from '../services/api'
import { fetchProfile, getErrorMessage, loginUser } from '../services/auth'
import type { UserProfile } from '../services/auth'
import './Auth.css'

interface LoginProps {
  notice: string
  onLoggedIn: (profile: UserProfile) => void
  onGoToRegister: () => void
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/**
 * Login screen.
 * On success it stores the token, reads the profile, then hands the profile to App.
 */
function Login({ notice, onLoggedIn, onGoToRegister }: LoginProps) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<{ email?: string; password?: string }>({})
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  function validate(): boolean {
    const next: { email?: string; password?: string } = {}
    if (!email.trim()) {
      next.email = 'Email is required'
    } else if (!EMAIL_PATTERN.test(email.trim())) {
      next.email = 'Enter a valid email address'
    }
    if (!password) {
      next.password = 'Password is required'
    }
    setFieldErrors(next)
    return Object.keys(next).length === 0
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError('')
    if (!validate()) return

    setLoading(true)
    try {
      await loginUser(email.trim(), password)
      const profile = await fetchProfile()
      onLoggedIn(profile)
    } catch (err) {
      clearToken()
      setError(getErrorMessage(err, 'Login failed. Please try again.'))
      setLoading(false)
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 className="auth-title">Knowledge Circle</h1>
        <p className="auth-subtitle">Collaborative Knowledge Sharing Platform</p>

        <h2 className="auth-heading">Log in</h2>

        {notice && <p className="banner banner--success">{notice}</p>}
        {error && <p className="banner banner--error">{error}</p>}

        <form className="form" onSubmit={handleSubmit} noValidate>
          <div className="field">
            <label className="field-label" htmlFor="login-email">
              Email
            </label>
            <input
              id="login-email"
              className="field-input"
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              value={email}
              onChange={(event) => setEmail(event.target.value)}
            />
            {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}
          </div>

          <div className="field">
            <label className="field-label" htmlFor="login-password">
              Password
            </label>
            <input
              id="login-password"
              className="field-input"
              type="password"
              autoComplete="current-password"
              placeholder="Your password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
            {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
          </div>

          <button className="btn btn--primary" type="submit" disabled={loading}>
            {loading ? 'Logging in...' : 'Login'}
          </button>
        </form>

        <p className="switch">
          No account yet?{' '}
          <button className="btn-link" type="button" onClick={onGoToRegister}>
            Register
          </button>
        </p>
      </div>
    </div>
  )
}

export default Login
