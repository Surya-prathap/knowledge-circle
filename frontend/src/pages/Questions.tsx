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
import Notifications from './Notifications'
import { getUnreadCount } from '../services/notifications'
import type { NotificationTarget } from '../services/notifications'
import ConfirmDialog from '../components/ConfirmDialog'
import Icon from '../components/Icon'
import AttachmentField from '../components/AttachmentField'
import AttachmentView from '../components/AttachmentView'
import CodeTextarea from '../components/CodeTextarea'
import ContentWithCode from '../components/ContentWithCode'
import TagPicker, { tagKey } from '../components/TagPicker'
import UserAvatar from '../components/UserAvatar'
import { listPopularTags, listTags } from '../services/tags'
import type { Tag } from '../services/tags'
import { deleteAttachment, uploadAttachments } from '../services/attachments'
import type { DraftAttachment } from '../utils/attachments'
import { formatFileSize, releaseDrafts } from '../utils/attachments'
import { formatDate, formatShortDate } from '../utils/format'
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
  const [page, setPage] = useState<'questions' | 'notifications'>('questions')
  const [unreadCount, setUnreadCount] = useState(0)
  const [questions, setQuestions] = useState<Question[]>([])
  const [listLoading, setListLoading] = useState(true)
  const [listReady, setListReady] = useState(false)
  const [listError, setListError] = useState('')
  const [view, setView] = useState<'all' | 'mine' | 'following'>('all')
  const [followBusy, setFollowBusy] = useState(false)
  const [searchInput, setSearchInput] = useState('')
  const [search, setSearch] = useState('')
  const [searchRelated, setSearchRelated] = useState<Record<number, Question[]>>({})
  const [sort, setSort] = useState<QuestionSort>('newest')
  const [selectedTags, setSelectedTags] = useState<string[]>([])

  // Tag data for the picker and the popular tags panel
  const [availableTags, setAvailableTags] = useState<Tag[]>([])
  const [popularTags, setPopularTags] = useState<Tag[]>([])
  const [tagsLoading, setTagsLoading] = useState(true)
  const [tagsError, setTagsError] = useState('')

  // Create form
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [createTags, setCreateTags] = useState<string[]>([])
  const [anonymous, setAnonymous] = useState(false)
  const [createError, setCreateError, createErrorLeaving] = useAutoDismissMessage()
  const [createSuccess, setCreateSuccess, createSuccessLeaving] = useAutoDismissMessage()
  const [creating, setCreating] = useState(false)
  const [createAttachments, setCreateAttachments] = useState<DraftAttachment[]>([])
  const [createProgress, setCreateProgress] = useState<number | null>(null)

  // Details
  const [selected, setSelected] = useState<Question | null>(null)
  const [detailTarget, setDetailTarget] = useState<NotificationTarget | null>(null)
  const [detailLoading, setDetailLoading] = useState(false)
  const [detailError, setDetailError, detailErrorLeaving] = useAutoDismissMessage()
  const [relatedQuestions, setRelatedQuestions] = useState<Question[]>([])
  const [relatedLoading, setRelatedLoading] = useState(false)
  const [relatedError, setRelatedError] = useState('')

  // Edit form
  const [editing, setEditing] = useState(false)
  const [editTitle, setEditTitle] = useState('')
  const [editContent, setEditContent] = useState('')
  const [editTags, setEditTags] = useState<string[]>([])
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

  // Poll the unread notification count while the user is logged in.
  useEffect(() => {
    let active = true
    async function refreshUnread() {
      try {
        const count = await getUnreadCount()
        if (active) setUnreadCount(count)
      } catch {
        // Keep the last known count when a poll fails.
      }
    }
    void refreshUnread()
    const timer = window.setInterval(() => {
      if (document.visibilityState === 'visible') void refreshUnread()
    }, 30000)
    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [])

  function openQuestionFromNotification(questionId: number, target?: NotificationTarget) {
    setPage('questions')
    void openQuestion(questionId, target ?? null)
  }

  const loadQuestions = useCallback(async () => {
    const requestId = ++listRequestId.current
    const scope = view === 'mine' ? 'mine' : 'others'
    setListLoading(true)
    setListError('')
    try {
      if (search) {
        const results = await searchQuestions(search, sort, 50, scope, selectedTags)
        if (requestId !== listRequestId.current) return
        setQuestions(results.map((result) => result.question))
        setSearchRelated(
          Object.fromEntries(
            results.map((result) => [result.question.id, result.related.slice(0, 3)]),
          ),
        )
      } else {
        const loaded = await listQuestions(undefined, sort, scope, selectedTags)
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
  }, [search, sort, selectedTags, view])

  const loadFollowed = useCallback(async () => {
    const requestId = ++listRequestId.current
    setListLoading(true)
    setListError('')
    try {
      const loaded = await listFollowedQuestions(selectedTags)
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
  }, [selectedTags])

  const loadTags = useCallback(async () => {
    setTagsLoading(true)
    setTagsError('')
    try {
      const [all, popular] = await Promise.all([listTags(), listPopularTags(8)])
      setAvailableTags(all)
      setPopularTags(popular)
    } catch (err) {
      setTagsError(getErrorMessage(err, 'Could not load tags.'))
    } finally {
      setTagsLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadTags()
  }, [loadTags])

  useEffect(() => {
    if (view === 'following') void loadFollowed()
    else void loadQuestions()
  }, [view, loadQuestions, loadFollowed])

  // Live search: wait until typing stops before running the search.
  // The cleanup cancels the timer on tab change, unmount or a new keystroke.
  useEffect(() => {
    if (view === 'following') return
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
    if (view === 'following') await loadFollowed()
    else await loadQuestions()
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
      const created = await createQuestion({
        title: title.trim(),
        content: content.trim(),
        tags: createTags,
        anonymous,
      })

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
          setCreateTags([])
          setAnonymous(false)
          releaseDrafts(createAttachments)
          setCreateAttachments([])
          setCreateError(`The question was posted, but the attachments were not uploaded. ${message}`)
          void loadTags()
          if (view !== 'following') await loadQuestions()
          return
        }
      }

      setTitle('')
      setContent('')
      setCreateTags([])
      setAnonymous(false)
      releaseDrafts(createAttachments)
      setCreateAttachments([])
      setCreateSuccess(`Question posted${attachmentNote}.`)
      void loadTags()
      if (view !== 'following') await loadQuestions()
    } catch (err) {
      setCreateError(getErrorMessage(err, 'Could not create the question.'))
    } finally {
      setCreating(false)
      setCreateProgress(null)
    }
  }

  async function openQuestion(id: number, target: NotificationTarget | null = null) {
    setDetailTarget(target)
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
    setDetailTarget(null)
    setDetailError('')
    setDetailNotice('')
    setEditing(false)
    setEditError('')
    setEditTags([])
    setConfirmDelete(false)
    clearEditAttachments()
  }

  function startEdit(question: Question) {
    setEditTitle(question.title)
    setEditContent(question.content)
    setEditTags(question.tags.map((tag) => tag.name))
    setEditError('')
    setDetailNotice('')
    clearEditAttachments()
    setEditing(true)
  }

  function cancelEdit() {
    clearEditAttachments()
    setEditError('')
    setEditTags([])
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
        tags: editTags,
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
      setEditTags([])
      setDetailNotice('Question updated.')
      void loadTags()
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
      void loadTags()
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

  function toggleTag(name: string) {
    const key = tagKey(name)
    setSelectedTags((prev) =>
      prev.some((tag) => tagKey(tag) === key)
        ? prev.filter((tag) => tagKey(tag) !== key)
        : [...prev, name],
    )
  }

  function isTagSelected(name: string) {
    const key = tagKey(name)
    return selectedTags.some((tag) => tagKey(tag) === key)
  }

  function handleTagFromDetail(name: string) {
    closeQuestion()
    toggleTag(name)
    window.scrollTo({ top: 0, behavior: 'smooth' })
  }

  function handleQuestionVoteUpdated(summary: VoteSummary) {
    setSelected((prev) => (prev ? { ...prev, ...summary } : prev))
    setQuestions((prev) =>
      prev.map((question) =>
        question.id === selected?.id ? { ...question, ...summary } : question,
      ),
    )
  }

  const isOwner = selected !== null && selected.ownedByViewer

  return (
    <div className="q-page">
      <AppHeader
        user={user}
        onLogout={onLogout}
        activePage={page}
        unreadCount={unreadCount}
        onUnreadCountChange={setUnreadCount}
        onOpenNotifications={() => setPage('notifications')}
        onOpenQuestion={openQuestionFromNotification}
      />

      {page === 'notifications' ? (
        <Notifications
          onBack={() => setPage('questions')}
          onOpenQuestion={openQuestionFromNotification}
          unreadCount={unreadCount}
          onUnreadCountChange={setUnreadCount}
        />
      ) : (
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
                {selected.anonymous && (
                  <p className="q-anon-note">
                    <Icon name="eye-off" size={15} />
                    This question is anonymous. Edits keep it anonymous and hide your identity.
                  </p>
                )}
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
                  <div className="field">
                    <label className="field-label" htmlFor="edit-tags">
                      Tags <span className="q-optional">(optional)</span>
                    </label>
                    <TagPicker
                      id="edit-tags"
                      selected={editTags}
                      available={availableTags}
                      onChange={setEditTags}
                      disabled={saving}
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
                      <UserAvatar name={selected.authorName} anonymous={selected.anonymous} />
                      <span className="q-author__text">
                        <span className="q-author__name">
                          {selected.authorName}
                          {selected.anonymous && (
                            <span className="q-anon-badge">
                              <Icon name="eye-off" size={11} />
                              Anonymous
                            </span>
                          )}
                        </span>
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

                  {selected.tags.length > 0 && (
                    <div className="q-tags q-detail-tags" aria-label="Tags">
                      {selected.tags.map((tag) => (
                        <button
                          key={tag.id}
                          type="button"
                          className={`q-tag${isTagSelected(tag.name) ? ' q-tag--active' : ''}`}
                          title={`Show questions tagged ${tag.name}`}
                          onClick={() => handleTagFromDetail(tag.name)}
                        >
                          {tag.name}
                        </button>
                      ))}
                    </div>
                  )}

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
                    questionOwnerId={selected.ownedByViewer ? user.id : -1}
                    user={user}
                    focusAnswerId={detailTarget?.answerId ?? null}
                  />
                  <Comments
                    questionId={selected.id}
                    user={user}
                    focusCommentId={detailTarget?.commentId ?? null}
                  />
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
                                {related.anonymous && (
                                  <span className="q-anon-badge q-anon-badge--quiet">
                                    <Icon name="eye-off" size={10} />
                                    Anonymous
                                  </span>
                                )}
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
                <div className="field">
                  <label className="field-label" htmlFor="question-tags">
                    Tags <span className="q-optional">(optional)</span>
                  </label>
                  <TagPicker
                    id="question-tags"
                    selected={createTags}
                    available={availableTags}
                    onChange={setCreateTags}
                    disabled={creating}
                  />
                </div>
                <AttachmentField
                  items={createAttachments}
                  onChange={setCreateAttachments}
                  disabled={creating}
                  uploading={createProgress !== null}
                  progress={createProgress}
                />
                <label className={`q-anon-toggle${anonymous ? ' q-anon-toggle--on' : ''}`}>
                  <input
                    type="checkbox"
                    checked={anonymous}
                    onChange={(event) => setAnonymous(event.target.checked)}
                    disabled={creating}
                  />
                  <span className="q-anon-toggle__text">
                    <strong>Post Anonymously</strong>
                    <span>
                      Your name and avatar will be hidden from everyone. You can still edit
                      or delete this question.
                    </span>
                  </span>
                </label>
                {anonymous && (
                  <div className="q-anon-preview" aria-label="Anonymous question preview">
                    <span className="q-anon-preview__label">
                      <Icon name="eye-off" size={12} />
                      Preview
                    </span>
                    <div className="q-anon-preview__card">
                      <div className="q-author q-author--compact">
                        <UserAvatar name="Anonymous User" anonymous size="sm" />
                        <span className="q-author__name">Anonymous User</span>
                        <span className="q-anon-badge">
                          <Icon name="eye-off" size={11} />
                          Anonymous
                        </span>
                      </div>
                      <p className="q-anon-preview__title">
                        {title.trim() || 'Your question title'}
                      </p>
                      <p className="q-anon-preview__content">
                        {content.trim()
                          ? preview(content)
                          : 'Your question content will appear here.'}
                      </p>
                    </div>
                  </div>
                )}
                <button className="btn btn--accent q-self-start" type="submit" disabled={creating}>
                  <Icon name="plus" size={16} />
                  {creating ? 'Posting...' : 'Post question'}
                </button>
              </form>
            </section>

            <section className="q-panel q-popular" aria-labelledby="popular-tags-title">
              <div className="q-popular__head">
                <h2 className="q-panel__title q-popular__title" id="popular-tags-title">
                  Popular Tags
                </h2>
                {!tagsLoading && !tagsError && popularTags.length > 0 && (
                  <span className="q-count">{popularTags.length}</span>
                )}
              </div>
              {tagsLoading && (
                <div className="q-popular__state" role="status">
                  <span className="spinner spinner--sm" aria-hidden="true" />
                  Loading tags...
                </div>
              )}
              {!tagsLoading && tagsError && (
                <p className="q-popular__state q-popular__state--error" role="alert">
                  <span>{tagsError}</span>
                  <button className="q-link-btn" type="button" onClick={() => void loadTags()}>
                    Retry
                  </button>
                </p>
              )}
              {!tagsLoading && !tagsError && popularTags.length === 0 && (
                <p className="q-popular__state">
                  No tags yet. Add tags when you ask a question.
                </p>
              )}
              {!tagsLoading && !tagsError && popularTags.length > 0 && (
                <ul className="q-popular__list">
                  {popularTags.map((tag) => (
                    <li key={tag.id}>
                      <button
                        type="button"
                        className={`q-popular__item${isTagSelected(tag.name) ? ' q-popular__item--active' : ''}`}
                        title={`Show questions tagged ${tag.name}`}
                        onClick={() => toggleTag(tag.name)}
                      >
                        <span className="q-popular__name">{tag.name}</span>
                        <span className="q-popular__count" title={`${tag.questionCount} question${tag.questionCount === 1 ? '' : 's'}`}>
                          {tag.questionCount}
                        </span>
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </section>
            </div>

            <section className="q-browse" aria-label="Questions">
              <h2 className="q-browse__title">
                {view === 'following'
                  ? 'Followed Questions'
                  : view === 'mine'
                    ? 'My Questions'
                    : 'All Questions'}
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
                    className={`q-tab${view === 'mine' ? ' q-tab--active' : ''}`}
                    type="button"
                    role="tab"
                    aria-selected={view === 'mine'}
                    onClick={() => setView('mine')}
                  >
                    My Questions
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

                {view !== 'following' && (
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
                        aria-label={view === 'mine' ? 'Search my questions' : 'Search questions'}
                        placeholder={
                          view === 'mine'
                            ? 'Search my questions by keywords, title or content'
                            : 'Search by keywords, title or content'
                        }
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

              {selectedTags.length > 0 && (
                <div className="q-tag-filter" aria-label="Active tag filters">
                  <span className="q-tag-filter__label">Filtered by tags</span>
                  <div className="q-tags">
                    {selectedTags.map((name) => (
                      <button
                        key={tagKey(name)}
                        type="button"
                        className="q-tag q-tag--active q-tag--chip"
                        title={`Remove ${name} filter`}
                        onClick={() => toggleTag(name)}
                      >
                        <span className="q-tag__text">{name}</span>
                        <Icon name="close" size={12} />
                      </button>
                    ))}
                  </div>
                  <button
                    className="q-tag-filter__clear"
                    type="button"
                    onClick={() => setSelectedTags([])}
                  >
                    Clear tags
                  </button>
                </div>
              )}

              {listLoading && !listReady && (
                <div className="loading-state" role="status">
                  <span className="spinner" aria-hidden="true" />
                  {view !== 'following' && search !== '' ? 'Searching questions...' : 'Loading questions...'}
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
                    {selectedTags.length > 0
                      ? 'No matching questions'
                      : view === 'following'
                        ? 'No followed questions yet'
                        : search !== ''
                          ? 'No matching questions'
                          : view === 'mine'
                            ? 'No questions yet'
                            : 'No questions from others yet'}
                  </p>
                  <p className="empty-state__text">
                    {selectedTags.length > 0
                      ? 'No questions match the selected tags in this list. Remove a tag or clear the tag filter.'
                      : view === 'following'
                        ? 'Open a question and select Follow to keep it here.'
                        : search !== ''
                          ? 'No questions match your search. Try other words or clear the search.'
                          : view === 'mine'
                            ? 'You have not posted any questions yet. Use the form above to ask your first question.'
                            : 'No other users have posted questions yet. Check back later.'}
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
                      {question.tags.length > 0 && (
                        <div className="q-tags">
                          {question.tags.map((tag) => (
                            <button
                              key={tag.id}
                              type="button"
                              className={`q-tag${isTagSelected(tag.name) ? ' q-tag--active' : ''}`}
                              title={`Show questions tagged ${tag.name}`}
                              onClick={() => toggleTag(tag.name)}
                            >
                              {tag.name}
                            </button>
                          ))}
                        </div>
                      )}
                      <div className="q-item__foot">
                        <div className="q-author q-author--compact">
                          <UserAvatar
                            name={question.authorName}
                            anonymous={question.anonymous}
                            size="sm"
                          />
                          <span className="q-author__name">{question.authorName}</span>
                          {question.anonymous && (
                            <span className="q-anon-badge q-anon-badge--quiet">
                              <Icon name="eye-off" size={10} />
                              Anonymous
                            </span>
                          )}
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
                      {view !== 'following' && search !== '' &&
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
      )}
    </div>
  )
}

export default Questions
