import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage } from '../services/auth'
import type { UserProfile } from '../services/auth'
import {
  acceptAnswer,
  createAnswer,
  deleteAnswer,
  listAnswers,
  unacceptAnswer,
  updateAnswer,
} from '../services/answers'
import type { Answer } from '../services/answers'
import type { VoteSummary } from '../services/votes'
import VoteButtons from './VoteButtons'
import ConfirmDialog from '../components/ConfirmDialog'
import Icon from '../components/Icon'
import CodeTextarea from '../components/CodeTextarea'
import ContentWithCode from '../components/ContentWithCode'
import { formatDate, initials } from '../utils/format'
import { useAutoDismissMessage } from '../utils/useAutoDismissMessage'
import './Questions.css'

interface AnswersProps {
  questionId: number
  questionOwnerId: number
  user: UserProfile
  focusAnswerId?: number | null
}

type ConfirmAction = { kind: 'accept' | 'unaccept' | 'delete'; answerId: number }

/**
 * Answers for one question: list, create form, edit and delete.
 * Only the author of an answer sees its Edit and Delete buttons.
 */
function Answers({ questionId, questionOwnerId, user, focusAnswerId = null }: AnswersProps) {
  const [answers, setAnswers] = useState<Answer[]>([])
  const [highlightedId, setHighlightedId] = useState<number | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError, errorLeaving] = useAutoDismissMessage()
  const [notice, setNotice, noticeLeaving] = useAutoDismissMessage()

  // Create form
  const [content, setContent] = useState('')
  const [postError, setPostError, postErrorLeaving] = useAutoDismissMessage()
  const [posting, setPosting] = useState(false)

  // Edit form
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editContent, setEditContent] = useState('')
  const [editError, setEditError, editErrorLeaving] = useAutoDismissMessage()
  const [saving, setSaving] = useState(false)
  const [deletingId, setDeletingId] = useState<number | null>(null)
  const [acceptingId, setAcceptingId] = useState<number | null>(null)
  const [confirm, setConfirm] = useState<ConfirmAction | null>(null)

  const isQuestionOwner = user.id === questionOwnerId
  const acceptedAnswer = answers.find((answer) => answer.accepted) ?? null

  const loadAnswers = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      setAnswers(await listAnswers(questionId))
    } catch (err) {
      setError(getErrorMessage(err, 'Could not load answers.'))
    } finally {
      setLoading(false)
    }
  }, [questionId])

  useEffect(() => {
    setContent('')
    setPostError('')
    setNotice('')
    setEditingId(null)
    setEditError('')
    setAcceptingId(null)
    setConfirm(null)
    setHighlightedId(null)
    void loadAnswers()
  }, [loadAnswers])

  // Scroll to the answer from a notification and flash it briefly.
  useEffect(() => {
    if (focusAnswerId === null || answers.length === 0) return
    const target = document.getElementById(`answer-${focusAnswerId}`)
    if (!target) return
    target.scrollIntoView({ behavior: 'smooth', block: 'center' })
    setHighlightedId(focusAnswerId)
    const timer = window.setTimeout(() => setHighlightedId(null), 3000)
    return () => window.clearTimeout(timer)
  }, [focusAnswerId, answers.length])

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setPostError('')
    setNotice('')

    if (!content.trim()) {
      setPostError('Answer content is required.')
      return
    }

    setPosting(true)
    try {
      await createAnswer(questionId, content.trim())
      setContent('')
      setNotice('Answer posted.')
      await loadAnswers()
    } catch (err) {
      setPostError(getErrorMessage(err, 'Could not post the answer.'))
    } finally {
      setPosting(false)
    }
  }

  function startEdit(answer: Answer) {
    setEditingId(answer.id)
    setEditContent(answer.content)
    setEditError('')
    setNotice('')
  }

  async function handleEdit(event: FormEvent<HTMLFormElement>, answerId: number) {
    event.preventDefault()
    setEditError('')

    if (!editContent.trim()) {
      setEditError('Answer content is required.')
      return
    }

    setSaving(true)
    try {
      await updateAnswer(answerId, editContent.trim())
      setEditingId(null)
      setNotice('Answer updated.')
      await loadAnswers()
    } catch (err) {
      setEditError(getErrorMessage(err, 'Could not update the answer.'))
    } finally {
      setSaving(false)
    }
  }

  async function handleAccept(answerId: number) {
    const changing = acceptedAnswer !== null

    setAcceptingId(answerId)
    setError('')
    setNotice('')
    try {
      await acceptAnswer(questionId, answerId)
      setNotice(changing ? 'Accepted answer changed.' : 'Answer marked as accepted.')
      await loadAnswers()
    } catch (err) {
      setError(getErrorMessage(err, 'Could not accept the answer.'))
    } finally {
      setAcceptingId(null)
    }
  }

  async function handleUnaccept(answerId: number) {
    setAcceptingId(answerId)
    setError('')
    setNotice('')
    try {
      await unacceptAnswer(questionId, answerId)
      setNotice('Accepted answer removed.')
      await loadAnswers()
    } catch (err) {
      setError(getErrorMessage(err, 'Could not remove the accepted answer.'))
    } finally {
      setAcceptingId(null)
    }
  }

  function handleVoteUpdated(answerId: number, summary: VoteSummary) {
    setAnswers((prev) =>
      prev.map((answer) => (answer.id === answerId ? { ...answer, ...summary } : answer)),
    )
  }

  async function handleDelete(answerId: number) {
    setDeletingId(answerId)
    setError('')
    setNotice('')
    try {
      await deleteAnswer(answerId)
      if (editingId === answerId) setEditingId(null)
      setNotice('Answer deleted.')
      await loadAnswers()
    } catch (err) {
      setError(getErrorMessage(err, 'Could not delete the answer.'))
    } finally {
      setDeletingId(null)
    }
  }

  function handleConfirm() {
    if (!confirm) return
    const { kind, answerId } = confirm
    setConfirm(null)
    if (kind === 'delete') void handleDelete(answerId)
    else if (kind === 'accept') void handleAccept(answerId)
    else void handleUnaccept(answerId)
  }

  const confirmContent = (() => {
    if (!confirm) return { title: '', message: '', label: '' }
    if (confirm.kind === 'delete') {
      return {
        title: 'Delete this answer?',
        message: 'This action cannot be undone. The answer will be removed from the question.',
        label: 'Delete answer',
      }
    }
    if (confirm.kind === 'unaccept') {
      return {
        title: 'Remove the accepted answer?',
        message: 'This answer will no longer be marked as the accepted solution.',
        label: 'Remove accepted answer',
      }
    }
    return acceptedAnswer
      ? {
          title: 'Change the accepted answer?',
          message: 'The current accepted answer will be replaced by this answer.',
          label: 'Change accepted answer',
        }
      : {
          title: 'Mark this answer as accepted?',
          message: 'This answer will show the Accepted Answer badge for everyone.',
          label: 'Mark as accepted',
        }
  })()

  const confirmBusy =
    confirm?.kind === 'delete'
      ? deletingId === confirm.answerId
      : acceptingId === confirm?.answerId

  return (
    <section className="q-section q-section--answers">
      <div className="q-section__head">
        <h3 className="q-section__title">Answers</h3>
        {!loading && <span className="q-count">{answers.length}</span>}
      </div>

      {isQuestionOwner && answers.length > 0 && (
        <p className="q-hint">Choose the answer that best solves your question.</p>
      )}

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
          Loading answers...
        </div>
      ) : answers.length === 0 ? (
        <div className="empty-state">
          <span className="empty-state__icon">
            <Icon name="message" size={19} />
          </span>
          <p className="empty-state__title">No answers yet</p>
          <p className="empty-state__text">Write the first answer to help solve this question.</p>
        </div>
      ) : (
        <ul className="ans-list">
          {answers.map((answer) => (
            <li
              key={answer.id}
              id={`answer-${answer.id}`}
              className={`ans-item${answer.accepted ? ' ans-item--accepted' : ''}${
                highlightedId === answer.id ? ' q-target' : ''
              }`}
            >
              {editingId === answer.id ? (
                <form className="form" onSubmit={(event) => handleEdit(event, answer.id)} noValidate>
                  {editError && (
                    <p
                      className={`banner banner--error${editErrorLeaving ? ' banner--dismissing' : ''}`}
                      role="alert"
                    >
                      <Icon name="alert" size={16} />
                      <span>{editError}</span>
                    </p>
                  )}
                  <div className="field">
                    <label className="field-label" htmlFor={`answer-edit-${answer.id}`}>
                      Edit answer
                    </label>
                    <CodeTextarea
                      id={`answer-edit-${answer.id}`}
                      className="field-input q-textarea"
                      rows={4}
                      value={editContent}
                      onChange={(event) => setEditContent(event.target.value)}
                    />
                  </div>
                  <div className="q-actions">
                    <button className="btn btn--primary btn--sm" type="submit" disabled={saving}>
                      {saving ? 'Saving...' : 'Save changes'}
                    </button>
                    <button
                      className="btn btn--secondary btn--sm"
                      type="button"
                      disabled={saving}
                      onClick={() => setEditingId(null)}
                    >
                      Cancel
                    </button>
                  </div>
                </form>
              ) : (
                <>
                  <div className="ans-head">
                    <div className="q-author">
                      <span className="avatar avatar--sm" aria-hidden="true">
                        {initials(answer.authorName)}
                      </span>
                      <span className="q-author__text">
                        <span className="q-author__name">{answer.authorName}</span>
                        <span className="q-author__meta">
                          {formatDate(answer.createdAt)}
                          {answer.updatedAt !== answer.createdAt &&
                            ` · Edited ${formatDate(answer.updatedAt)}`}
                        </span>
                      </span>
                    </div>
                    {answer.accepted && (
                      <span className="badge badge--accepted">
                        <Icon name="check-circle" size={13} />
                        Accepted Answer
                      </span>
                    )}
                  </div>

                  <ContentWithCode content={answer.content} className="ans-body" />

                  <div className="ans-foot">
                    <VoteButtons
                      target="answer"
                      targetId={answer.id}
                      upvotes={answer.upvotes}
                      downvotes={answer.downvotes}
                      userVote={answer.userVote}
                      disabled={answer.authorId === user.id}
                      disabledText="You cannot vote on your own answer."
                      onUpdated={(summary) => handleVoteUpdated(answer.id, summary)}
                    />

                    <div className="ans-actions">
                      {isQuestionOwner && !answer.accepted && (
                        <button
                          className="btn btn--accept btn--sm"
                          type="button"
                          onClick={() => setConfirm({ kind: 'accept', answerId: answer.id })}
                          disabled={acceptingId !== null || deletingId !== null}
                        >
                          <Icon name="check" size={15} />
                          {acceptingId === answer.id
                            ? 'Saving...'
                            : acceptedAnswer
                              ? 'Change Accepted Answer'
                              : 'Mark as Accepted'}
                        </button>
                      )}
                      {isQuestionOwner && answer.accepted && (
                        <button
                          className="btn btn--ghost btn--sm"
                          type="button"
                          onClick={() => setConfirm({ kind: 'unaccept', answerId: answer.id })}
                          disabled={acceptingId !== null || deletingId !== null}
                        >
                          <Icon name="close" size={15} />
                          {acceptingId === answer.id ? 'Saving...' : 'Remove Accepted Answer'}
                        </button>
                      )}
                      {answer.authorId === user.id && (
                        <>
                          <button
                            className="btn btn--secondary btn--sm"
                            type="button"
                            onClick={() => startEdit(answer)}
                            disabled={deletingId === answer.id || acceptingId === answer.id}
                          >
                            <Icon name="pencil" size={14} />
                            Edit
                          </button>
                          <button
                            className="btn btn--danger btn--sm"
                            type="button"
                            onClick={() => setConfirm({ kind: 'delete', answerId: answer.id })}
                            disabled={deletingId === answer.id || acceptingId === answer.id}
                          >
                            <Icon name="trash" size={14} />
                            {deletingId === answer.id ? 'Deleting...' : 'Delete'}
                          </button>
                        </>
                      )}
                    </div>
                  </div>
                </>
              )}
            </li>
          ))}
        </ul>
      )}

      <div className="composer">
        <h3 className="composer__title">Your answer</h3>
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
            <label className="field-label" htmlFor="answer-content">
              Answer
            </label>
            <CodeTextarea
              id="answer-content"
              className="field-input q-textarea"
              rows={4}
              placeholder="Write your answer"
              value={content}
              onChange={(event) => setContent(event.target.value)}
            />
          </div>
          <button className="btn btn--accent btn--sm q-self-start" type="submit" disabled={posting}>
            <Icon name="send" size={15} />
            {posting ? 'Posting...' : 'Post answer'}
          </button>
        </form>
      </div>

      <ConfirmDialog
        open={confirm !== null}
        title={confirmContent.title}
        message={confirmContent.message}
        confirmLabel={confirmBusy ? 'Saving...' : confirmContent.label}
        busy={confirmBusy}
        onConfirm={handleConfirm}
        onCancel={() => setConfirm(null)}
      />
    </section>
  )
}

export default Answers
