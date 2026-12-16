import api from './api'

/** One question returned by the backend. */
export interface Question {
  id: number
  title: string
  content: string
  createdAt: string
  updatedAt: string
  authorId: number
  authorName: string
}

/** Body of POST /api/questions and PUT /api/questions/{id}. */
export interface QuestionInput {
  title: string
  content: string
}

/** GET /api/questions. The backend returns the newest questions first. */
export async function listQuestions(): Promise<Question[]> {
  const { data } = await api.get<Question[]>('/questions')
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
