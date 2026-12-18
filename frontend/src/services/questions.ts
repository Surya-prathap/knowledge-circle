import api from './api'
import type { Attachment } from './attachments'

/** One question returned by the backend. */
export interface Question {
  id: number
  title: string
  content: string
  createdAt: string
  updatedAt: string
  authorId: number | null
  authorName: string
  anonymous: boolean
  ownedByViewer: boolean
  upvotes: number
  downvotes: number
  userVote: number
  following: boolean
  attachments: Attachment[]
  tags: QuestionTag[]
}

/** One tag attached to a question. */
export interface QuestionTag {
  id: number
  name: string
}

/** Body of POST /api/questions and PUT /api/questions/{id}. */
export interface QuestionInput {
  title: string
  content: string
  tags?: string[]
  anonymous?: boolean
}

/** Sort order for the question list. */
export type QuestionSort = 'newest' | 'oldest'

/** Author filter for question lists and search. */
export type QuestionScope = 'all' | 'mine' | 'others'

/** One smart-search result together with its related questions. */
export interface QuestionSearchResult {
  question: Question
  related: Question[]
}

/** GET /api/questions. Optional search matches title and content. Default order is newest first. */
export async function listQuestions(
  search?: string,
  sort: QuestionSort = 'newest',
  scope: QuestionScope = 'all',
  tags: string[] = [],
): Promise<Question[]> {
  const params: Record<string, string> = { sort }
  if (search && search.trim()) params.search = search.trim()
  if (scope !== 'all') params.scope = scope
  if (tags.length > 0) params.tags = tags.join(',')
  const { data } = await api.get<Question[]>('/questions', { params })
  return data
}

/**
 * GET /api/questions/search. Smart search ranked by relevance, with up to 3 related questions per result.
 * The sort order is used as the tie-breaker for equal relevance.
 */
export async function searchQuestions(
  query: string,
  sort: QuestionSort = 'newest',
  limit = 50,
  scope: QuestionScope = 'all',
  tags: string[] = [],
): Promise<QuestionSearchResult[]> {
  const params: Record<string, string | number> = { q: query.trim(), sort, limit }
  if (scope !== 'all') params.scope = scope
  if (tags.length > 0) params.tags = tags.join(',')
  const { data } = await api.get<QuestionSearchResult[]>('/questions/search', { params })
  return data
}

/** GET /api/questions/{id}/related. Returns up to limit related questions. Throws on 404. */
export async function getRelatedQuestions(id: number, limit = 5): Promise<Question[]> {
  const { data } = await api.get<Question[]>(`/questions/${id}/related`, { params: { limit } })
  return data
}

/** GET /api/questions/{id}. Throws on 404. */
export async function getQuestion(id: number): Promise<Question> {
  const { data } = await api.get<Question>(`/questions/${id}`)
  return data
}

/** POST /api/questions. Throws on 400. */
export async function createQuestion(input: QuestionInput): Promise<Question> {
  const { data } = await api.post<Question>('/questions', input)
  return data
}

/** PUT /api/questions/{id}. Throws on 400, 403 (not the author) and 404. */
export async function updateQuestion(id: number, input: QuestionInput): Promise<Question> {
  const { data } = await api.put<Question>(`/questions/${id}`, input)
  return data
}

/** DELETE /api/questions/{id}. Throws on 403 (not the author) and 404. */
export async function deleteQuestion(id: number): Promise<void> {
  await api.delete(`/questions/${id}`)
}

/** GET /api/questions/following, most recently followed first. Optional tag filter. */
export async function listFollowedQuestions(tags: string[] = []): Promise<Question[]> {
  const params: Record<string, string> = {}
  if (tags.length > 0) params.tags = tags.join(',')
  const { data } = await api.get<Question[]>('/questions/following', { params })
  return data
}

/** POST /api/questions/{id}/follow. Following twice does not add a duplicate. Throws on 404. */
export async function followQuestion(id: number): Promise<{ following: boolean }> {
  const { data } = await api.post<{ following: boolean }>(`/questions/${id}/follow`)
  return data
}

/** DELETE /api/questions/{id}/follow. Throws on 404. */
export async function unfollowQuestion(id: number): Promise<{ following: boolean }> {
  const { data } = await api.delete<{ following: boolean }>(`/questions/${id}/follow`)
  return data
}
