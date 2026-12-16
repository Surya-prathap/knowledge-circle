import api from './api'

/** One answer returned by the backend. */
export interface Answer {
  id: number
  content: string
  createdAt: string
  updatedAt: string
  accepted: boolean
  authorId: number
  authorName: string
  upvotes: number
  downvotes: number
  userVote: number
}

/** GET /api/questions/{questionId}/answers, oldest first. */
export async function listAnswers(questionId: number): Promise<Answer[]> {
  const { data } = await api.get<Answer[]>(`/questions/${questionId}/answers`)
  return data
}

/** POST /api/questions/{questionId}/answers. Throws on 400 and 404. */
export async function createAnswer(questionId: number, content: string): Promise<Answer> {
  const { data } = await api.post<Answer>(`/questions/${questionId}/answers`, { content })
  return data
}

/** PUT /api/answers/{answerId}. Throws on 400, 403 (not the author) and 404. */
export async function updateAnswer(answerId: number, content: string): Promise<Answer> {
  const { data } = await api.put<Answer>(`/answers/${answerId}`, { content })
  return data
}

/** PUT /api/questions/{questionId}/answers/{answerId}/accept. Only the question owner gets 200. */
export async function acceptAnswer(questionId: number, answerId: number): Promise<Answer> {
  const { data } = await api.put<Answer>(`/questions/${questionId}/answers/${answerId}/accept`)
  return data
}

/** PUT /api/questions/{questionId}/answers/{answerId}/unaccept. Only the question owner gets 200. */
export async function unacceptAnswer(questionId: number, answerId: number): Promise<Answer> {
  const { data } = await api.put<Answer>(`/questions/${questionId}/answers/${answerId}/unaccept`)
  return data
}

/** DELETE /api/answers/{answerId}. Throws on 403 (not the author) and 404. */
export async function deleteAnswer(answerId: number): Promise<void> {
  await api.delete(`/answers/${answerId}`)
}
