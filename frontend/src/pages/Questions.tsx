import { useCallback, useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage } from '../services/auth'
import type { UserProfile } from '../services/auth'
import {
  createQuestion,
  deleteQuestion,
  followQuestion,
  getQuestion,
  listFollowedQuestions,
  listQuestions,
  unfollowQuestion,
  updateQuestion,
} from '../services/questions'
import type { Question, QuestionSort } from '../services/questions'
import type { VoteSummary } from '../services/votes'
import Answers from './Answers'
import VoteButtons from './VoteButtons'
import Comments from './Comments'
import './Questions.css'
import './Auth.css'

interface QuestionsProps {
  user: UserProfile
  onLogout: () => void
}

const PREVIEW_LENGTH = 160

function preview(text: string): string {
  const flat = text.replace(/\s+/g, ' ').trim()
  return flat.length > PREVIEW_LENGTH ? `${flat.slice(0, PREVIEW_LENGTH)}...` : flat
}

function formatDate(value: string): string {
  return new Date(value).toLocaleString()
}

/**
 * Questions screen: list, create form, details, edit and delete.
 * No router: the selected question lives in component state.
 */
function Questions({ user, onLogout }: QuestionsProps) {
  const [questions, setQuestions] = useState<Question[]>([])
  const [listLoading, setListLoading] = useState(true)
  const [listError, setListError] = useState('')
  const [view, setView] = useState<'all' | 'following'>('all')
  const [followBusy, setFollowBusy] = useState(false)
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [sort, setSort] = useState<QuestionSort>('newest')

  // Create form
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [createError, setCreateError] = useState('')
  const [createSuccess, setCreateSuccess] = useState('')
  const [creating, setCreating] = useState(false)

  // Details
  const [selected, setSelected] = useState<Question | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError] = useState('')

  // Edit form
  const [editing, setEditing] = useState(false)
  const [editTitle, setEditTitle] = useState('')
  const [editContent, setEditContent] = useState('')
  const [editError, setEditError] = useState('')
  const [saving, setSaving] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [detailNotice, setDetailNotice] = useState('')

  const loadQuestions = useCallback(async () => {
    setListLoading(true)
    setListError('')
    try {
      setQuestions(await listQuestions(search, sort))
    } catch (err) {
      setListError(getErrorMessage(err, 'Could not load questions.'))
    } finally {
      setListLoading(false)
    }
  }, [search, sort])

  const loadFollowed = useCallback(async () => {
    setListLoading(true)
    setListError('')
    try {
      setQuestions(await listFollowedQuestions())
    } catch (err) {
      setListError(getErrorMessage(err, 'Could not load followed questions.'))
    } finally {
      setListLoading(false)
    }
  }, [])

  useEffect(() => {
    if (view === 'all') void loadQuestions()
    else void loadFollowed()
  }, [view, loadQuestions, loadFollowed])

  async function reloadCurrentList() {
    if (view === 'all') await loadQuestions()
    else await loadFollowed()
  }

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setCreateError('')
    setCreateSuccess('')

    if (!title.trim() || !content.trim()) {
      setCreateError('Title and content are required.')
      return
    }

    setCreating(true)
    try {
      await createQuestion({ title: title.trim(), content: content.trim() })
      setTitle('')
      setContent('')
      setCreateSuccess('Question posted.')
      if (view === 'all') await loadQuestions()
    } catch (err) {
      setCreateError(getErrorMessage(err, 'Could not create the question.'))
    } finally {
      setCreating(false)
    }
  }

  async function openQuestion(id: number) {
    setDetailLoading(true)
    setDetailError('')
    setDetailNotice('')
    setEditing(false)
    setSelected(null)
    try {
      setSelected(await getQuestion(id))
    } catch (err) {
      setDetailError(getErrorMessage(err, 'Could not load the question.'))
    } finally {
      setDetailLoading(false)
    }
  }

  function closeQuestion() {
    setSelected(null)
    setDetailError('')
    setDetailNotice('')
    setEditing(false)
    setEditError('')
  }

  function startEdit(question: Question) {
    setEditTitle(question.title)
    setEditContent(question.content)
    setEditError('')
    setDetailNotice('')
    setEditing(true)
  }

  async function handleEdit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!selected) return
    setEditError('')

    if (!editTitle.trim() || !editContent.trim()) {
      setEditError('Title and content are required.')
      return
    }

    setSaving(true)
    try {
      const updated = await updateQuestion(selected.id, {
        title: editTitle.trim(),
        content: editContent.trim(),
      })
      setSelected(updated)
      setEditing(false)
      setDetailNotice('Question updated.')
      void reloadCurrentList()
    } catch (err) {
      setEditError(getErrorMessage(err, 'Could not update the question.'))
    } finally {
      setSaving(false)
    }
  }

  async function handleDelete(question: Question) {
    if (!window.confirm('Delete this question? This cannot be undone.')) return

    setDeleting(true)
    setDetailError('')
    try {
      await deleteQuestion(question.id)
      closeQuestion()
      await reloadCurrentList()
    } catch (err) {
      setDetailError(getErrorMessage(err, 'Could not delete the question.'))
    } finally {
      setDeleting(false)
    }
  }

  async function handleToggleFollow() {
    if (!selected) return
    setFollowBusy(true)
    setDetailError('')
    setDetailNotice('')
    try {
      const result = selected.following
        ? await unfollowQuestion(selected.id)
        : await followQuestion(selected.id)
      setSelected((prev) => (prev ? { ...prev, following: result.following } : prev))
      setQuestions((prev) =>
        prev.map((question) =>
          question.id === selected.id
            ? { ...question, following: result.following }
            : question,
        ),
      )
      setDetailNotice(result.following ? 'Question followed.' : 'Question unfollowed.')
      if (view === 'following' && !result.following) {
        await loadFollowed()
      }
    } catch (err) {
      setDetailError(getErrorMessage(err, 'Could not change the follow state.'))
    } finally {
      setFollowBusy(false)
    }
  }

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSearch(searchInput.trim())
  }

  function clearSearch() {
    setSearchInput('')
    setSearch('')
  }

  function handleQuestionVoteUpdated(summary: VoteSummary) {
    setSelected((prev) => (prev ? { ...prev, ...summary } : prev))
    setQuestions((prev) =>
      prev.map((question) =>
        question.id === selected?.id ? { ...question, ...summary } : question,
      ),
    )
  }

  const isOwner = selected !== null && selected.authorId === user.id

  return (
    <div className="q-page">
      <header className="q-header">
        <div>
          <h1 className="q-brand">Knowledge Circle</h1>
          <p className="q-subtitle">Collaborative Knowledge Sharing Platform</p>
        </div>
        <div className="q-header-user">
          <span className="q-username">{user.name}</span>
          <button className="q-btn q-btn--plain" type="button" onClick={onLogout}>
            Logout
          </button>
        </div>
      </header>

      <main className="q-main">
        {selected ? (
          <section className="q-card">
            <button className="q-btn q-btn--plain" type="button" onClick={closeQuestion}>
              Back to questions
            </button>

            {detailNotice && <p className="banner banner--success q-gap">{detailNotice}</p>}
            {detailError && <p className="banner banner--error q-gap">{detailError}</p>}

            {editing ? (
              <form className="form q-gap" onSubmit={handleEdit} noValidate>
                <h2 className="q-heading">Edit question</h2>
                {editError && <p className="banner banner--error">{editError}</p>}
                <div className="field">
                  <label className="field-label" htmlFor="edit-title">
                    Title
                  </label>
                  <input
                    id="edit-title"
                    className="field-input"
                    value={editTitle}
                    onChange={(event) => setEditTitle(event.target.value)}
                  />
                </div>
                <div className="field">
                  <label className="field-label" htmlFor="edit-content">
                    Content
                  </label>
                  <textarea
                    id="edit-content"
                    className="field-input q-textarea"
                    rows={6}
                    value={editContent}
                    onChange={(event) => setEditContent(event.target.value)}
                  />
                </div>
                <div className="q-actions">
                  <button className="q-btn q-btn--primary" type="submit" disabled={saving}>
                    {saving ? 'Saving...' : 'Save changes'}
                  </button>
                  <button
                    className="q-btn q-btn--plain"
                    type="button"
                    disabled={saving}
                    onClick={() => setEditing(false)}
                  >
                    Cancel
                  </button>
                </div>
              </form>
            ) : (
              <>
                <h2 className="q-heading q-gap">{selected.title}</h2>
                <p className="q-meta">
                  By {selected.authorName} · {formatDate(selected.createdAt)}
                  {selected.updatedAt !== selected.createdAt &&
                    ` · Edited ${formatDate(selected.updatedAt)}`}
                </p>
                <p className="q-content">{selected.content}</p>

                <VoteButtons
                  target="question"
                  targetId={selected.id}
                  upvotes={selected.upvotes}
                  downvotes={selected.downvotes}
                  userVote={selected.userVote}
                  disabled={isOwner}
                  disabledText="You cannot vote on your own question."
                  onUpdated={handleQuestionVoteUpdated}
                />

                <div className="q-actions q-actions--tight">
                  <button
                    className={`q-btn ${selected.following ? 'q-btn--plain' : 'q-btn--primary'}`}
                    type="button"
                    onClick={handleToggleFollow}
                    disabled={followBusy}
                  >
                    {followBusy ? 'Saving...' : selected.following ? 'Unfollow' : 'Follow'}
                  </button>
                </div>

                {isOwner && (
                  <div className="q-actions q-gap">
                    <button
                      className="q-btn q-btn--primary"
                      type="button"
                      onClick={() => startEdit(selected)}
                      disabled={deleting}
                    >
                      Edit
                    </button>
                    <button
                      className="q-btn q-btn--danger"
                      type="button"
                      onClick={() => handleDelete(selected)}
                      disabled={deleting}
                    >
                      {deleting ? 'Deleting...' : 'Delete'}
                    </button>
                  </div>
                )}

                <Answers questionId={selected.id} questionOwnerId={selected.authorId} user={user} />
                <Comments questionId={selected.id} user={user} />
              </>
            )}
          </section>
        ) : detailLoading ? (
          <p>Loading question...</p>
        ) : (
          <>
            {detailError && <p className="banner banner--error q-gap">{detailError}</p>}

            <section className="q-card q-gap">
              <h2 className="q-heading">Ask a question</h2>
              {createError && <p className="banner banner--error">{createError}</p>}
              {createSuccess && <p className="banner banner--success">{createSuccess}</p>}
              <form className="form" onSubmit={handleCreate} noValidate>
                <div className="field">
                  <label className="field-label" htmlFor="question-title">
                    Title
                  </label>
                  <input
                    id="question-title"
                    className="field-input"
                    placeholder="What do you want to know?"
                    value={title}
                    onChange={(event) => setTitle(event.target.value)}
                  />
                </div>
                <div className="field">
                  <label className="field-label" htmlFor="question-content">
                    Content
                  </label>
                  <textarea
                    id="question-content"
                    className="field-input q-textarea"
                    rows={4}
                    placeholder="Add the details of your question"
                    value={content}
                    onChange={(event) => setContent(event.target.value)}
                  />
                </div>
                <button className="q-btn q-btn--primary q-self-start" type="submit" disabled={creating}>
                  {creating ? 'Posting...' : 'Post question'}
                </button>
              </form>
            </section>

            <section className="q-gap">
              <h2 className="q-heading">Questions</h2>
              {view === 'all' && (
                <form className="q-search" onSubmit={handleSearch}>
                  <input
                    className="field-input q-search-input"
                    aria-label="Search questions"
                    placeholder="Search by title or content"
                    value={searchInput}
                    onChange={(event) => setSearchInput(event.target.value)}
                  />
                  <select
                    className="field-input q-search-sort"
                    aria-label="Sort questions"
                    value={sort}
                    onChange={(event) => setSort(event.target.value as QuestionSort)}
                  >
                    <option value="newest">Newest first</option>
                    <option value="oldest">Oldest first</option>
                  </select>
                  <button className="q-btn q-btn--primary" type="submit">
                    Search
                  </button>
                  {search !== '' && (
                    <button className="q-btn q-btn--plain" type="button" onClick={clearSearch}>
                      Clear
                    </button>
                  )}
                </form>
              )}
              <div className="q-tabs">
                <button
                  className={`q-btn ${view === 'all' ? 'q-btn--primary' : 'q-btn--plain'}`}
                  type="button"
                  onClick={() => setView('all')}
                >
                  All Questions
                </button>
                <button
                  className={`q-btn ${view === 'following' ? 'q-btn--primary' : 'q-btn--plain'}`}
                  type="button"
                  onClick={() => setView('following')}
                >
                  Followed Questions
                </button>
              </div>
              {listLoading && <p>Loading questions...</p>}
              {listError && <p className="banner banner--error">{listError}</p>}
              {!listLoading && !listError && questions.length === 0 && (
                <p className="q-empty">
                  {view === 'following'
                    ? 'You do not follow any questions yet.'
                    : search !== ''
                      ? 'No questions match your search.'
                      : 'No questions yet. Ask the first one.'}
                </p>
              )}
              <ul className="q-list">
                {questions.map((question) => (
                  <li key={question.id} className="q-card q-item">
                    <button
                      className="q-item-title"
                      type="button"
                      onClick={() => openQuestion(question.id)}
                    >
                      {question.title}
                    </button>
                    <p className="q-preview">{preview(question.content)}</p>
                    <p className="q-meta">
                      By {question.authorName} · {formatDate(question.createdAt)} · ▲{' '}
                      {question.upvotes} · ▼ {question.downvotes}
                    </p>
                  </li>
                ))}
              </ul>
            </section>
          </>
        )}
      </main>
    </div>
  )
}

export default Questions
