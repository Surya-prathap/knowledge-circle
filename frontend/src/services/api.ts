import axios from 'axios'

/**
 * Base URL of the Spring Boot backend.
 * Every call made with this instance starts with this path.
 */
export const API_BASE_URL = 'http://localhost:8080/api'

/**
 * One shared Axios instance for the whole app.
 * timeout: stop waiting after 5 seconds, so the page does not hang.
 */
const api = axios.create({
  baseURL: API_BASE_URL,
  timeout: 5000,
  headers: {
    'Content-Type': 'application/json',
  },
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
