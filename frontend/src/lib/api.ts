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

type UnauthorizedHandler = () => void
let unauthorizedHandler: UnauthorizedHandler | null = null

/**
 * Register the callback invoked when an authenticated request returns 401.
 * The router wires this to clear the auth store and send the user to login.
 */
export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler
}

const PUBLIC_AUTH_PATHS = ['/api/v1/auth/login', '/api/v1/auth/csrf']

export const api = axios.create({
  // The SPA is always served from the same origin as /api: the Vite dev proxy
  // in development and a reverse proxy in production. Same-origin requests let
  // the browser send the HttpOnly JWT cookie and let Axios read the XSRF-TOKEN
  // cookie and mirror it into the X-XSRF-TOKEN header on mutations.
  withCredentials: true,
  withXSRFToken: true,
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
      const url = error.config?.url ?? ''
      if (status === 401 && !PUBLIC_AUTH_PATHS.some((path) => url.startsWith(path))) {
        unauthorizedHandler?.()
      }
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
