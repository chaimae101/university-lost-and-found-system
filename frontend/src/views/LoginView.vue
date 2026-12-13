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
      <p class="eyebrow">Return to the desk</p>
      <h1>Good to see<br />you again.</h1>
      <p class="auth-lede">
        Pick up your reports, private claims, match suggestions, and collection appointments.
        Everything is waiting where you left it.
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
          {{ loading ? 'Signing in…' : 'Sign in to my desk' }}
        </button>
      </form>
      <p class="auth-switch">
        New to the desk?
        <RouterLink :to="{ name: 'register', query: route.query }">Create an account</RouterLink>
      </p>
    </section>

    <aside class="auth-aside">
      <img class="auth-aside-photo" :src="heroLibrary" alt="University students working together in a library" />
      <p class="eyebrow">A quieter way to recover</p>
      <h2>Private claims.<br />Explainable matches.<br />Documented handovers.</h2>
      <p>
        The Found Desk keeps public notices and private ownership evidence separate, so the
        campus can search freely without exposing what should stay confidential.
      </p>
      <ul class="plain-list">
        <li><ShieldCheck :size="14" aria-hidden="true" /> Private ownership evidence</li>
        <li><Sparkles :size="14" aria-hidden="true" /> Match suggestions with reasons</li>
        <li><ArrowRight :size="14" aria-hidden="true" /> Collection recorded in person</li>
      </ul>
      <RouterLink class="text-link inline-link" :to="{ name: 'home' }">
        Continue browsing without signing in
        <ArrowRight :size="15" aria-hidden="true" />
      </RouterLink>
    </aside>
  </div>
</template>
