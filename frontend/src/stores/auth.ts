import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import type { AuthUser } from '../types/api'
import { api, ensureCsrf } from '../lib/api'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<AuthUser | null>(null)
  const ready = ref(false)
  let bootstrapPromise: Promise<void> | null = null

  const isAuthenticated = computed(() => user.value !== null)
  const isAdmin = computed(() => user.value?.roles.includes('ADMIN') ?? false)
  const isStaff = computed(() => user.value?.roles.includes('STAFF') ?? false)
  const isStaffOrAdmin = computed(() => isAdmin.value || isStaff.value)
  const displayName = computed(() => user.value?.displayName ?? 'Guest')

  async function bootstrap(): Promise<void> {
    if (ready.value) return
    if (bootstrapPromise) return bootstrapPromise
    bootstrapPromise = (async () => {
      try {
        await ensureCsrf()
        const { data } = await api.get<AuthUser>('/api/v1/users/me')
        user.value = data
      } catch {
        user.value = null
      } finally {
        ready.value = true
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
      user.value = null
    }
  }

  async function refresh(): Promise<void> {
    const { data } = await api.get<AuthUser>('/api/v1/users/me')
    user.value = data
  }

  return {
    user,
    ready,
    isAuthenticated,
    isAdmin,
    isStaff,
    isStaffOrAdmin,
    displayName,
    bootstrap,
    login,
    register,
    updateProfile,
    logout,
    refresh,
  }
})
