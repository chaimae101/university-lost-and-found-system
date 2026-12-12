<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, KeyRound } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import { errorMessage } from '../lib/api'
import { useAuthStore } from '../stores/auth'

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
      <h1>Sign in</h1>
      <p class="auth-lede">
        Pick up your reports, private claims, match suggestions, and collection appointments.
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
        New to the desk?
        <RouterLink :to="{ name: 'register', query: route.query }">Create an account</RouterLink>
      </p>
    </section>

    <aside class="auth-aside">
      <img class="auth-illustration" src="../assets/hero-desk.svg" alt="" aria-hidden="true" />
      <p class="eyebrow">A quieter way to recover</p>
      <h2>Private claims.<br />Explainable matches.<br />Documented handovers.</h2>
      <p>
        The Found Desk keeps public notices and private ownership evidence separate, so the
        campus can search freely without exposing what should stay confidential.
      </p>
      <RouterLink class="text-link inline-link" :to="{ name: 'home' }">
        Continue browsing without signing in
        <ArrowRight :size="15" aria-hidden="true" />
      </RouterLink>
    </aside>
  </div>
</template>
