<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, KeyRound, ShieldCheck, Sparkles } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import { errorMessage } from '../lib/api'
import { useAuthStore } from '../stores/auth'
import heroLibrary from '../assets/photos/hero-library.webp'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const email = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

const nextPath = computed(() => {
  const next = route.query.next
  return typeof next === 'string' && next.startsWith('/') ? next : '/me/reports'
})

async function submit(): Promise<void> {
  error.value = ''
  if (!email.value.trim() || !password.value) {
    error.value = 'Enter your email and password.'
    return
  }
  loading.value = true
  try {
    await auth.login(email.value.trim(), password.value)
    await router.push(nextPath.value)
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-view">
    <section class="auth-card">
      <p class="eyebrow">Sign in</p>
      <h1>Welcome<br />back.</h1>
      <p class="auth-lede">
        Check your reports, private claims, possible matches, and handover appointments.
        Everything is right where you left it.
      </p>
      <form class="stack-form" @submit.prevent="submit">
        <label>
          <span>Email address</span>
          <input v-model="email" type="email" autocomplete="email" required />
        </label>
        <label>
          <span>Password</span>
          <input v-model="password" type="password" autocomplete="current-password" required />
        </label>
        <ErrorNotice v-if="error" :message="error" />
        <button class="button button-primary button-wide" type="submit" :disabled="loading">
          <KeyRound :size="17" aria-hidden="true" />
          {{ loading ? 'Signing in…' : 'Sign in' }}
        </button>
      </form>
      <p class="auth-switch">
        New here?
        <RouterLink :to="{ name: 'register', query: route.query }">Create an account</RouterLink>
      </p>
    </section>

    <aside class="auth-aside">
      <img class="auth-aside-photo" :src="heroLibrary" alt="University students studying together in a library" />
      <p class="eyebrow">Why use The Found Desk</p>
      <h2>Private claims.<br />Possible matches.<br />Recorded handovers.</h2>
      <p>
        The Found Desk keeps public reports separate from private proof of ownership. You can
        search freely without exposing anything that should stay private.
      </p>
      <ul class="plain-list">
        <li><ShieldCheck :size="14" aria-hidden="true" /> Private proof of ownership</li>
        <li><Sparkles :size="14" aria-hidden="true" /> Possible matches with reasons</li>
        <li><ArrowRight :size="14" aria-hidden="true" /> Handovers recorded in person</li>
      </ul>
      <RouterLink class="text-link inline-link" :to="{ name: 'home' }">
        Keep browsing without signing in
        <ArrowRight :size="15" aria-hidden="true" />
      </RouterLink>
    </aside>
  </div>
</template>
