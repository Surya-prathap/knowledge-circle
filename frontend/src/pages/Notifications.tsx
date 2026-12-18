import { useCallback, useEffect, useRef, useState } from 'react'
import { getErrorMessage } from '../services/auth'
import {
  deleteNotification,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  notificationAction,
} from '../services/notifications'
import type {
  NotificationFilter,
  NotificationItem,
  NotificationTarget,
} from '../services/notifications'
import Icon from '../components/Icon'
import UserAvatar from '../components/UserAvatar'
import { formatDate, formatRelativeTime } from '../utils/format'
import '../components/Notifications.css'

interface NotificationsProps {
  onBack: () => void
  onOpenQuestion: (questionId: number, target?: NotificationTarget) => void
  unreadCount: number
  onUnreadCountChange: (count: number) => void
}

const PAGE_SIZE = 20

/** Dedicated notifications page with All/Unread/Read filters and load more. */
function Notifications({
  onBack,
  onOpenQuestion,
  unreadCount,
  onUnreadCountChange,
}: NotificationsProps) {
  const [filter, setFilter] = useState<NotificationFilter>('all')
  const [items, setItems] = useState<NotificationItem[]>([])
  const [page, setPage] = useState(0)
  const [hasMore, setHasMore] = useState(false)
  const [total, setTotal] = useState(0)
  const [loading, setLoading] = useState(true)
  const [loadingMore, setLoadingMore] = useState(false)
  const [error, setError] = useState('')
  const [actionError, setActionError] = useState('')
  const [markingAll, setMarkingAll] = useState(false)
  const [busyId, setBusyId] = useState<number | null>(null)
  const [deletingId, setDeletingId] = useState<number | null>(null)

  const requestId = useRef(0)

  const load = useCallback(
    async (targetFilter: NotificationFilter, targetPage: number, append: boolean) => {
      const current = append ? requestId.current : ++requestId.current
      if (append) setLoadingMore(true)
      else {
        setLoading(true)
        setError('')
      }
      try {
        const result = await listNotifications(targetPage, PAGE_SIZE, targetFilter)
        if (current !== requestId.current) return
        setItems((prev) => (append ? [...prev, ...result.items] : result.items))
        setPage(result.page)
        setHasMore(result.hasMore)
        setTotal(result.totalElements)
      } catch (err) {
        if (current !== requestId.current) return
        setError(getErrorMessage(err, 'Could not load notifications.'))
      } finally {
        if (current === requestId.current) {
          setLoading(false)
          setLoadingMore(false)
        }
      }
    },
    [],
  )

  useEffect(() => {
    setItems([])
    setTotal(0)
    setHasMore(false)
    setActionError('')
    void load(filter, 0, false)
  }, [filter, load])

  async function handleMarkAll() {
    if (markingAll || unreadCount === 0) return
    setMarkingAll(true)
    setActionError('')
    try {
      await markAllNotificationsRead()
      onUnreadCountChange(0)
      if (filter === 'unread') {
        await load(filter, 0, false)
      } else {
        setItems((prev) => prev.map((item) => ({ ...item, isRead: true })))
      }
    } catch (err) {
      setActionError(getErrorMessage(err, 'Could not mark notifications as read.'))
    } finally {
      setMarkingAll(false)
    }
  }

  async function handleOpen(item: NotificationItem) {
    if (busyId !== null) return
    setBusyId(item.id)
    setActionError('')

    // Marking read is best effort: a failure must not stop navigation.
    if (!item.isRead) {
      try {
        await markNotificationRead(item.id)
        onUnreadCountChange(Math.max(0, unreadCount - 1))
        if (filter === 'unread') {
          setItems((prev) => prev.filter((entry) => entry.id !== item.id))
          setTotal((prev) => Math.max(0, prev - 1))
        } else {
          setItems((prev) =>
            prev.map((entry) => (entry.id === item.id ? { ...entry, isRead: true } : entry)),
          )
        }
      } catch (err) {
        setActionError(getErrorMessage(err, 'Could not mark the notification as read.'))
      }
    }

    if (item.question) {
      onOpenQuestion(item.question.id, {
        answerId: item.answerId,
        commentId: item.commentId,
      })
    }
    setBusyId(null)
  }

  async function handleDelete(item: NotificationItem) {
    if (deletingId !== null) return
    setDeletingId(item.id)
    setActionError('')
    try {
      await deleteNotification(item.id)
      setItems((prev) => prev.filter((entry) => entry.id !== item.id))
      setTotal((prev) => Math.max(0, prev - 1))
      if (!item.isRead) onUnreadCountChange(Math.max(0, unreadCount - 1))
    } catch (err) {
      setActionError(getErrorMessage(err, 'Could not delete the notification.'))
    } finally {
      setDeletingId(null)
    }
  }

  const emptyTitle =
    filter === 'unread'
      ? 'No unread notifications'
      : filter === 'read'
        ? 'No read notifications'
        : 'No notifications yet'
  const emptyText =
    filter === 'unread'
      ? 'You are all caught up. New activity on your content will appear here.'
      : filter === 'read'
        ? 'Notifications you open or mark as read will appear here.'
        : 'When someone answers, comments, votes or follows, you will see it here.'

  return (
    <main className="notif-page">
      <div className="notif-page__head">
        <button className="q-back" type="button" onClick={onBack}>
          <Icon name="arrow-left" size={17} />
          Back to questions
        </button>
        <div className="notif-page__title-row">
          <div>
            <h1 className="notif-page__title">Notifications</h1>
            <p className="notif-page__sub">
              {unreadCount > 0
                ? `${unreadCount} unread notification${unreadCount === 1 ? '' : 's'}`
                : 'You have no unread notifications.'}
            </p>
          </div>
          <button
            className="btn btn--secondary btn--sm"
            type="button"
            onClick={() => void handleMarkAll()}
            disabled={markingAll || unreadCount === 0}
          >
            <Icon name="check" size={15} />
            {markingAll ? 'Saving...' : 'Mark all as read'}
          </button>
        </div>

        <div className="notif-filters" role="tablist" aria-label="Notification filters">
          {(['all', 'unread', 'read'] as NotificationFilter[]).map((option) => (
            <button
              key={option}
              className={`notif-filter${filter === option ? ' notif-filter--active' : ''}`}
              type="button"
              role="tab"
              aria-selected={filter === option}
              onClick={() => setFilter(option)}
            >
              {option === 'all' ? 'All' : option === 'unread' ? 'Unread' : 'Read'}
            </button>
          ))}
          {!loading && !error && <span className="notif-filters__count">{total}</span>}
        </div>
      </div>

      {actionError && (
        <p className="banner banner--error notif-gap" role="alert">
          <Icon name="alert" size={16} />
          <span>{actionError}</span>
        </p>
      )}
      {error && (
        <p className="banner banner--error notif-gap" role="alert">
          <Icon name="alert" size={16} />
          <span>{error}</span>
          <button className="notif-link notif-link--strong" type="button" onClick={() => void load(filter, 0, false)}>
            Retry
          </button>
        </p>
      )}

      {loading ? (
        <div className="loading-state" role="status">
          <span className="spinner" aria-hidden="true" />
          Loading notifications...
        </div>
      ) : !error && items.length === 0 ? (
        <div className="empty-state notif-empty">
          <span className="empty-state__icon">
            <Icon name="bell" size={20} />
          </span>
          <p className="empty-state__title">{emptyTitle}</p>
          <p className="empty-state__text">{emptyText}</p>
        </div>
      ) : (
        <>
          <ul className="notif-cards">
            {items.map((item) => (
              <li
                key={item.id}
                className={`notif-card${item.isRead ? ' notif-card--read' : ''}`}
              >
                <button
                  className="notif-card__main"
                  type="button"
                  disabled={busyId === item.id}
                  onClick={() => void handleOpen(item)}
                >
                  <UserAvatar
                    name={item.actor.username}
                    profilePicture={item.actor.profilePicture}
                    anonymous={item.actor.anonymous}
                  />
                  <span className="notif-card__body">
                    <span className="notif-card__line">
                      <strong>{item.actor.username}</strong> {notificationAction(item)}
                    </span>
                    {item.question ? (
                      <span className="notif-card__context">&ldquo;{item.question.title}&rdquo;</span>
                    ) : (
                      <span className="notif-card__context notif-card__context--gone">
                        This question is no longer available.
                      </span>
                    )}
                    <span
                      className="notif-card__time"
                      title={formatDate(item.createdAt)}
                    >
                      {formatRelativeTime(item.createdAt)}
                    </span>
                  </span>
                  {!item.isRead && <span className="notif-dot notif-dot--card" aria-label="Unread" />}
                </button>
                <button
                  className="notif-card__delete"
                  type="button"
                  aria-label="Delete notification"
                  title="Delete notification"
                  disabled={deletingId === item.id}
                  onClick={() => void handleDelete(item)}
                >
                  <Icon name="trash" size={15} />
                </button>
              </li>
            ))}
          </ul>

          {hasMore && (
            <div className="notif-more">
              <button
                className="btn btn--secondary btn--sm"
                type="button"
                disabled={loadingMore}
                onClick={() => void load(filter, page + 1, true)}
              >
                {loadingMore ? 'Loading...' : 'Load more'}
              </button>
            </div>
          )}
        </>
      )}
    </main>
  )
}

export default Notifications
