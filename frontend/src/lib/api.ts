import axios from 'axios'

export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '',
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  headers: { Accept: 'application/json' },
})

api.interceptors.response.use(
  (response) => response,
  (error) => {
    if (axios.isAxiosError(error)) {
      const status = error.response?.status ?? 0
      const payload = error.response?.data as
        | { code?: string; message?: string }
        | undefined
      return Promise.reject(
        new ApiError(
          status,
          payload?.code ?? 'REQUEST_FAILED',
          payload?.message ??
            (status === 0
              ? "We can't reach the server. Check your connection and try again."
              : 'Something went wrong. Please try again.'),
        ),
      )
    }
    return Promise.reject(error)
  },
)

export async function ensureCsrf(): Promise<void> {
  await api.get('/api/v1/auth/csrf')
}

export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) {
    return error.message
  }
  if (error instanceof Error) {
    return error.message
  }
  return 'Something went wrong. Please try again.'
}
