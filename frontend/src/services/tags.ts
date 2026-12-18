import api from './api'

/** One tag returned by the tag endpoints, with the number of questions that use it. */
export interface Tag {
  id: number
  name: string
  questionCount: number
}

/** GET /api/tags. All tags ordered by name. */
export async function listTags(): Promise<Tag[]> {
  const { data } = await api.get<Tag[]>('/tags')
  return data
}

/** GET /api/tags/search. Tags whose name contains q, ignoring case. */
export async function searchTags(q: string): Promise<Tag[]> {
  const { data } = await api.get<Tag[]>('/tags/search', { params: { q: q.trim() } })
  return data
}

/** GET /api/tags/popular. Most used tags first. */
export async function listPopularTags(limit = 10): Promise<Tag[]> {
  const { data } = await api.get<Tag[]>('/tags/popular', { params: { limit } })
  return data
}
