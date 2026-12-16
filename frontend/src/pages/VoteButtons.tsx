import { useState } from 'react'
import { getErrorMessage } from '../services/auth'
import {
  removeAnswerVote,
  removeQuestionVote,
  voteOnAnswer,
  voteOnQuestion,
} from '../services/votes'
import type { VoteSummary } from '../services/votes'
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
  const [error, setError] = useState('')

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
    <div className="q-vote">
      <div className="q-vote-buttons">
        <button
          className={`q-btn q-btn--plain q-vote-btn${userVote === 1 ? ' q-vote-btn--active' : ''}`}
          type="button"
          onClick={() => handleVote(1)}
          disabled={disabled || busy}
        >
          ▲ Upvote ({upvotes})
        </button>
        <button
          className={`q-btn q-btn--plain q-vote-btn${userVote === -1 ? ' q-vote-btn--active' : ''}`}
          type="button"
          onClick={() => handleVote(-1)}
          disabled={disabled || busy}
        >
          ▼ Downvote ({downvotes})
        </button>
      </div>
      {disabled && <p className="q-vote-note">{disabledText}</p>}
      {userVote !== 0 && !disabled && (
        <p className="q-vote-note">Click the same button again to remove your vote.</p>
      )}
      {error && <p className="banner banner--error">{error}</p>}
    </div>
  )
}

export default VoteButtons
