import { useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage, registerUser } from '../services/auth'
import './Auth.css'

interface RegisterProps {
  onRegistered: (email: string) => void
  onGoToLogin: () => void
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/**
 * Registration screen.
 * On success it goes back to the login screen, because the backend gives no token here.
 */
function Register({ onRegistered, onGoToLogin }: RegisterProps) {
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [fieldErrors, setFieldErrors] = useState<{
    name?: string
    email?: string
    password?: string
  }>({})
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  function validate(): boolean {
    const next: { name?: string; email?: string; password?: string } = {}
    if (!name.trim()) {
      next.name = 'Name is required'
    }
    if (!email.trim()) {
      next.email = 'Email is required'
    } else if (!EMAIL_PATTERN.test(email.trim())) {
      next.email = 'Enter a valid email address'
    }
    if (!password) {
      next.password = 'Password is required'
    } else if (password.length < 8) {
      next.password = 'Password must be at least 8 characters'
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
      await registerUser({ name: name.trim(), email: email.trim(), password })
      onRegistered(email.trim())
    } catch (err) {
      setError(getErrorMessage(err, 'Registration failed. Please try again.'))
      setLoading(false)
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 className="auth-title">Knowledge Circle</h1>
        <p className="auth-subtitle">Collaborative Knowledge Sharing Platform</p>

        <h2 className="auth-heading">Create account</h2>

        {error && <p className="banner banner--error">{error}</p>}

        <form className="form" onSubmit={handleSubmit} noValidate>
          <div className="field">
            <label className="field-label" htmlFor="register-name">
              Name
            </label>
            <input
              id="register-name"
              className="field-input"
              type="text"
              autoComplete="name"
              placeholder="Your name"
              value={name}
              onChange={(event) => setName(event.target.value)}
            />
            {fieldErrors.name && <span className="field-error">{fieldErrors.name}</span>}
          </div>

          <div className="field">
            <label className="field-label" htmlFor="register-email">
              Email
            </label>
            <input
              id="register-email"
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
            <label className="field-label" htmlFor="register-password">
              Password
            </label>
            <input
              id="register-password"
              className="field-input"
              type="password"
              autoComplete="new-password"
              placeholder="At least 8 characters"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
            />
            {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
          </div>

          <button className="btn btn--primary" type="submit" disabled={loading}>
            {loading ? 'Creating account...' : 'Register'}
          </button>
        </form>

        <p className="switch">
          Already have an account?{' '}
          <button className="btn-link" type="button" onClick={onGoToLogin}>
            Log in
          </button>
        </p>
      </div>
    </div>
  )
}

export default Register
