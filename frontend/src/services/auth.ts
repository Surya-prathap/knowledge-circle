import axios from 'axios'
import api, { saveToken } from './api'

/** Profile returned by GET /api/users/me and POST /api/auth/register. */
export interface UserProfile {
  id: number
  name: string
  email: string
  createdAt: string
}

/** Body of POST /api/auth/login. */
export interface LoginResult {
  accessToken: string
  id: number
  name: string
  email: string
}

export interface RegisterInput {
  name: string
  email: string
  password: string
}

/** POST /api/auth/register. Throws on 400 (bad input) and 409 (email in use). */
export async function registerUser(input: RegisterInput): Promise<UserProfile> {
  const { data } = await api.post<UserProfile>('/auth/register', input)
  return data
}

/** POST /api/auth/login. Stores the token, then returns it. Throws on 401. */
export async function loginUser(email: string, password: string): Promise<LoginResult> {
  const { data } = await api.post<LoginResult>('/auth/login', { email, password })
  saveToken(data.accessToken)
  return data
}

/** GET /api/users/me. The interceptor adds the Bearer token. */
export async function fetchProfile(): Promise<UserProfile> {
  const { data } = await api.get<UserProfile>('/users/me')
  return data
}

/**
 * Turns an error from the backend into one short message.
 * The backend sends {"error": "..."} or {"field": "message", ...}.
 */
export function getErrorMessage(error: unknown, fallback: string): string {
  if (!axios.isAxiosError(error)) {
    return fallback
  }

  if (!error.response) {
    if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT') {
      return 'The server took too long to respond. Please try again.'
    }
    if (error.code === 'ERR_CANCELED') {
      return fallback
    }
    return 'Cannot reach the server. Is the backend running on port 8080?'
  }

  const data: unknown = error.response.data
  if (data && typeof data === 'object') {
    const record = data as Record<string, unknown>
    if (typeof record.error === 'string') {
      return record.error
    }
    const messages = Object.values(record).filter((value): value is string => typeof value === 'string')
    if (messages.length > 0) {
      return messages.join(' ')
    }
  }

  if (error.response.status === 401) {
    return 'Your session has expired. Please log in again.'
  }
  if (error.response.status === 403) {
    return 'You do not have permission to do this.'
  }
  if (error.response.status >= 500) {
    return 'The server could not complete the request. Please try again.'
  }

  return fallback
}
