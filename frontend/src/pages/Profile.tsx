import type { UserProfile } from '../services/auth'
import AuthLayout from '../components/AuthLayout'
import Icon from '../components/Icon'
import './Auth.css'

interface ProfileProps {
  user: UserProfile
  onLogout: () => void
}

/** Shown after login. Basic profile plus a logout button. */
function Profile({ user, onLogout }: ProfileProps) {
  return (
    <AuthLayout heading="Your profile" subheading="Account details for your Knowledge Circle account.">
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

      <div className="profile-card__actions">
        <button className="btn btn--secondary" type="button" onClick={onLogout}>
          <Icon name="logout" size={16} />
          Logout
        </button>
      </div>
    </AuthLayout>
  )
}

export default Profile
