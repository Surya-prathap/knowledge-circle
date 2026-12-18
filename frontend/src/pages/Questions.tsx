import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { getErrorMessage } from '../services/auth'
import type { UserProfile } from '../services/auth'
import {
  createQuestion,
  deleteQuestion,
  followQuestion,
  getQuestion,
  getRelatedQuestions,
  listFollowedQuestions,
  listQuestions,
  searchQuestions,
  unfollowQuestion,
  updateQuestion,
} from '../services/questions'
import type { Question, QuestionSort } from '../services/questions'
import type { VoteSummary } from '../services/votes'
import Answers from './Answers'
import VoteButtons from './VoteButtons'
import Comments from './Comments'
import AppHeader from '../components/AppHeader'
import ConfirmDialog from '../components/ConfirmDialog'
import Icon from '../components/Icon'
import AttachmentField from '../components/AttachmentField'
import AttachmentView from '../components/AttachmentView'
import CodeTextarea from '../components/CodeTextarea'
import ContentWithCode from '../components/ContentWithCode'
import { deleteAttachment, uploadAttachments } from '../services/attachments'
import type { DraftAttachment } from '../utils/attachments'
import { formatFileSize, releaseDrafts } from '../utils/attachments'
import { formatDate, formatShortDate, initials } from '../utils/format'
import { useAutoDismissMessage } from '../utils/useAutoDismissMessage'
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

/**
 * Questions screen: list, create form, details, edit and delete.
 * No router: the selected question lives in component state.
 */
function Questions({ user, onLogout }: QuestionsProps) {
  const [questions, setQuestions] = useState<Question[]>([])
  const [listLoading, setListLoading] = useState(true)
  const [listReady, setListReady] = useState(false)
  const [listError, setListError] = useState('')
  const [view, setView] = useState<'all' | 'following'>('all')
  const [followBusy, setFollowBusy] = useState(false)
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [searchRelated, setSearchRelated] = useState<Record<number, Question[]>>({})
  const [sort, setSort] = useState<QuestionSort>('newest')

  // Create form
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [createError, setCreateError, createErrorLeaving] = useAutoDismissMessage()
  const [createSuccess, setCreateSuccess, createSuccessLeaving] = useAutoDismissMessage()
  const [creating, setCreating] = useState(false)
  const [createAttachments, setCreateAttachments] = useState<DraftAttachment[]>([])
  const [createProgress, setCreateProgress] = useState<number | null>(null)

  // Details
  const [selected, setSelected] = useState<Question | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError, detailErrorLeaving] = useAutoDismissMessage()
  const [relatedQuestions, setRelatedQuestions] = useState<Question[]>([])
  const [relatedLoading, setRelatedLoading] = useState(false)
  const [relatedError, setRelatedError] = useState('')

  // Edit form
  const [editing, setEditing] = useState(false)
  const [editTitle, setEditTitle] = useState('')
  const [editContent, setEditContent] = useState('')
  const [editError, setEditError, editErrorLeaving] = useAutoDismissMessage()
  const [saving, setSaving] = useState(false)
  const [editAttachments, setEditAttachments] = useState<DraftAttachment[]>([])
  const [editProgress, setEditProgress] = useState<number | null>(null)
  const [removingAttachment, setRemovingAttachment] = useState<number | null>(null)
  const [deleting, setDeleting] = useState(false)
  const [detailNotice, setDetailNotice, detailNoticeLeaving] = useAutoDismissMessage()
  const [confirmDelete, setConfirmDelete] = useState(false)

  // Ignores older responses when the search text, sort or tab changes quickly.
  const listRequestId = useRef(0)

  const loadQuestions = useCallback(async () => {
    const requestId = ++listRequestId.current
    setListLoading(true)
    setListError('')
    try {
      if (search) {
        const results = await searchQuestions(search, sort)
        if (requestId !== listRequestId.current) return
        setQuestions(results.map((result) => result.question))
        setSearchRelated(
          Object.fromEntries(
            results.map((result) => [result.question.id, result.related.slice(0, 3)]),
          ),
        )
      } else {
        const loaded = await listQuestions(undefined, sort)
        if (requestId !== listRequestId.current) return
        setQuestions(loaded)
        setSearchRelated({})
      }
    } catch (err) {
      if (requestId !== listRequestId.current) return
      setListError(getErrorMessage(err, search ? 'Could not search questions.' : 'Could not load questions.'))
    } finally {
      if (requestId === listRequestId.current) {
        setListLoading(false)
        setListReady(true)
      }
    }
  }, [search, sort])

  const loadFollowed = useCallback(async () => {
    const requestId = ++listRequestId.current
    setListLoading(true)
    setListError('')
    try {
      const loaded = await listFollowedQuestions()
      if (requestId !== listRequestId.current) return
      setQuestions(loaded)
      setSearchRelated({})
    } catch (err) {
      if (requestId !== listRequestId.current) return
      setListError(getErrorMessage(err, 'Could not load followed questions.'))
    } finally {
      if (requestId === listRequestId.current) {
        setListLoading(false)
        setListReady(true)
      }
    }
  }, [])

  useEffect(() => {
    if (view === 'all') void loadQuestions()
    else void loadFollowed()
  }, [view, loadQuestions, loadFollowed])

  // Live search: wait until typing stops before running the search.
  // The cleanup cancels the timer on tab change, unmount or a new keystroke.
  useEffect(() => {
    if (view !== 'all') return
    const nextSearch = searchInput.trim()
    if (nextSearch === search) return
    const timer = window.setTimeout(() => setSearch(nextSearch), 350)
    return () => window.clearTimeout(timer)
  }, [searchInput, search, view])

  useEffect(() => {
    const questionId = selected?.id
    if (questionId === undefined) {
      setRelatedQuestions([])
      setRelatedError('')
      setRelatedLoading(false)
      return
    }

    let active = true
    setRelatedQuestions([])
    setRelatedError('')
    setRelatedLoading(true)
    getRelatedQuestions(questionId, 5)
      .then((items) => {
        if (active) setRelatedQuestions(items.slice(0, 5))
      })
      .catch((err: unknown) => {
        if (active) setRelatedError(getErrorMessage(err, 'Could not load related questions.'))
      })
      .finally(() => {
        if (active) setRelatedLoading(false)
      })

    return () => {
      active = false
    }
  }, [selected?.id])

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
      const created = await createQuestion({ title: title.trim(), content: content.trim() })

      let attachmentNote = ''
      if (createAttachments.length > 0) {
        setCreateProgress(0)
        try {
          const saved = await uploadAttachments(
            created.id,
            createAttachments.map((item) => item.file),
            (percent) => setCreateProgress(percent),
          )
          attachmentNote = ` with ${saved.length} attachment${saved.length === 1 ? '' : 's'}`
        } catch (uploadError) {
          const message = getErrorMessage(uploadError, 'Could not upload the attachments.')
          setTitle('')
          setContent('')
          releaseDrafts(createAttachments)
          setCreateAttachments([])
          setCreateError(`The question was posted, but the attachments were not uploaded. ${message}`)
          if (view === 'all') await loadQuestions()
          return
        }
      }

      setTitle('')
      setContent('')
      releaseDrafts(createAttachments)
      setCreateAttachments([])
      setCreateSuccess(`Question posted${attachmentNote}.`)
      if (view === 'all') await loadQuestions()
    } catch (err) {
      setCreateError(getErrorMessage(err, 'Could not create the question.'))
    } finally {
      setCreating(false)
      setCreateProgress(null)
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

  function clearEditAttachments() {
    releaseDrafts(editAttachments)
    setEditAttachments([])
    setEditProgress(null)
    setRemovingAttachment(null)
  }

  function closeQuestion() {
    setSelected(null)
    setDetailError('')
    setDetailNotice('')
    setEditing(false)
    setEditError('')
    setConfirmDelete(false)
    clearEditAttachments()
  }

  function startEdit(question: Question) {
    setEditTitle(question.title)
    setEditContent(question.content)
    setEditError('')
    setDetailNotice('')
    clearEditAttachments()
    setEditing(true)
  }

  function cancelEdit() {
    clearEditAttachments()
    setEditError('')
    setEditing(false)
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
      let updated = await updateQuestion(selected.id, {
        title: editTitle.trim(),
        content: editContent.trim(),
      })

      if (editAttachments.length > 0) {
        setEditProgress(0)
        await uploadAttachments(
          selected.id,
          editAttachments.map((item) => item.file),
          (percent) => setEditProgress(percent),
        )
        updated = await getQuestion(selected.id)
      }

      setSelected(updated)
      releaseDrafts(editAttachments)
      setEditAttachments([])
      setEditing(false)
      setDetailNotice('Question updated.')
      void reloadCurrentList()
    } catch (err) {
      setEditError(getErrorMessage(err, 'Could not update the question.'))
      // The text changes may have been saved before the upload failed. Refresh the question.
      try {
        setSelected(await getQuestion(selected.id))
      } catch {
        // Keep the current view when the refresh fails.
      }
    } finally {
      setSaving(false)
      setEditProgress(null)
    }
  }

  async function handleRemoveExistingAttachment(attachmentId: number) {
    if (!selected) return
    setRemovingAttachment(attachmentId)
    setEditError('')
    setDetailNotice('')
    try {
      await deleteAttachment(selected.id, attachmentId)
      setSelected((prev) =>
        prev
          ? {
              ...prev,
              attachments: prev.attachments.filter((attachment) => attachment.id !== attachmentId),
            }
          : prev,
      )
      setDetailNotice('Attachment removed.')
      void reloadCurrentList()
    } catch (err) {
      setEditError(getErrorMessage(err, 'Could not remove the attachment.'))
    } finally {
      setRemovingAttachment(null)
    }
  }

  async function handleDelete(question: Question) {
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

  function clearSearch() {
    setSearchInput('')
    if (search !== '') setSearch('')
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
      <AppHeader user={user} onLogout={onLogout} />

      <main className={`q-main${selected || detailLoading ? '' : ' q-main--home'}`}>
        {selected ? (
          <div className="q-detail">
            <button className="q-back" type="button" onClick={closeQuestion}>
              <Icon name="arrow-left" size={17} />
              Back to questions
            </button>

            {detailNotice && (
              <p
                className={`banner banner--success q-gap${detailNoticeLeaving ? ' banner--dismissing' : ''}`}
                role="status"
              >
                <Icon name="check-circle" size={16} />
                <span>{detailNotice}</span>
              </p>
            )}
            {detailError && (
              <p
                className={`banner banner--error q-gap${detailErrorLeaving ? ' banner--dismissing' : ''}`}
                role="alert"
              >
                <Icon name="alert" size={16} />
                <span>{detailError}</span>
              </p>
            )}

            {editing ? (
              <section className="q-panel q-gap">
                <h2 className="q-panel__title">Edit question</h2>
                <form className="form q-gap-sm" onSubmit={handleEdit} noValidate>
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
                    <CodeTextarea
                      id="edit-content"
                      className="field-input q-textarea"
                      rows={6}
                      value={editContent}
                      onChange={(event) => setEditContent(event.target.value)}
                    />
                  </div>

                  {selected.attachments.length > 0 && (
                    <div className="att-existing">
                      <span className="field-label">Existing attachments</span>
                      <ul className="att-drafts" aria-label="Existing attachments">
                        {selected.attachments.map((attachment) => (
                          <li key={attachment.id} className="att-draft">
                            <span className="att-draft__icon" aria-hidden="true">
                              <Icon
                                name={
                                  attachment.contentType === 'application/pdf'
                                    ? 'file-text'
                                    : 'paperclip'
                                }
                                size={18}
                              />
                            </span>
                            <span className="att-draft__info">
                              <span className="att-draft__name" title={attachment.originalFilename}>
                                {attachment.originalFilename}
                              </span>
                              <span className="att-draft__meta">
                                {attachment.contentType === 'application/pdf' ? 'PDF' : 'Image'} ·{' '}
                                {formatFileSize(attachment.fileSize)}
                              </span>
                            </span>
                            <button
                              type="button"
                              className="att-draft__remove"
                              onClick={() => void handleRemoveExistingAttachment(attachment.id)}
                              disabled={saving || removingAttachment === attachment.id}
                              aria-label={`Remove ${attachment.originalFilename}`}
                              title="Remove attachment"
                            >
                              <Icon name="close" size={16} />
                            </button>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}

                  <AttachmentField
                    items={editAttachments}
                    onChange={setEditAttachments}
                    existingCount={selected.attachments.length}
                    existingBytes={selected.attachments.reduce(
                      (sum, attachment) => sum + attachment.fileSize,
                      0,
                    )}
                    disabled={saving}
                    uploading={editProgress !== null}
                    progress={editProgress}
                  />

                  <div className="q-actions">
                    <button className="btn btn--primary" type="submit" disabled={saving}>
                      {saving ? 'Saving...' : 'Save changes'}
                    </button>
                    <button
                      className="btn btn--secondary"
                      type="button"
                      disabled={saving}
                      onClick={cancelEdit}
                    >
                      Cancel
                    </button>
                  </div>
                </form>
              </section>
            ) : (
              <div className="q-detail-layout">
                <div className="q-detail-main">
                <article className="q-detail-card">
                  <div className="q-detail-card__top">
                    <div className="q-author">
                      <span className="avatar" aria-hidden="true">
                        {initials(selected.authorName)}
                      </span>
                      <span className="q-author__text">
                        <span className="q-author__name">{selected.authorName}</span>
                        <span className="q-author__meta">
                          Asked {formatDate(selected.createdAt)}
                          {selected.updatedAt !== selected.createdAt &&
                            ` · Edited ${formatDate(selected.updatedAt)}`}
                        </span>
                      </span>
                    </div>

                    {isOwner && (
                      <div className="q-owner-actions">
                        <button
                          className="btn btn--secondary btn--sm"
                          type="button"
                          onClick={() => startEdit(selected)}
                          disabled={deleting}
                        >
                          <Icon name="pencil" size={15} />
                          Edit
                        </button>
                        <button
                          className="btn btn--danger btn--sm"
                          type="button"
                          onClick={() => setConfirmDelete(true)}
                          disabled={deleting}
                        >
                          <Icon name="trash" size={15} />
                          {deleting ? 'Deleting...' : 'Delete'}
                        </button>
                      </div>
                    )}
                  </div>

                  <h1 className="q-detail-title">{selected.title}</h1>
                  <ContentWithCode content={selected.content} className="q-detail-content" />

                  {selected.attachments.length > 0 && (
                    <AttachmentView questionId={selected.id} attachments={selected.attachments} />
                  )}

                  <div className="q-detail-footer">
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
                    <button
                      className={`btn ${selected.following ? 'btn--secondary' : 'btn--primary'} q-follow-btn`}
                      type="button"
                      onClick={handleToggleFollow}
                      disabled={followBusy}
                    >
                      <Icon
                        name={selected.following ? 'bookmark-filled' : 'bookmark'}
                        size={16}
                      />
                      {followBusy
                        ? 'Saving...'
                        : selected.following
                          ? 'Unfollow'
                          : 'Follow question'}
                    </button>
                  </div>
                </article>

                <div className="q-discussion">
                  <Answers
                    questionId={selected.id}
                    questionOwnerId={selected.authorId}
                    user={user}
                  />
                  <Comments questionId={selected.id} user={user} />
                </div>
                </div>

                <aside className="q-related-sidebar" aria-label="Related questions">
                <section className="q-section q-related-section" aria-labelledby="related-questions-title">
                  <div className="q-section__head">
                    <h3 className="q-section__title" id="related-questions-title">
                      Related Questions
                    </h3>
                    {!relatedLoading && !relatedError && relatedQuestions.length > 0 && (
                      <span className="q-count">{relatedQuestions.length}</span>
                    )}
                  </div>

                  {relatedLoading && (
                    <div className="q-related-loading" role="status">
                      <span className="spinner spinner--sm" aria-hidden="true" />
                      Finding related questions...
                    </div>
                  )}
                  {!relatedLoading && relatedError && (
                    <p className="q-related-note q-related-note--error" role="alert">
                      <Icon name="alert" size={15} />
                      <span>{relatedError}</span>
                    </p>
                  )}
                  {!relatedLoading && !relatedError && relatedQuestions.length === 0 && (
                    <p className="q-related-note">No related questions yet.</p>
                  )}
                  {!relatedLoading && !relatedError && relatedQuestions.length > 0 && (
                    <ul className="q-related-list">
                      {relatedQuestions.map((related) => (
                        <li key={related.id} className="q-related-item">
                          <button
                            className="q-related-row"
                            type="button"
                            onClick={() => void openQuestion(related.id)}
                          >
                            <span className="q-related-row__body">
                              <span className="q-related-row__title">{related.title}</span>
                              <span className="q-related-row__meta">
                                {related.authorName}
                                <span aria-hidden="true">·</span>
                                {formatShortDate(related.createdAt)}
                              </span>
                            </span>
                            <Icon name="arrow-left" size={15} className="q-related-row__arrow" />
                          </button>
                        </li>
                      ))}
                    </ul>
                  )}
                </section>
                </aside>
              </div>
            )}

            <ConfirmDialog
              open={confirmDelete}
              title="Delete this question?"
              message="This action cannot be undone. The question and its content will be removed."
              confirmLabel={deleting ? 'Deleting...' : 'Delete question'}
              busy={deleting}
              onConfirm={() => void handleDelete(selected)}
              onCancel={() => setConfirmDelete(false)}
            />
          </div>
        ) : detailLoading ? (
          <div className="loading-state" role="status">
            <span className="spinner" aria-hidden="true" />
            Loading question...
          </div>
        ) : (
          <>
            {detailError && (
              <p
                className={`banner banner--error q-gap${detailErrorLeaving ? ' banner--dismissing' : ''}`}
                role="alert"
              >
                <Icon name="alert" size={16} />
                <span>{detailError}</span>
              </p>
            )}

            <div className="q-home-layout">
            <div className="q-home-layout__left">
            <section className="q-intro">
              <p className="q-eyebrow">
                <Icon name="spark" size={14} />
                Community Q&amp;A
              </p>
              <h1 className="q-page-title">Questions</h1>
              <p className="q-page-sub">
                Ask what you want to learn, answer what you know, and follow the topics
                that matter to you.
              </p>
            </section>

            <section className="q-panel q-ask">
              <div className="q-panel__head">
                <h2 className="q-panel__title">Ask a question</h2>
                <p className="q-panel__sub">
                  Give a clear title and add the details that help others answer well.
                </p>
              </div>
              {createError && (
                <p
                  className={`banner banner--error q-gap-sm${createErrorLeaving ? ' banner--dismissing' : ''}`}
                  role="alert"
                >
                  <Icon name="alert" size={16} />
                  <span>{createError}</span>
                </p>
              )}
              {createSuccess && (
                <p
                  className={`banner banner--success q-gap-sm${createSuccessLeaving ? ' banner--dismissing' : ''}`}
                  role="status"
                >
                  <Icon name="check-circle" size={16} />
                  <span>{createSuccess}</span>
                </p>
              )}
              <form className="form q-gap-sm" onSubmit={handleCreate} noValidate>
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
                  <CodeTextarea
                    id="question-content"
                    className="field-input q-textarea"
                    rows={4}
                    placeholder="Add the details of your question"
                    value={content}
                    onChange={(event) => setContent(event.target.value)}
                  />
                </div>
                <AttachmentField
                  items={createAttachments}
                  onChange={setCreateAttachments}
                  disabled={creating}
                  uploading={createProgress !== null}
                  progress={createProgress}
                />
                <button className="btn btn--accent q-self-start" type="submit" disabled={creating}>
                  <Icon name="plus" size={16} />
                  {creating ? 'Posting...' : 'Post question'}
                </button>
              </form>
            </section>
            </div>

            <section className="q-browse" aria-label="All questions">
              <h2 className="q-browse__title">
                {view === 'following' ? 'Followed Questions' : 'All Questions'}
              </h2>
              <div className="q-toolbar">
                <div className="q-tabs" role="tablist" aria-label="Question lists">
                  <button
                    className={`q-tab${view === 'all' ? ' q-tab--active' : ''}`}
                    type="button"
                    role="tab"
                    aria-selected={view === 'all'}
                    onClick={() => setView('all')}
                  >
                    All Questions
                  </button>
                  <button
                    className={`q-tab${view === 'following' ? ' q-tab--active' : ''}`}
                    type="button"
                    role="tab"
                    aria-selected={view === 'following'}
                    onClick={() => setView('following')}
                  >
                    Followed Questions
                  </button>
                </div>

                {view === 'all' && (
                  <form
                    className="q-search"
                    onSubmit={(event) => event.preventDefault()}
                    role="search"
                  >
                    <div className="input-wrap input-wrap--action q-search-input">
                      {listLoading && listReady ? (
                        <span
                          className="input-icon q-search-busy"
                          role="status"
                          aria-label="Updating questions"
                        >
                          <span className="spinner spinner--sm" aria-hidden="true" />
                        </span>
                      ) : (
                        <span className="input-icon">
                          <Icon name="search" size={17} />
                        </span>
                      )}
                      <input
                        className="field-input"
                        aria-label="Search questions"
                        placeholder="Search by keywords, title or content"
                        value={searchInput}
                        onChange={(event) => setSearchInput(event.target.value)}
                      />
                      {searchInput !== '' && (
                        <button
                          className="q-search-clear"
                          type="button"
                          onClick={clearSearch}
                          aria-label="Clear search"
                          title="Clear search"
                        >
                          <Icon name="close" size={15} />
                        </button>
                      )}
                    </div>
                    <select
                      className="field-input q-search-sort"
                      aria-label="Sort questions"
                      value={sort}
                      onChange={(event) => setSort(event.target.value as QuestionSort)}
                    >
                      <option value="newest">Newest first</option>
                      <option value="oldest">Oldest first</option>
                    </select>
                  </form>
                )}
              </div>

              {listLoading && !listReady && (
                <div className="loading-state" role="status">
                  <span className="spinner" aria-hidden="true" />
                  {view === 'all' && search !== '' ? 'Searching questions...' : 'Loading questions...'}
                </div>
              )}
              {listError && (
                <p className="banner banner--error q-gap-sm" role="alert">
                  <Icon name="alert" size={16} />
                  <span>{listError}</span>
                </p>
              )}
              {listReady && !listLoading && !listError && questions.length === 0 && (
                <div className="empty-state">
                  <span className="empty-state__icon">
                    <Icon name="inbox" size={20} />
                  </span>
                  <p className="empty-state__title">
                    {view === 'following'
                      ? 'No followed questions yet'
                      : search !== ''
                        ? 'No matching questions'
                        : 'No questions yet'}
                  </p>
                  <p className="empty-state__text">
                    {view === 'following'
                      ? 'Open a question and select Follow to keep it here.'
                      : search !== ''
                        ? 'No questions match your search. Try other words or clear the search.'
                        : 'Be the first to ask. Use the form above to start a discussion.'}
                  </p>
                </div>
              )}
              {listReady && questions.length > 0 && (
                <ul className="q-list">
                  {questions.map((question) => (
                    <li key={question.id} className="q-item">
                      <button
                        className="q-item-title"
                        type="button"
                        onClick={() => openQuestion(question.id)}
                      >
                        {question.title}
                      </button>
                      <p className="q-preview">{preview(question.content)}</p>
                      <div className="q-item__foot">
                        <div className="q-author q-author--compact">
                          <span className="avatar avatar--sm" aria-hidden="true">
                            {initials(question.authorName)}
                          </span>
                          <span className="q-author__name">{question.authorName}</span>
                          <span className="q-dot" aria-hidden="true">
                            ·
                          </span>
                          <span
                            className="q-author__meta"
                            title={formatDate(question.createdAt)}
                          >
                            {formatShortDate(question.createdAt)}
                          </span>
                        </div>
                        <div className="q-stats">
                          {question.attachments.length > 0 && (
                            <span
                              className="q-stat"
                              title={`${question.attachments.length} attachment${question.attachments.length === 1 ? '' : 's'}`}
                            >
                              <Icon name="paperclip" size={14} />
                              {question.attachments.length}
                            </span>
                          )}
                          <span className="q-stat" title="Upvotes">
                            <Icon name="thumb-up" size={14} />
                            {question.upvotes}
                          </span>
                          <span className="q-stat" title="Downvotes">
                            <Icon name="thumb-down" size={14} />
                            {question.downvotes}
                          </span>
                          {question.following && (
                            <span className="badge badge--quiet q-follow-badge">
                              <Icon name="bookmark-filled" size={12} />
                              Following
                            </span>
                          )}
                        </div>
                      </div>
                      {view === 'all' && search !== '' &&
                        (searchRelated[question.id] ?? []).length > 0 && (
                          <div className="q-related">
                            <span className="q-related__label">
                              <Icon name="layers" size={12} />
                              Related
                            </span>
                            <div className="q-related__links">
                              {(searchRelated[question.id] ?? []).slice(0, 3).map((related) => (
                                <button
                                  key={related.id}
                                  className="q-related-link"
                                  type="button"
                                  title={related.title}
                                  onClick={() => void openQuestion(related.id)}
                                >
                                  <span className="q-related-link__title">{related.title}</span>
                                  <Icon
                                    name="arrow-left"
                                    size={14}
                                    className="q-related-link__arrow"
                                  />
                                </button>
                              ))}
                            </div>
                          </div>
                        )}
                    </li>
                  ))}
                </ul>
              )}
            </section>
            </div>
          </>
        )}
      </main>
    </div>
  )
}

export default Questions
