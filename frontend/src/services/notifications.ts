import api from './api'

/** Stable event names sent by the backend. */
export type NotificationType =
  | 'ANSWER_RECEIVED'
  | 'COMMENT_ON_ANSWER'
  | 'REPLY_TO_COMMENT'
  | 'ANSWER_UPVOTED'
  | 'ANSWER_DOWNVOTED'
  | 'QUESTION_UPVOTED'
  | 'QUESTION_DOWNVOTED'
  | 'QUESTION_FOLLOWED'
  | 'ANSWER_ON_FOLLOWED_QUESTION'

export interface NotificationActor {
  id: number | null
  username: string
  profilePicture: string | null
  anonymous: boolean
}

export interface NotificationQuestion {
  id: number
  title: string
}

export interface NotificationItem {
  id: number
  type: NotificationType | string
  actor: NotificationActor
  message: string
  question: NotificationQuestion | null
  answerId: number | null
  commentId: number | null
  isRead: boolean
  createdAt: string
}

export interface NotificationPage {
  items: NotificationItem[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasMore: boolean
}

export type NotificationFilter = 'all' | 'unread' | 'read'

/** Related answer or comment to highlight when a notification opens its question. */
export interface NotificationTarget {
  answerId: number | null
  commentId: number | null
}

/** Action phrase built from the notification type. No user name is stored here. */
const ACTION_PHRASES: Record<string, string> = {
  ANSWER_RECEIVED: 'answered your question',
  COMMENT_ON_ANSWER: 'commented on your answer',
  REPLY_TO_COMMENT: 'replied to your comment',
  ANSWER_UPVOTED: 'upvoted your answer',
  ANSWER_DOWNVOTED: 'downvoted your answer',
  QUESTION_UPVOTED: 'upvoted your question',
  QUESTION_DOWNVOTED: 'downvoted your question',
  QUESTION_FOLLOWED: 'started following your question',
  ANSWER_ON_FOLLOWED_QUESTION: "answered a question you're following",
}

/** Complete action phrase for a notification, from its stable type. */
export function notificationAction(item: NotificationItem): string {
  return ACTION_PHRASES[item.type] ?? item.message
}

/** GET /api/notifications. Newest first. */
export async function listNotifications(
  page = 0,
  size = 20,
  filter: NotificationFilter = 'all',
): Promise<NotificationPage> {
  const { data } = await api.get<NotificationPage>('/notifications', {
    params: { page, size, filter },
  })
  return data
}

/** GET /api/notifications/unread-count. */
export async function getUnreadCount(): Promise<number> {
  const { data } = await api.get<{ count: number }>('/notifications/unread-count')
  return data.count
}

/** PATCH /api/notifications/{id}/read. */
export async function markNotificationRead(id: number): Promise<NotificationItem> {
  const { data } = await api.patch<NotificationItem>(`/notifications/${id}/read`)
  return data
}

/** PATCH /api/notifications/read-all. */
export async function markAllNotificationsRead(): Promise<number> {
  const { data } = await api.patch<{ updated: number }>('/notifications/read-all')
  return data.updated
}

/** DELETE /api/notifications/{id}. */
export async function deleteNotification(id: number): Promise<void> {
  await api.delete(`/notifications/${id}`)
}
