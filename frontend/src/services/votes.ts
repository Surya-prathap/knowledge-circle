import api from './api'

/** Vote totals for one item, plus the logged-in user's vote (1, -1 or 0). */
export interface VoteSummary {
  upvotes: number
  downvotes: number
  userVote: number
}

/** PUT /api/questions/{questionId}/vote with value 1 or -1. Throws on 400, 403 (own question) and 404. */
export async function voteOnQuestion(questionId: number, value: 1 | -1): Promise<VoteSummary> {
  const { data } = await api.put<VoteSummary>(`/questions/${questionId}/vote`, { value })
  return data
}

/** DELETE /api/questions/{questionId}/vote. Removes the user's vote. */
export async function removeQuestionVote(questionId: number): Promise<VoteSummary> {
  const { data } = await api.delete<VoteSummary>(`/questions/${questionId}/vote`)
  return data
}

/** PUT /api/answers/{answerId}/vote with value 1 or -1. Throws on 400, 403 (own answer) and 404. */
export async function voteOnAnswer(answerId: number, value: 1 | -1): Promise<VoteSummary> {
  const { data } = await api.put<VoteSummary>(`/answers/${answerId}/vote`, { value })
  return data
}

/** DELETE /api/answers/{answerId}/vote. Removes the user's vote. */
export async function removeAnswerVote(answerId: number): Promise<VoteSummary> {
  const { data } = await api.delete<VoteSummary>(`/answers/${answerId}/vote`)
  return data
}
