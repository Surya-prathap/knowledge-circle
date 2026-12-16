import api from './api'

/** One comment or reply returned by the backend. parentId is null for a top-level comment. */
export interface Comment {
  id: number
  content: string
  createdAt: string
  updatedAt: string
  parentId: number | null
  authorId: number
  authorName: string
}

/** GET /api/questions/{questionId}/comments, oldest first. Replies are in the same list. */
export async function listComments(questionId: number): Promise<Comment[]> {
  const { data } = await api.get<Comment[]>(`/questions/${questionId}/comments`)
  return data
}

/** POST /api/questions/{questionId}/comments. Pass parentId to post a reply. Throws on 400 and 404. */
export async function createComment(
  questionId: number,
  content: string,
  parentId?: number,
): Promise<Comment> {
  const { data } = await api.post<Comment>(`/questions/${questionId}/comments`, {
    content,
    parentId: parentId ?? null,
  })
  return data
}

/** PUT /api/comments/{commentId}. Throws on 400, 403 (not the author) and 404. */
export async function updateComment(commentId: number, content: string): Promise<Comment> {
  const { data } = await api.put<Comment>(`/comments/${commentId}`, { content })
  return data
}

/** DELETE /api/comments/{commentId}. Throws on 403 (not the author) and 404. */
export async function deleteComment(commentId: number): Promise<void> {
  await api.delete(`/comments/${commentId}`)
}
