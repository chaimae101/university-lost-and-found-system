import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import type { AuthUser } from '../types/api'
import { ApiError, api, ensureCsrf } from '../lib/api'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<AuthUser | null>(null)
  const ready = ref(false)
  let bootstrapPromise: Promise<void> | null = null

  const isAuthenticated = computed(() => user.value !== null)
  const isAdmin = computed(() => user.value?.roles.includes('ADMIN') ?? false)
  const isStaff = computed(() => user.value?.roles.includes('STAFF') ?? false)
  const isStaffOrAdmin = computed(() => isAdmin.value || isStaff.value)
  const displayName = computed(() => user.value?.displayName ?? 'Guest')

  /** Drop any cached identity, e.g. after the session expires or logout. */
  function clearSession(): void {
    user.value = null
    ready.value = true
  }

  async function bootstrap(): Promise<void> {
    if (ready.value) return
    if (bootstrapPromise) return bootstrapPromise
    bootstrapPromise = (async () => {
      try {
        await ensureCsrf()
        const { data } = await api.get<AuthUser>('/api/v1/users/me')
        user.value = data
        ready.value = true
      } catch (caught) {
        user.value = null
        // A 401 is a definitive "not signed in" answer. Network or server
        // failures leave `ready` false so the next navigation can retry.
        if (caught instanceof ApiError && caught.status === 401) {
          ready.value = true
        }
      } finally {
        bootstrapPromise = null
      }
    })()
    return bootstrapPromise
  }

  async function login(email: string, password: string): Promise<void> {
    await ensureCsrf()
    const { data } = await api.post<AuthUser>('/api/v1/auth/login', {
      email,
      password,
    })
    user.value = data
    ready.value = true
  }

  async function register(
    email: string,
    displayName: string,
    password: string,
    universityId?: string,
    affiliationType?: string,
    department?: string,
  ): Promise<void> {
    await ensureCsrf()
    await api.post('/api/v1/auth/register', {
      email,
      displayName,
      password,
      universityId: universityId || null,
      affiliationType: affiliationType || 'STUDENT',
      department: department || null,
    })
    await login(email, password)
  }

  async function updateProfile(payload: {
    displayName: string
    universityId: string | null
    affiliationType: string
    department: string | null
  }): Promise<void> {
    await ensureCsrf()
    const { data } = await api.put<AuthUser>('/api/v1/users/me', payload)
    user.value = data
  }

  async function logout(): Promise<void> {
    try {
      await ensureCsrf()
      await api.post('/api/v1/auth/logout')
    } finally {
      clearSession()
    }
  }

  async function refresh(): Promise<void> {
    const { data } = await api.get<AuthUser>('/api/v1/users/me')
    user.value = data
    ready.value = true
  }

  return {
    user,
    ready,
    isAuthenticated,
    isAdmin,
    isStaff,
    isStaffOrAdmin,
    displayName,
    clearSession,
    bootstrap,
    login,
    register,
    updateProfile,
    logout,
    refresh,
  }
})
