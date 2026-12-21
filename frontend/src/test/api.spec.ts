import { AxiosError } from 'axios'
import type { AxiosAdapter, InternalAxiosRequestConfig } from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, api, errorMessage, setUnauthorizedHandler } from '../lib/api'

function failingAdapter(status: number | null, data?: unknown): AxiosAdapter {
  return async (config) => {
    const requestConfig = config as InternalAxiosRequestConfig
    if (status === null) {
      throw new AxiosError('Network Error', 'ERR_NETWORK', requestConfig)
    }
    throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', requestConfig, null, {
      status,
      statusText: 'Error',
      headers: {},
      config: requestConfig,
      data,
    })
  }
}

describe('api client configuration', () => {
  it('is same-origin with credentials and CSRF header mirroring enabled', () => {
    expect(api.defaults.baseURL ?? '').toBe('')
    expect(api.defaults.withCredentials).toBe(true)
    expect(api.defaults.withXSRFToken).toBe(true)
    expect(api.defaults.xsrfCookieName).toBe('XSRF-TOKEN')
    expect(api.defaults.xsrfHeaderName).toBe('X-XSRF-TOKEN')
  })
})

describe('api error normalization', () => {
  afterEach(() => setUnauthorizedHandler(null))

  it('turns an HTTP error payload into an ApiError', async () => {
    await expect(
      api.get('/api/v1/reports', {
        adapter: failingAdapter(409, { code: 'CONFLICT', message: 'Report changed.' }),
      }),
    ).rejects.toMatchObject({
      name: 'ApiError',
      status: 409,
      code: 'CONFLICT',
      message: 'Report changed.',
    })
  })

  it('shows a connection message when the server cannot be reached', async () => {
    const error = await api
      .get('/api/v1/reports', { adapter: failingAdapter(null) })
      .catch((caught: unknown) => caught)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(0)
    expect((error as ApiError).message).toContain("can't reach the server")
    expect(errorMessage(error)).toBe((error as ApiError).message)
  })

  it('falls back to a generic message for errors without an API payload', async () => {
    const error = (await api
      .get('/api/v1/reports', { adapter: failingAdapter(500) })
      .catch((caught: unknown) => caught)) as ApiError
    expect(error.status).toBe(500)
    expect(error.code).toBe('REQUEST_FAILED')
    expect(error.message).toBe('Something went wrong. Please try again.')
  })

  it('notifies the unauthorized handler on 401 for protected calls', async () => {
    const handler = vi.fn()
    setUnauthorizedHandler(handler)
    await api
      .get('/api/v1/users/me', {
        adapter: failingAdapter(401, { code: 'UNAUTHORIZED', message: 'Authentication is required.' }),
      })
      .catch(() => undefined)
    expect(handler).toHaveBeenCalledTimes(1)
  })

  it('does not notify the handler for login, csrf, forbidden, or server errors', async () => {
    const handler = vi.fn()
    setUnauthorizedHandler(handler)
    await api
      .post('/api/v1/auth/login', {}, {
        adapter: failingAdapter(401, { code: 'UNAUTHORIZED', message: 'Bad credentials.' }),
      })
      .catch(() => undefined)
    await api.get('/api/v1/auth/csrf', { adapter: failingAdapter(401) }).catch(() => undefined)
    await api
      .get('/api/v1/reports', { adapter: failingAdapter(403, { code: 'FORBIDDEN', message: 'No.' }) })
      .catch(() => undefined)
    await api.get('/api/v1/reports', { adapter: failingAdapter(500) }).catch(() => undefined)
    expect(handler).not.toHaveBeenCalled()
  })

  it('passes non-Axios errors through unchanged', async () => {
    const adapter: AxiosAdapter = async () => {
      throw new TypeError('boom')
    }
    await expect(api.get('/api/v1/reports', { adapter })).rejects.toBeInstanceOf(TypeError)
  })

  it('returns readable messages for plain errors and unknown values', () => {
    expect(errorMessage(new Error('plain failure'))).toBe('plain failure')
    expect(errorMessage('unexpected')).toBe('Something went wrong. Please try again.')
  })
})
