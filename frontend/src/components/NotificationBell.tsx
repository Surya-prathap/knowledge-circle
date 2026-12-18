import { useCallback, useEffect, useRef, useState } from 'react'
import { getErrorMessage } from '../services/auth'
import {
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  notificationAction,
} from '../services/notifications'
import type { NotificationItem, NotificationTarget } from '../services/notifications'
import { formatRelativeTime } from '../utils/format'
import Icon from './Icon'
import UserAvatar from './UserAvatar'
import './Notifications.css'

interface NotificationBellProps {
  unreadCount: number
  onUnreadCountChange: (count: number) => void
  onOpenAll: () => void
  onOpenQuestion: (questionId: number, target?: NotificationTarget) => void
}

/** Header bell with an unread badge and a recent-notifications dropdown. */
function NotificationBell({
  unreadCount,
  onUnreadCountChange,
  onOpenAll,
  onOpenQuestion,
}: NotificationBellProps) {
  const [open, setOpen] = useState(false)
  const [items, setItems] = useState<NotificationItem[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [markingAll, setMarkingAll] = useState(false)
  const [busyId, setBusyId] = useState<number | null>(null)
  const wrapRef = useRef<HTMLDivElement>(null)

  const loadRecent = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const page = await listNotifications(0, 8, 'all')
      setItems(page.items)
    } catch (err) {
      setError(getErrorMessage(err, 'Could not load notifications.'))
    } finally {
      setLoading(false)
    }
  }, [])

  function toggleOpen() {
    const next = !open
    setOpen(next)
    if (next) void loadRecent()
  }

  useEffect(() => {
    if (!open) return

    function handleMouseDown(event: MouseEvent) {
      if (wrapRef.current && !wrapRef.current.contains(event.target as Node)) {
        setOpen(false)
      }
    }
    function handleKeyDown(event: KeyboardEvent) {
      if (event.key === 'Escape') setOpen(false)
    }

    document.addEventListener('mousedown', handleMouseDown)
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('mousedown', handleMouseDown)
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [open])

  async function handleOpenItem(item: NotificationItem) {
    if (busyId !== null) return
    setBusyId(item.id)
    setError('')

    // Marking read is best effort: a failure must not stop navigation.
    if (!item.isRead) {
      try {
        await markNotificationRead(item.id)
        setItems((prev) =>
          prev.map((entry) => (entry.id === item.id ? { ...entry, isRead: true } : entry)),
        )
        onUnreadCountChange(Math.max(0, unreadCount - 1))
      } catch (err) {
        setError(getErrorMessage(err, 'Could not mark the notification as read.'))
      }
    }

    setOpen(false)
    if (item.question) {
      onOpenQuestion(item.question.id, {
        answerId: item.answerId,
        commentId: item.commentId,
      })
    }
    setBusyId(null)
  }

  async function handleMarkAll() {
    if (markingAll || unreadCount === 0) return
    setMarkingAll(true)
    setError('')
    try {
      await markAllNotificationsRead()
      setItems((prev) => prev.map((entry) => ({ ...entry, isRead: true })))
      onUnreadCountChange(0)
    } catch (err) {
      setError(getErrorMessage(err, 'Could not mark notifications as read.'))
    } finally {
      setMarkingAll(false)
    }
  }

  const badge = unreadCount > 99 ? '99+' : String(unreadCount)

  return (
    <div className="notif-bell-wrap" ref={wrapRef}>
      <button
        className={`btn btn--ghost btn--sm notif-bell${open ? ' notif-bell--open' : ''}`}
        type="button"
        aria-label={
          unreadCount > 0 ? `Notifications, ${unreadCount} unread` : 'Notifications'
        }
        aria-expanded={open}
        aria-haspopup="menu"
        title="Notifications"
        onClick={toggleOpen}
      >
        <Icon name="bell" size={19} />
        {unreadCount > 0 && <span className="notif-bell__badge">{badge}</span>}
      </button>

      {open && (
        <div className="notif-dropdown" role="menu" aria-label="Recent notifications">
          <div className="notif-dropdown__head">
            <strong className="notif-dropdown__title">Notifications</strong>
            <button
              className="notif-link"
              type="button"
              onClick={() => void handleMarkAll()}
              disabled={markingAll || unreadCount === 0}
            >
              {markingAll ? 'Saving...' : 'Mark all as read'}
            </button>
          </div>

          {loading && (
            <div className="notif-dropdown__state" role="status">
              <span className="spinner spinner--sm" aria-hidden="true" />
              Loading notifications...
            </div>
          )}
          {!loading && error && (
            <div className="notif-dropdown__state notif-dropdown__state--error" role="alert">
              <span>{error}</span>
              <button className="notif-link" type="button" onClick={() => void loadRecent()}>
                Retry
              </button>
            </div>
          )}
          {!loading && !error && items.length === 0 && (
            <div className="notif-dropdown__empty">
              <Icon name="bell" size={20} />
              <span>No notifications yet.</span>
            </div>
          )}
          {!loading && !error && items.length > 0 && (
            <ul className="notif-dropdown__list">
              {items.map((item) => (
                <li key={item.id}>
                  <button
                    className={`notif-row${item.isRead ? ' notif-row--read' : ''}`}
                    type="button"
                    role="menuitem"
                    disabled={busyId === item.id}
                    onClick={() => void handleOpenItem(item)}
                  >
                    <UserAvatar
                      name={item.actor.username}
                      profilePicture={item.actor.profilePicture}
                      anonymous={item.actor.anonymous}
                    />
                    <span className="notif-row__body">
                      <span className="notif-row__text">
                        <strong>{item.actor.username}</strong> {notificationAction(item)}
                      </span>
                      {item.question && (
                        <span className="notif-row__context">
                          &ldquo;{item.question.title}&rdquo;
                        </span>
                      )}
                      <span className="notif-row__meta">{formatRelativeTime(item.createdAt)}</span>
                    </span>
                    {!item.isRead && (
                      <span className="notif-dot" aria-label="Unread" />
                    )}
                  </button>
                </li>
              ))}
            </ul>
          )}

          <div className="notif-dropdown__foot">
            <button
              className="notif-link notif-link--strong"
              type="button"
              onClick={() => {
                setOpen(false)
                onOpenAll()
              }}
            >
              View all notifications
            </button>
          </div>
        </div>
      )}
    </div>
  )
}

export default NotificationBell
