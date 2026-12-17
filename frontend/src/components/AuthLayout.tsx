import type { ReactNode } from 'react'
import Brand from './Brand'

interface AuthLayoutProps {
  heading: string
  subheading: string
  children: ReactNode
}

/**
 * Centered shell for the login and registration screens.
 * The background uses a quiet paper texture and concentric rings, not a photo.
 */
function AuthLayout({ heading, subheading, children }: AuthLayoutProps) {
  return (
    <div className="auth-shell">
      <div className="auth-rings" aria-hidden="true">
        <svg viewBox="0 0 600 600" fill="none">
          <circle cx="300" cy="300" r="120" />
          <circle cx="300" cy="300" r="200" />
          <circle cx="300" cy="300" r="280" />
          <circle cx="300" cy="300" r="360" />
        </svg>
      </div>

      <main className="auth-stage">
        <div className="auth-brand">
          <Brand showTagline />
        </div>

        <div className="auth-card">
          <header className="auth-card__head">
            <h1 className="auth-heading">{heading}</h1>
            <p className="auth-sub">{subheading}</p>
          </header>
          {children}
        </div>

        <p className="auth-foot">
          <span className="auth-foot__dot" aria-hidden="true" />
          Ask well. Answer generously. Grow together.
        </p>
      </main>
    </div>
  )
}

export default AuthLayout
