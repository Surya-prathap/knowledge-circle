import { useEffect, useState } from 'react'
import type { UserProfile } from '../services/auth'
import { initials } from '../utils/format'
import Brand from './Brand'
import Icon from './Icon'

interface AppHeaderProps {
  user: UserProfile
  onLogout: () => void
}

/** Sticky top header with brand, the main section link and the signed-in user. */
function AppHeader({ user, onLogout }: AppHeaderProps) {
  const [menuOpen, setMenuOpen] = useState(false)

  useEffect(() => {
    if (!menuOpen) return

    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') setMenuOpen(false)
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [menuOpen])

  return (
    <header className="app-header">
      <div className="app-header__inner">
        <div className="app-header__left">
          <Brand />
          <nav className="app-nav" aria-label="Main">
            <span className="app-nav__link app-nav__link--active" aria-current="page">
              <Icon name="layers" size={16} />
              Questions
            </span>
          </nav>
        </div>

        <div className="app-header__user">
          <div className="app-user" title={`${user.name} · ${user.email}`}>
            <span className="avatar avatar--sm avatar--navy" aria-hidden="true">
              {initials(user.name)}
            </span>
            <span className="app-user__text">
              <span className="app-user__name">{user.name}</span>
              <span className="app-user__email">{user.email}</span>
            </span>
          </div>
          <button
            className="btn btn--ghost btn--sm app-logout"
            type="button"
            onClick={onLogout}
            title="Log out"
          >
            <Icon name="logout" size={16} />
            <span>Logout</span>
          </button>
          <button
            className="btn btn--ghost btn--sm app-menu-btn"
            type="button"
            aria-label={menuOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={menuOpen}
            aria-controls="app-mobile-menu"
            onClick={() => setMenuOpen((prev) => !prev)}
          >
            <Icon name={menuOpen ? 'close' : 'menu'} size={18} />
          </button>
        </div>
      </div>

      {menuOpen && (
        <nav className="app-mobile-menu" id="app-mobile-menu" aria-label="Main">
          <div className="app-mobile-menu__user">
            <span className="avatar avatar--sm avatar--navy" aria-hidden="true">
              {initials(user.name)}
            </span>
            <span className="app-mobile-menu__text">
              <span className="app-mobile-menu__name">{user.name}</span>
              <span className="app-mobile-menu__email">{user.email}</span>
            </span>
          </div>
          <span
            className="app-mobile-menu__link app-mobile-menu__link--active"
            aria-current="page"
          >
            <Icon name="layers" size={16} />
            Questions
          </span>
        </nav>
      )}
    </header>
  )
}

export default AppHeader
