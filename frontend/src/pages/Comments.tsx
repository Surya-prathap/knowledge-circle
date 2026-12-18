import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage } from '../services/auth'
import type { UserProfile } from '../services/auth'
import { createComment, deleteComment, listComments, updateComment } from '../services/comments'
import type { Comment } from '../services/comments'
import ConfirmDialog from '../components/ConfirmDialog'
import Icon from '../components/Icon'
import { formatDate, initials } from '../utils/format'
import { useAutoDismissMessage } from '../utils/useAutoDismissMessage'
import './Questions.css'

interface CommentsProps {
  questionId: number
  user: UserProfile
  focusCommentId?: number | null
}

/**
 * Comments and replies for one question.
 * Replies show under their parent comment. One level only.
 * Only the author of a comment or reply sees its Edit and Delete buttons.
 */
function Comments({ questionId, user, focusCommentId = null }: CommentsProps) {
  const [comments, setComments] = useState<Comment[]>([])
  const [highlightedId, setHighlightedId] = useState<number | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError, errorLeaving] = useAutoDismissMessage()
  const [notice, setNotice, noticeLeaving] = useAutoDismissMessage()

  // New comment form
  const [content, setContent] = useState('')
  const [postError, setPostError, postErrorLeaving] = useAutoDismissMessage()
  const [posting, setPosting] = useState(false)

  // Reply form
  const [replyToId, setReplyToId] = useState<number | null>(null)
  const [replyContent, setReplyContent] = useState('')
  const [replyError, setReplyError, replyErrorLeaving] = useAutoDismissMessage()
  const [postingReply, setPostingReply] = useState(false)

  // Edit form
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editContent, setEditContent] = useState('')
  const [editError, setEditError, editErrorLeaving] = useAutoDismissMessage()
  const [saving, setSaving] = useState(false)
  const [deletingId, setDeletingId] = useState<number | null>(null)
  const [confirmComment, setConfirmComment] = useState<Comment | null>(null)

  const loadComments = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      setComments(await listComments(questionId))
    } catch (err) {
      setError(getErrorMessage(err, 'Could not load comments.'))
    } finally {
      setLoading(false)
    }
  }, [questionId])

  useEffect(() => {
    setContent('')
    setPostError('')
    setNotice('')
    setReplyToId(null)
    setReplyContent('')
    setReplyError('')
    setEditingId(null)
    setEditError('')
    setConfirmComment(null)
    setHighlightedId(null)
    void loadComments()
  }, [loadComments])

  // Scroll to the comment from a notification and flash it briefly.
  useEffect(() => {
    if (focusCommentId === null || comments.length === 0) return
    const target = document.getElementById(`comment-${focusCommentId}`)
    if (!target) return
    target.scrollIntoView({ behavior: 'smooth', block: 'center' })
    setHighlightedId(focusCommentId)
    const timer = window.setTimeout(() => setHighlightedId(null), 3000)
    return () => window.clearTimeout(timer)
  }, [focusCommentId, comments.length])

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPostError('')
    setNotice('')

    if (!content.trim()) {
      setPostError('Comment content is required.')
      return
    }

    setPosting(true)
    try {
      await createComment(questionId, content.trim())
      setContent('')
      setNotice('Comment posted.')
      await loadComments()
    } catch (err) {
      setPostError(getErrorMessage(err, 'Could not post the comment.'))
    } finally {
      setPosting(false)
    }
  }

  function startReply(commentId: number) {
    setReplyToId(commentId)
    setReplyContent('')
    setReplyError('')
    setEditingId(null)
    setEditError('')
    setNotice('')
  }

  async function handleReply(event: FormEvent<HTMLFormElement>, commentId: number) {
    event.preventDefault()
    setReplyError('')

    if (!replyContent.trim()) {
      setReplyError('Reply content is required.')
      return
    }

    setPostingReply(true)
    try {
      await createComment(questionId, replyContent.trim(), commentId)
      setReplyToId(null)
      setReplyContent('')
      setNotice('Reply posted.')
      await loadComments()
    } catch (err) {
      setReplyError(getErrorMessage(err, 'Could not post the reply.'))
    } finally {
      setPostingReply(false)
    }
  }

  function startEdit(comment: Comment) {
    setEditingId(comment.id)
    setEditContent(comment.content)
    setEditError('')
    setReplyToId(null)
    setReplyError('')
    setNotice('')
  }

  async function handleEdit(event: FormEvent<HTMLFormElement>, comment: Comment) {
    event.preventDefault()
    setEditError('')

    if (!editContent.trim()) {
      setEditError('Content is required.')
      return
    }

    setSaving(true)
    try {
      await updateComment(comment.id, editContent.trim())
      setEditingId(null)
      setNotice(comment.parentId === null ? 'Comment updated.' : 'Reply updated.')
      await loadComments()
    } catch (err) {
      setEditError(getErrorMessage(err, 'Could not update the content.'))
    } finally {
      setSaving(false)
    }
  }

  async function handleDelete(comment: Comment) {
    setDeletingId(comment.id)
    setError('')
    setNotice('')
    try {
      await deleteComment(comment.id)
      if (editingId === comment.id) setEditingId(null)
      if (replyToId === comment.id) setReplyToId(null)
      setNotice(comment.parentId === null ? 'Comment deleted.' : 'Reply deleted.')
      await loadComments()
    } catch (err) {
      setError(getErrorMessage(err, 'Could not delete the content.'))
    } finally {
      setDeletingId(null)
    }
  }

  function handleConfirmDelete() {
    if (!confirmComment) return
    const target = confirmComment
    setConfirmComment(null)
    void handleDelete(target)
  }

  const isComment = confirmComment !== null && confirmComment.parentId === null

  function renderEditForm(comment: Comment, label: string) {
    return (
      <form
        className="cm-inline-form"
        onSubmit={(event) => handleEdit(event, comment)}
        noValidate
      >
        {editError && (
          <p
            className={`banner banner--error${editErrorLeaving ? ' banner--dismissing' : ''}`}
            role="alert"
          >
            <Icon name="alert" size={15} />
            <span>{editError}</span>
          </p>
        )}
        <div className="field">
          <label className="field-label" htmlFor={`comment-edit-${comment.id}`}>
            {label}
          </label>
          <textarea
            id={`comment-edit-${comment.id}`}
            className="field-input cm-textarea"
            rows={3}
            value={editContent}
            onChange={(event) => setEditContent(event.target.value)}
          />
        </div>
        <div className="cm-inline-actions">
          <button className="btn btn--primary btn--sm" type="submit" disabled={saving}>
            {saving ? 'Saving...' : 'Save changes'}
          </button>
          <button
            className="btn btn--ghost btn--sm"
            type="button"
            disabled={saving}
            onClick={() => setEditingId(null)}
          >
            Cancel
          </button>
        </div>
      </form>
    )
  }

  function renderOwnActions(comment: Comment, busy: boolean) {
    if (comment.authorId !== user.id) return null
    return (
      <>
        <button
          className="cm-action"
          type="button"
          onClick={() => startEdit(comment)}
          disabled={busy}
        >
          <Icon name="pencil" size={13} />
          Edit
        </button>
        <button
          className="cm-action cm-action--danger"
          type="button"
          onClick={() => setConfirmComment(comment)}
          disabled={busy}
        >
          <Icon name="trash" size={13} />
          {deletingId === comment.id ? 'Deleting...' : 'Delete'}
        </button>
      </>
    )
  }

  const topLevel = comments.filter((comment) => comment.parentId === null)

  return (
    <section className="q-section q-section--comments">
      <div className="q-section__head">
        <h3 className="q-section__title">Comments</h3>
        {!loading && <span className="q-count">{topLevel.length}</span>}
      </div>

      {notice && (
        <p
          className={`banner banner--success q-gap-sm${noticeLeaving ? ' banner--dismissing' : ''}`}
          role="status"
        >
          <Icon name="check-circle" size={16} />
          <span>{notice}</span>
        </p>
      )}
      {error && (
        <p
          className={`banner banner--error q-gap-sm${errorLeaving ? ' banner--dismissing' : ''}`}
          role="alert"
        >
          <Icon name="alert" size={16} />
          <span>{error}</span>
        </p>
      )}

      {loading ? (
        <div className="loading-state" role="status">
          <span className="spinner" aria-hidden="true" />
          Loading comments...
        </div>
      ) : topLevel.length === 0 ? (
        <div className="empty-state">
          <span className="empty-state__icon">
            <Icon name="message" size={19} />
          </span>
          <p className="empty-state__title">No comments yet</p>
          <p className="empty-state__text">Join the discussion. Write the first comment.</p>
        </div>
      ) : (
        <ul className="cm-list">
          {topLevel.map((comment) => {
            const replies = comments.filter((item) => item.parentId === comment.id)
            const busy = deletingId === comment.id
            return (
              <li
                key={comment.id}
                id={`comment-${comment.id}`}
                className={`cm-item${highlightedId === comment.id ? ' q-target' : ''}`}
              >
                {editingId === comment.id ? (
                  renderEditForm(comment, 'Edit comment')
                ) : (
                  <div className="cm-row">
                    <span className="avatar avatar--sm" aria-hidden="true">
                      {initials(comment.authorName)}
                    </span>
                    <div className="cm-content">
                      <div className="cm-head">
                        <span className="cm-author">{comment.authorName}</span>
                        <span className="cm-meta">
                          {formatDate(comment.createdAt)}
                          {comment.updatedAt !== comment.createdAt &&
                            ` · Edited ${formatDate(comment.updatedAt)}`}
                        </span>
                      </div>
                      <p className="cm-body">{comment.content}</p>
                      <div className="cm-actions">
                        <button
                          className="cm-action"
                          type="button"
                          onClick={() => startReply(comment.id)}
                          disabled={busy || postingReply}
                        >
                          <Icon name="message" size={13} />
                          Reply
                        </button>
                        {renderOwnActions(comment, busy || postingReply)}
                      </div>

                      {replyToId === comment.id && (
                        <form
                          className="cm-inline-form"
                          onSubmit={(event) => handleReply(event, comment.id)}
                          noValidate
                        >
                          {replyError && (
                            <p
                              className={`banner banner--error${replyErrorLeaving ? ' banner--dismissing' : ''}`}
                              role="alert"
                            >
                              <Icon name="alert" size={15} />
                              <span>{replyError}</span>
                            </p>
                          )}
                          <div className="field">
                            <label className="field-label" htmlFor={`reply-content-${comment.id}`}>
                              Reply to {comment.authorName}
                            </label>
                            <textarea
                              id={`reply-content-${comment.id}`}
                              className="field-input cm-textarea"
                              rows={2}
                              placeholder="Write your reply"
                              value={replyContent}
                              onChange={(event) => setReplyContent(event.target.value)}
                            />
                          </div>
                          <div className="cm-inline-actions">
                            <button
                              className="btn btn--primary btn--sm"
                              type="submit"
                              disabled={postingReply}
                            >
                              {postingReply ? 'Posting...' : 'Post Reply'}
                            </button>
                            <button
                              className="btn btn--ghost btn--sm"
                              type="button"
                              disabled={postingReply}
                              onClick={() => {
                                setReplyToId(null)
                                setReplyError('')
                              }}
                            >
                              Cancel
                            </button>
                          </div>
                        </form>
                      )}

                      {replies.length > 0 && (
                        <ul className="cm-replies">
                          {replies.map((reply) => (
                            <li
                              key={reply.id}
                              id={`comment-${reply.id}`}
                              className={`cm-reply${highlightedId === reply.id ? ' q-target' : ''}`}
                            >
                              {editingId === reply.id ? (
                                renderEditForm(reply, 'Edit reply')
                              ) : (
                                <div className="cm-row">
                                  <span className="cm-avatar" aria-hidden="true">
                                    <span className="avatar avatar--sm">
                                      {initials(reply.authorName)}
                                    </span>
                                  </span>
                                  <div className="cm-content">
                                    <div className="cm-head">
                                      <span className="cm-author">{reply.authorName}</span>
                                      <span className="cm-meta">
                                        {formatDate(reply.createdAt)}
                                        {reply.updatedAt !== reply.createdAt &&
                                          ` · Edited ${formatDate(reply.updatedAt)}`}
                                      </span>
                                    </div>
                                    <p className="cm-body">{reply.content}</p>
                                    <div className="cm-actions">
                                      {renderOwnActions(reply, deletingId === reply.id)}
                                    </div>
                                  </div>
                                </div>
                              )}
                            </li>
                          ))}
                        </ul>
                      )}
                    </div>
                  </div>
                )}
              </li>
            )
          })}
        </ul>
      )}

      <div className="composer">
        <h3 className="composer__title">Write a comment</h3>
        {postError && (
          <p
            className={`banner banner--error${postErrorLeaving ? ' banner--dismissing' : ''}`}
            role="alert"
          >
            <Icon name="alert" size={16} />
            <span>{postError}</span>
          </p>
        )}
        <form className="form" onSubmit={handleCreate} noValidate>
          <div className="field">
            <label className="field-label" htmlFor="comment-content">
              Comment
            </label>
            <textarea
              id="comment-content"
              className="field-input q-textarea"
              rows={3}
              placeholder="Write your comment"
              value={content}
              onChange={(event) => setContent(event.target.value)}
            />
          </div>
          <button className="btn btn--accent btn--sm q-self-start" type="submit" disabled={posting}>
            <Icon name="send" size={15} />
            {posting ? 'Posting...' : 'Post Comment'}
          </button>
        </form>
      </div>

      <ConfirmDialog
        open={confirmComment !== null}
        title={isComment ? 'Delete this comment and its replies?' : 'Delete this reply?'}
        message="This action cannot be undone."
        confirmLabel={
          deletingId === confirmComment?.id
            ? 'Deleting...'
            : isComment
              ? 'Delete comment'
              : 'Delete reply'
        }
        busy={confirmComment !== null && deletingId === confirmComment.id}
        onConfirm={handleConfirmDelete}
        onCancel={() => setConfirmComment(null)}
      />
    </section>
  )
}

export default Comments
