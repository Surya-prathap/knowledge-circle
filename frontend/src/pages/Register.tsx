import { useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage, registerUser } from '../services/auth'
import AuthLayout from '../components/AuthLayout'
import Icon from '../components/Icon'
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
  const [showPassword, setShowPassword] = useState(false)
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
    <AuthLayout
      heading="Create your account"
      subheading="Join Knowledge Circle and start sharing what you know."
    >
      {error && (
        <p className="banner banner--error auth-banner" role="alert">
          <Icon name="alert" size={16} />
          <span>{error}</span>
        </p>
      )}

      <form className="form" onSubmit={handleSubmit} noValidate>
        <div className="field">
          <label className="field-label" htmlFor="register-name">
            Full name
          </label>
          <div className="input-wrap">
            <span className="input-icon">
              <Icon name="user" size={17} />
            </span>
            <input
              id="register-name"
              className={`field-input${fieldErrors.name ? ' field-input--invalid' : ''}`}
              type="text"
              autoComplete="name"
              placeholder="e.g. Ada Lovelace"
              value={name}
              aria-invalid={fieldErrors.name ? true : undefined}
              aria-describedby={fieldErrors.name ? 'register-name-error' : undefined}
              onChange={(event) => setName(event.target.value)}
            />
          </div>
          {fieldErrors.name && (
            <span className="field-error" id="register-name-error">
              {fieldErrors.name}
            </span>
          )}
        </div>

        <div className="field">
          <label className="field-label" htmlFor="register-email">
            Email
          </label>
          <div className="input-wrap">
            <span className="input-icon">
              <Icon name="mail" size={17} />
            </span>
            <input
              id="register-email"
              className={`field-input${fieldErrors.email ? ' field-input--invalid' : ''}`}
              type="email"
              autoComplete="email"
              placeholder="you@example.com"
              value={email}
              aria-invalid={fieldErrors.email ? true : undefined}
              aria-describedby={fieldErrors.email ? 'register-email-error' : undefined}
              onChange={(event) => setEmail(event.target.value)}
            />
          </div>
          {fieldErrors.email && (
            <span className="field-error" id="register-email-error">
              {fieldErrors.email}
            </span>
          )}
        </div>

        <div className="field">
          <label className="field-label" htmlFor="register-password">
            Password
          </label>
          <div className="input-wrap input-wrap--action">
            <span className="input-icon">
              <Icon name="lock" size={17} />
            </span>
            <input
              id="register-password"
              className={`field-input${fieldErrors.password ? ' field-input--invalid' : ''}`}
              type={showPassword ? 'text' : 'password'}
              autoComplete="new-password"
              placeholder="At least 8 characters"
              value={password}
              aria-invalid={fieldErrors.password ? true : undefined}
              aria-describedby={
                fieldErrors.password ? 'register-password-error' : 'register-password-hint'
              }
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
          {fieldErrors.password ? (
            <span className="field-error" id="register-password-error">
              {fieldErrors.password}
            </span>
          ) : (
            <span className="field-hint" id="register-password-hint">
              Use 8 or more characters.
            </span>
          )}
        </div>

        <button className="btn btn--primary btn--lg btn--block auth-submit" type="submit" disabled={loading}>
          {loading ? (
            <>
              <span className="spinner spinner--light" aria-hidden="true" />
              Creating account...
            </>
          ) : (
            'Create account'
          )}
        </button>
      </form>

      <p className="auth-switch">
        Already have an account?{' '}
        <button className="btn-link" type="button" onClick={onGoToLogin}>
          Log in
        </button>
      </p>
    </AuthLayout>
  )
}

export default Register
