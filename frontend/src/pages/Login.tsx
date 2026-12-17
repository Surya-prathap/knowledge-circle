import { useState } from 'react'
import type { FormEvent } from 'react'
import { clearToken } from '../services/api'
import { fetchProfile, getErrorMessage, loginUser } from '../services/auth'
import type { UserProfile } from '../services/auth'
import AuthLayout from '../components/AuthLayout'
import Icon from '../components/Icon'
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
  const [showPassword, setShowPassword] = useState(false)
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
    <AuthLayout
      heading="Welcome back"
      subheading="Log in to continue to your knowledge circle."
    >
      {notice && (
        <p className="banner banner--success auth-banner" role="status">
          <Icon name="check-circle" size={16} />
          <span>{notice}</span>
        </p>
      )}
      {error && (
        <p className="banner banner--error auth-banner" role="alert">
          <Icon name="alert" size={16} />
          <span>{error}</span>
        </p>
      )}

      <form className="form" onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label className="field-label" htmlFor="login-email">
            Email
          </label>
          <div className="input-wrap">
            <span className="input-icon">
              <Icon name="mail" size={17} />
            </span>
            <input
              id="login-email"
              className={`field-input${fieldErrors.email ? ' field-input--invalid' : ''}`}
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              value={email}
              aria-invalid={fieldErrors.email ? true : undefined}
              aria-describedby={fieldErrors.email ? 'login-email-error' : undefined}
              onChange={(event) => setEmail(event.target.value)}
            />
          </div>
          {fieldErrors.email && (
            <span className="field-error" id="login-email-error">
              {fieldErrors.email}
            </span>
          )}
        </div>

        <div className="field">
          <label className="field-label" htmlFor="login-password">
            Password
          </label>
          <div className="input-wrap input-wrap--action">
            <span className="input-icon">
              <Icon name="lock" size={17} />
            </span>
            <input
              id="login-password"
              className={`field-input${fieldErrors.password ? ' field-input--invalid' : ''}`}
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              placeholder="Enter your password"
              value={password}
              aria-invalid={fieldErrors.password ? true : undefined}
              aria-describedby={fieldErrors.password ? 'login-password-error' : undefined}
              onChange={(event) => setPassword(event.target.value)}
            />
            <button
              className="input-toggle"
              type="button"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? 'Hide password' : 'Show password'}
              aria-pressed={showPassword}
              title={showPassword ? 'Hide password' : 'Show password'}
            >
              <Icon name={showPassword ? 'eye-off' : 'eye'} size={17} />
            </button>
          </div>
          {fieldErrors.password && (
            <span className="field-error" id="login-password-error">
              {fieldErrors.password}
            </span>
          )}
        </div>

        <button className="btn btn--primary btn--lg btn--block auth-submit" type="submit" disabled={loading}>
          {loading ? (
            <>
              <span className="spinner spinner--light" aria-hidden="true" />
              Logging in...
            </>
          ) : (
            'Log in'
          )}
        </button>
      </form>

      <p className="auth-switch">
        No account yet?{' '}
        <button className="btn-link" type="button" onClick={onGoToRegister}>
          Create an account
        </button>
      </p>
    </AuthLayout>
  )
}

export default Login
