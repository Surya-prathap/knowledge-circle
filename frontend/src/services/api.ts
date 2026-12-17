import axios from 'axios'

/**
 * Base URL of the Spring Boot backend.
 * Every call made with this instance starts with this path.
 */
export const API_BASE_URL = 'http://localhost:8080/api'

/**
 * Key used in sessionStorage. The token lives while the tab is open.
 */
const TOKEN_KEY = 'kc_access_token'

export function getToken(): string | null {
  return sessionStorage.getItem(TOKEN_KEY)
}

export function saveToken(token: string): void {
  sessionStorage.setItem(TOKEN_KEY, token)
}

export function clearToken(): void {
  sessionStorage.removeItem(TOKEN_KEY)
}

/**
 * One shared Axios instance for the whole app.
 * timeout: stop waiting after 5 seconds, so the page does not hang.
 */
const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 5000,
  // Do not set a default Content-Type here. Axios sets application/json for plain
  // objects, and lets the browser set multipart/form-data with its boundary for FormData.
  // A fixed application/json default makes axios turn FormData into JSON.
})

/**
 * Adds "Authorization: Bearer <token>" to every request when a token is stored.
 * The backend JWT filter reads this header.
 */
api.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/** Shape of the JSON that GET /api/health returns. */
export interface HealthResponse {
  status: string
  message: string
  timestamp: string
}

/**
 * Calls GET /health on the backend and returns the JSON body.
 * Throws an error if the backend is down or answers with an error code.
 */
export async function checkHealth(): Promise<HealthResponse> {
  const response = await api.get<HealthResponse>('/health')
  return response.data
}

export default api
