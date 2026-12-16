import type { UserProfile } from '../services/auth'
import './Auth.css'

interface ProfileProps {
  user: UserProfile
  onLogout: () => void
}

/** Shown after login. Basic profile plus a logout button. */
function Profile({ user, onLogout }: ProfileProps) {
  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 className="auth-title">Knowledge Circle</h1>
        <p className="auth-subtitle">Collaborative Knowledge Sharing Platform</p>

        <h2 className="auth-heading">Your profile</h2>

        <div className="profile">
          <div className="profile-row">
            <span className="profile-label">Name</span>
            <span className="profile-value">{user.name}</span>
          </div>
          <div className="profile-row">
            <span className="profile-label">Email</span>
            <span className="profile-value">{user.email}</span>
          </div>
        </div>

        <button className="btn btn--secondary" type="button" onClick={onLogout}>
          Logout
        </button>
      </div>
    </div>
  )
}

export default Profile
