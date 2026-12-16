import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage } from '../services/auth'
import type { UserProfile } from '../services/auth'
import { createComment, deleteComment, listComments, updateComment } from '../services/comments'
import type { Comment } from '../services/comments'
import './Questions.css'

interface CommentsProps {
  questionId: number
  user: UserProfile
}

function formatDate(value: string): string {
  return new Date(value).toLocaleString()
}

/**
 * Comments and replies for one question.
 * Replies show under their parent comment. One level only.
 * Only the author of a comment or reply sees its Edit and Delete buttons.
 */
function Comments({ questionId, user }: CommentsProps) {
  const [comments, setComments] = useState<Comment[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  // New comment form
  const [content, setContent] = useState('')
  const [postError, setPostError] = useState('')
  const [posting, setPosting] = useState(false)

  // Reply form
  const [replyToId, setReplyToId] = useState<number | null>(null)
  const [replyContent, setReplyContent] = useState('')
  const [replyError, setReplyError] = useState('')
  const [postingReply, setPostingReply] = useState(false)

  // Edit form
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editContent, setEditContent] = useState('')
  const [editError, setEditError] = useState('')
  const [saving, setSaving] = useState(false)
  const [deletingId, setDeletingId] = useState<number | null>(null)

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
    void loadComments()
  }, [loadComments])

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
    const hasReplies = comment.parentId === null
    const message = hasReplies
      ? 'Delete this comment and its replies? This cannot be undone.'
      : 'Delete this reply? This cannot be undone.'
    if (!window.confirm(message)) return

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

  function renderEditForm(comment: Comment, label: string) {
    return (
      <form className="form" onSubmit={(event) => handleEdit(event, comment)} noValidate>
        {editError && <p className="banner banner--error">{editError}</p>}
        <div className="field">
          <label className="field-label" htmlFor={`comment-edit-${comment.id}`}>
            {label}
          </label>
          <textarea
            id={`comment-edit-${comment.id}`}
            className="field-input q-textarea"
            rows={3}
            value={editContent}
            onChange={(event) => setEditContent(event.target.value)}
          />
        </div>
        <div className="q-actions q-actions--tight">
          <button className="q-btn q-btn--primary" type="submit" disabled={saving}>
            {saving ? 'Saving...' : 'Save changes'}
          </button>
          <button
            className="q-btn q-btn--plain"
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
      <div className="q-actions q-actions--tight">
        <button
          className="q-btn q-btn--primary"
          type="button"
          onClick={() => startEdit(comment)}
          disabled={busy}
        >
          Edit
        </button>
        <button
          className="q-btn q-btn--danger"
          type="button"
          onClick={() => handleDelete(comment)}
          disabled={busy}
        >
          {deletingId === comment.id ? 'Deleting...' : 'Delete'}
        </button>
      </div>
    )
  }

  const topLevel = comments.filter((comment) => comment.parentId === null)

  return (
    <section className="q-gap">
      <h3 className="q-heading">Comments</h3>

      {notice && <p className="banner banner--success">{notice}</p>}
      {error && <p className="banner banner--error">{error}</p>}

      {loading ? (
        <p>Loading comments...</p>
      ) : topLevel.length === 0 ? (
        <p className="q-empty">No comments yet. Write the first one.</p>
      ) : (
        <ul className="q-list">
          {topLevel.map((comment) => {
            const replies = comments.filter((item) => item.parentId === comment.id)
            const busy = deletingId === comment.id
            return (
              <li key={comment.id} className="q-card q-item">
                {editingId === comment.id ? (
                  renderEditForm(comment, 'Edit comment')
                ) : (
                  <>
                    <p className="q-meta">
                      By {comment.authorName} · {formatDate(comment.createdAt)}
                      {comment.updatedAt !== comment.createdAt &&
                        ` · Edited ${formatDate(comment.updatedAt)}`}
                    </p>
                    <p className="q-content q-content--tight">{comment.content}</p>
                    <div className="q-actions q-actions--tight">
                      <button
                        className="q-btn q-btn--plain"
                        type="button"
                        onClick={() => startReply(comment.id)}
                        disabled={busy || postingReply}
                      >
                        Reply
                      </button>
                    </div>
                    {renderOwnActions(comment, busy || postingReply)}
                  </>
                )}

                {replyToId === comment.id && (
                  <form
                    className="form q-gap"
                    onSubmit={(event) => handleReply(event, comment.id)}
                    noValidate
                  >
                    {replyError && <p className="banner banner--error">{replyError}</p>}
                    <div className="field">
                      <label className="field-label" htmlFor={`reply-content-${comment.id}`}>
                        Reply to {comment.authorName}
                      </label>
                      <textarea
                        id={`reply-content-${comment.id}`}
                        className="field-input q-textarea"
                        rows={3}
                        placeholder="Write your reply"
                        value={replyContent}
                        onChange={(event) => setReplyContent(event.target.value)}
                      />
                    </div>
                    <div className="q-actions q-actions--tight">
                      <button className="q-btn q-btn--primary" type="submit" disabled={postingReply}>
                        {postingReply ? 'Posting...' : 'Post Reply'}
                      </button>
                      <button
                        className="q-btn q-btn--plain"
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
                  <ul className="q-replies">
                    {replies.map((reply) => (
                      <li key={reply.id} className="q-card q-reply">
                        {editingId === reply.id ? (
                          renderEditForm(reply, 'Edit reply')
                        ) : (
                          <>
                            <p className="q-meta">
                              By {reply.authorName} · {formatDate(reply.createdAt)}
                              {reply.updatedAt !== reply.createdAt &&
                                ` · Edited ${formatDate(reply.updatedAt)}`}
                            </p>
                            <p className="q-content q-content--tight">{reply.content}</p>
                            {renderOwnActions(reply, deletingId === reply.id)}
                          </>
                        )}
                      </li>
                    ))}
                  </ul>
                )}
              </li>
            )
          })}
        </ul>
      )}

      <div className="q-card q-gap">
        <h3 className="q-heading">Write a comment</h3>
        {postError && <p className="banner banner--error">{postError}</p>}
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
          <button className="q-btn q-btn--primary q-self-start" type="submit" disabled={posting}>
            {posting ? 'Posting...' : 'Post Comment'}
          </button>
        </form>
      </div>
    </section>
  )
}

export default Comments
