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
import './Questions.css'

interface AnswersProps {
  questionId: number
  questionOwnerId: number
  user: UserProfile
}

function formatDate(value: string): string {
  return new Date(value).toLocaleString()
}

/**
 * Answers for one question: list, create form, edit and delete.
 * Only the author of an answer sees its Edit and Delete buttons.
 */
function Answers({ questionId, questionOwnerId, user }: AnswersProps) {
  const [answers, setAnswers] = useState<Answer[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  // Create form
  const [content, setContent] = useState('')
  const [postError, setPostError] = useState('')
  const [posting, setPosting] = useState(false)

  // Edit form
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editContent, setEditContent] = useState('')
  const [editError, setEditError] = useState('')
  const [saving, setSaving] = useState(false)
  const [deletingId, setDeletingId] = useState<number | null>(null)
  const [acceptingId, setAcceptingId] = useState<number | null>(null)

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
    void loadAnswers()
  }, [loadAnswers])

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
    if (changing && !window.confirm('Change the accepted answer to this one?')) return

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
    if (!window.confirm('Remove the accepted answer?')) return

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
    if (!window.confirm('Delete this answer? This cannot be undone.')) return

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

  return (
    <section className="q-gap">
      <h3 className="q-heading">Answers</h3>
      {isQuestionOwner && answers.length > 0 && (
        <p className="q-hint">Choose the answer that best solves your question.</p>
      )}

      {notice && <p className="banner banner--success">{notice}</p>}
      {error && <p className="banner banner--error">{error}</p>}

      {loading ? (
        <p>Loading answers...</p>
      ) : answers.length === 0 ? (
        <p className="q-empty">No answers yet. Write the first one.</p>
      ) : (
        <ul className="q-list">
          {answers.map((answer) => (
            <li
              key={answer.id}
              className={`q-card q-item${answer.accepted ? ' q-answer--accepted' : ''}`}
            >
              {editingId === answer.id ? (
                <form className="form" onSubmit={(event) => handleEdit(event, answer.id)} noValidate>
                  {editError && <p className="banner banner--error">{editError}</p>}
                  <div className="field">
                    <label className="field-label" htmlFor={`answer-edit-${answer.id}`}>
                      Edit answer
                    </label>
                    <textarea
                      id={`answer-edit-${answer.id}`}
                      className="field-input q-textarea"
                      rows={4}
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
              ) : (
                <>
                  {answer.accepted && (
                    <p className="q-badge q-badge--accepted">✓ Accepted Answer</p>
                  )}
                  <p className="q-meta">
                    By {answer.authorName} · {formatDate(answer.createdAt)}
                    {answer.updatedAt !== answer.createdAt &&
                      ` · Edited ${formatDate(answer.updatedAt)}`}
                  </p>
                  <p className="q-content q-content--tight">{answer.content}</p>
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
                  {answer.authorId === user.id && (
                    <div className="q-actions q-actions--tight">
                      <button
                        className="q-btn q-btn--primary"
                        type="button"
                        onClick={() => startEdit(answer)}
                        disabled={deletingId === answer.id || acceptingId === answer.id}
                      >
                        Edit
                      </button>
                      <button
                        className="q-btn q-btn--danger"
                        type="button"
                        onClick={() => handleDelete(answer.id)}
                        disabled={deletingId === answer.id || acceptingId === answer.id}
                      >
                        {deletingId === answer.id ? 'Deleting...' : 'Delete'}
                      </button>
                    </div>
                  )}
                  {isQuestionOwner && !answer.accepted && (
                    <div className="q-actions q-actions--tight">
                      <button
                        className="q-btn q-btn--accept"
                        type="button"
                        onClick={() => handleAccept(answer.id)}
                        disabled={acceptingId !== null || deletingId !== null}
                      >
                        {acceptingId === answer.id
                          ? 'Saving...'
                          : acceptedAnswer
                            ? 'Change Accepted Answer'
                            : 'Mark as Accepted'}
                      </button>
                    </div>
                  )}
                  {isQuestionOwner && answer.accepted && (
                    <div className="q-actions q-actions--tight">
                      <button
                        className="q-btn q-btn--plain"
                        type="button"
                        onClick={() => handleUnaccept(answer.id)}
                        disabled={acceptingId !== null || deletingId !== null}
                      >
                        {acceptingId === answer.id ? 'Saving...' : 'Remove Accepted Answer'}
                      </button>
                    </div>
                  )}
                </>
              )}
            </li>
          ))}
        </ul>
      )}

      <div className="q-card q-gap">
        <h3 className="q-heading">Your answer</h3>
        {postError && <p className="banner banner--error">{postError}</p>}
        <form className="form" onSubmit={handleCreate} noValidate>
          <div className="field">
            <label className="field-label" htmlFor="answer-content">
              Answer
            </label>
            <textarea
              id="answer-content"
              className="field-input q-textarea"
              rows={4}
              placeholder="Write your answer"
              value={content}
              onChange={(event) => setContent(event.target.value)}
            />
          </div>
          <button className="q-btn q-btn--primary q-self-start" type="submit" disabled={posting}>
            {posting ? 'Posting...' : 'Post answer'}
          </button>
        </form>
      </div>
    </section>
  )
}

export default Answers
