import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, api } from '../lib/api'
import { useAuthStore } from '../stores/auth'
import type { AuthUser } from '../types/api'

const user: AuthUser = {
  userId: 7,
  email: 'ada@example.edu',
  displayName: 'Ada Lovelace',
  universityId: 'U-7',
  affiliationType: 'STUDENT',
  department: 'Computer Science',
  affiliationStatus: 'VERIFIED',
  verificationNote: null,
  verifiedBy: null,
  verifiedAt: null,
  accountStatus: 'ACTIVE',
  roles: ['USER'],
}

type MeHandler = () => Promise<{ data: AuthUser }>

function mockGet(me: MeHandler) {
  return vi.spyOn(api, 'get').mockImplementation((url: string) => {
    if (url === '/api/v1/auth/csrf') return Promise.resolve({ data: {} }) as never
    if (url === '/api/v1/users/me') return me() as never
    return Promise.reject(new Error(`Unexpected GET ${url}`)) as never
  })
}

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
  })

  it('bootstraps the signed-in user and computes role flags', async () => {
    const getSpy = mockGet(() => Promise.resolve({ data: user }))
    const auth = useAuthStore()
    await auth.bootstrap()
    expect(auth.ready).toBe(true)
    expect(auth.isAuthenticated).toBe(true)
    expect(auth.isAdmin).toBe(false)
    expect(auth.isStaff).toBe(false)
    expect(auth.displayName).toBe('Ada Lovelace')
    expect(auth.user?.email).toBe('ada@example.edu')
    expect(getSpy).toHaveBeenCalledWith('/api/v1/auth/csrf')
    expect(getSpy).toHaveBeenCalledWith('/api/v1/users/me')
  })

  it('caches a definitive 401 as signed out without repeatedly calling the API', async () => {
    const getSpy = mockGet(() =>
      Promise.reject(new ApiError(401, 'UNAUTHORIZED', 'Authentication is required.')),
    )
    const auth = useAuthStore()
    await auth.bootstrap()
    expect(auth.ready).toBe(true)
    expect(auth.isAuthenticated).toBe(false)
    const callsAfterFirst = getSpy.mock.calls.filter(([url]) => url === '/api/v1/users/me').length
    await auth.bootstrap()
    expect(getSpy.mock.calls.filter(([url]) => url === '/api/v1/users/me').length).toBe(callsAfterFirst)
  })

  it('leaves bootstrap retryable after a network failure', async () => {
    let attempt = 0
    mockGet(() => {
      attempt += 1
      return attempt === 1
        ? Promise.reject(new ApiError(0, 'REQUEST_FAILED', "We can't reach the server."))
        : Promise.resolve({ data: user })
    })
    const auth = useAuthStore()
    await auth.bootstrap()
    expect(auth.ready).toBe(false)
    expect(auth.isAuthenticated).toBe(false)
    await auth.bootstrap()
    expect(auth.ready).toBe(true)
    expect(auth.isAuthenticated).toBe(true)
  })

  it('shares one in-flight bootstrap request', async () => {
    const me = vi.fn(() => Promise.resolve({ data: user }))
    mockGet(me)
    const auth = useAuthStore()
    await Promise.all([auth.bootstrap(), auth.bootstrap()])
    expect(me).toHaveBeenCalledTimes(1)
  })

  it('clears stale authentication state on clearSession', async () => {
    mockGet(() => Promise.resolve({ data: user }))
    const auth = useAuthStore()
    await auth.bootstrap()
    expect(auth.isAuthenticated).toBe(true)
    auth.clearSession()
    expect(auth.isAuthenticated).toBe(false)
    expect(auth.user).toBeNull()
    expect(auth.ready).toBe(true)
  })

  it('logs in and clears the session on logout even when the request fails', async () => {
    mockGet(() => Promise.resolve({ data: user }))
    const postSpy = vi
      .spyOn(api, 'post')
      .mockResolvedValueOnce({ data: user } as never)
      .mockRejectedValueOnce(new ApiError(0, 'REQUEST_FAILED', 'offline'))
    const auth = useAuthStore()
    await auth.login('ada@example.edu', 'secret')
    expect(postSpy).toHaveBeenCalledWith('/api/v1/auth/login', {
      email: 'ada@example.edu',
      password: 'secret',
    })
    expect(auth.isAuthenticated).toBe(true)
    await expect(auth.logout()).rejects.toBeInstanceOf(ApiError)
    expect(auth.isAuthenticated).toBe(false)
    expect(auth.ready).toBe(true)
  })
})
