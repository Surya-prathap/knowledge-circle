import { useEffect, useState } from 'react'
import type { UserProfile } from '../services/auth'
import type { NotificationTarget } from '../services/notifications'
import { initials } from '../utils/format'
import Brand from './Brand'
import Icon from './Icon'
import NotificationBell from './NotificationBell'

interface AppHeaderProps {
  user: UserProfile
  onLogout: () => void
  activePage?: 'questions' | 'notifications'
  unreadCount?: number
  onUnreadCountChange?: (count: number) => void
  onOpenNotifications?: () => void
  onOpenQuestion?: (questionId: number, target?: NotificationTarget) => void
}

/** Sticky top header with brand, the main section links, notifications and the signed-in user. */
function AppHeader({
  user,
  onLogout,
  activePage = 'questions',
  unreadCount = 0,
  onUnreadCountChange,
  onOpenNotifications,
  onOpenQuestion,
}: AppHeaderProps) {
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
            <span
              className={`app-nav__link${activePage === 'questions' ? ' app-nav__link--active' : ''}`}
              aria-current={activePage === 'questions' ? 'page' : undefined}
            >
              <Icon name="layers" size={16} />
              Questions
            </span>
          </nav>
        </div>

        <div className="app-header__user">
          {onUnreadCountChange && (
            <NotificationBell
              unreadCount={unreadCount}
              onUnreadCountChange={onUnreadCountChange}
              onOpenAll={() => {
                setMenuOpen(false)
                onOpenNotifications?.()
              }}
              onOpenQuestion={(questionId, target) => {
                setMenuOpen(false)
                onOpenQuestion?.(questionId, target)
              }}
            />
          )}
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
            className={`app-mobile-menu__link${activePage === 'questions' ? ' app-mobile-menu__link--active' : ''}`}
            aria-current={activePage === 'questions' ? 'page' : undefined}
          >
            <Icon name="layers" size={16} />
            Questions
          </span>
          {onOpenNotifications && (
            <button
              className={`app-mobile-menu__link app-mobile-menu__btn${activePage === 'notifications' ? ' app-mobile-menu__link--active' : ''}`}
              type="button"
              aria-current={activePage === 'notifications' ? 'page' : undefined}
              onClick={() => {
                setMenuOpen(false)
                onOpenNotifications()
              }}
            >
              <Icon name="bell" size={16} />
              Notifications
            </button>
          )}
        </nav>
      )}
    </header>
  )
}

export default AppHeader
