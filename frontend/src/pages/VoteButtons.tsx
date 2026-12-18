import { useState } from 'react'
import { getErrorMessage } from '../services/auth'
import {
  removeAnswerVote,
  removeQuestionVote,
  voteOnAnswer,
  voteOnQuestion,
} from '../services/votes'
import type { VoteSummary } from '../services/votes'
import Icon from '../components/Icon'
import { useAutoDismissMessage } from '../utils/useAutoDismissMessage'
import './Questions.css'

interface VoteButtonsProps {
  target: 'question' | 'answer'
  targetId: number
  upvotes: number
  downvotes: number
  userVote: number
  disabled?: boolean
  disabledText?: string
  onUpdated: (summary: VoteSummary) => void
}

/**
 * Upvote and downvote buttons with total counts.
 * Click a button when the same vote is active to remove the vote.
 */
function VoteButtons({
  target,
  targetId,
  upvotes,
  downvotes,
  userVote,
  disabled = false,
  disabledText = 'You cannot vote on your own post.',
  onUpdated,
}: VoteButtonsProps) {
  const [busy, setBusy] = useState(false)
  const [error, setError, errorLeaving] = useAutoDismissMessage()

  async function handleVote(value: 1 | -1) {
    setBusy(true)
    setError('')
    try {
      const summary =
        target === 'question'
          ? userVote === value
            ? await removeQuestionVote(targetId)
            : await voteOnQuestion(targetId, value)
          : userVote === value
            ? await removeAnswerVote(targetId)
            : await voteOnAnswer(targetId, value)
      onUpdated(summary)
    } catch (err) {
      setError(getErrorMessage(err, 'Could not save the vote.'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="vote">
      <div className="vote__group" role="group" aria-label="Vote on this post">
        <button
          className={`vote__btn${userVote === 1 ? ' vote__btn--up-active' : ''}`}
          type="button"
          onClick={() => handleVote(1)}
          disabled={disabled || busy}
          aria-pressed={userVote === 1}
          title={userVote === 1 ? 'Remove your upvote' : 'Upvote'}
        >
          <Icon name="thumb-up" size={16} />
          <span className="vote__label">Upvote</span>
          <span className="vote__count">{upvotes}</span>
        </button>
        <span className="vote__divider" aria-hidden="true" />
        <button
          className={`vote__btn${userVote === -1 ? ' vote__btn--down-active' : ''}`}
          type="button"
          onClick={() => handleVote(-1)}
          disabled={disabled || busy}
          aria-pressed={userVote === -1}
          title={userVote === -1 ? 'Remove your downvote' : 'Downvote'}
        >
          <Icon name="thumb-down" size={16} />
          <span className="vote__label">Downvote</span>
          <span className="vote__count">{downvotes}</span>
        </button>
      </div>
      {disabled && <p className="vote__note">{disabledText}</p>}
      {userVote !== 0 && !disabled && (
        <p className="vote__note">Click the same button again to remove your vote.</p>
      )}
      {error && (
        <p
          className={`banner banner--error${errorLeaving ? ' banner--dismissing' : ''}`}
          role="alert"
        >
          <Icon name="alert" size={15} />
          <span>{error}</span>
        </p>
      )}
    </div>
  )
}

export default VoteButtons
