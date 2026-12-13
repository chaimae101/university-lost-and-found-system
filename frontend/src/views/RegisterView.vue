<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight, ShieldCheck, Sparkles, UserRoundPlus } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import { errorMessage } from '../lib/api'
import { useAuthStore } from '../stores/auth'
import heroCampus from '../assets/photos/hero-campus.webp'

const auth = useAuthStore()
const router = useRouter()

const displayName = ref('')
const email = ref('')
const password = ref('')
const confirmPassword = ref('')
const universityId = ref('')
const affiliationType = ref('STUDENT')
const department = ref('')
const loading = ref(false)
const error = ref('')

async function submit(): Promise<void> {
  error.value = ''
  if (!displayName.value.trim() || !email.value.trim() || !password.value) {
    error.value = 'Complete your name, email, and password.'
    return
  }
  if (password.value.length < 12) {
    error.value = 'Choose a password with at least 12 characters.'
    return
  }
  if (password.value !== confirmPassword.value) {
    error.value = 'The two passwords do not match.'
    return
  }
  loading.value = true
  try {
    await auth.register(
      email.value.trim(),
      displayName.value.trim(),
      password.value,
      universityId.value.trim() || undefined,
      affiliationType.value,
      department.value.trim() || undefined,
    )
    await router.push({ name: 'my-reports' })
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
      <p class="eyebrow">Open a desk account</p>
      <h1>Join the<br />Found Desk.</h1>
      <p class="auth-lede">
        One account covers both lost and found notices. A finder and a claimant are activities,
        not separate account types.
      </p>
      <p class="notice notice-info">
        <ShieldCheck :size="18" aria-hidden="true" />
        <span>
          Your university ID is private and is never shown in public listings. Entering an ID
          does not automatically verify your affiliation; staff review is required.
        </span>
      </p>
      <form class="stack-form" @submit.prevent="submit">
        <label>
          <span>Display name</span>
          <input v-model="displayName" type="text" autocomplete="name" maxlength="120" required />
        </label>
        <label>
          <span>Email address</span>
          <input v-model="email" type="email" autocomplete="email" required />
        </label>
        <div class="form-grid two">
          <label>
            <span>Affiliation</span>
            <select v-model="affiliationType">
              <option value="STUDENT">Student</option>
              <option value="TEACHER">Teacher</option>
              <option value="STAFF">University staff</option>
              <option value="OTHER">Other / prefer not to say</option>
            </select>
          </label>
          <label>
            <span>University ID <span class="optional-label">optional / private</span></span>
            <input v-model="universityId" type="text" maxlength="64" autocomplete="off" placeholder="Not shown publicly" />
          </label>
        </div>
        <label>
          <span>Department or school <span class="optional-label">optional</span></span>
          <input v-model="department" type="text" maxlength="160" />
        </label>
        <div class="form-grid two">
          <label>
            <span>Password</span>
            <input v-model="password" type="password" autocomplete="new-password" minlength="12" required />
            <small>At least 12 characters.</small>
          </label>
          <label>
            <span>Confirm password</span>
            <input v-model="confirmPassword" type="password" autocomplete="new-password" minlength="12" required />
          </label>
        </div>
        <ErrorNotice v-if="error" :message="error" />
        <button class="button button-primary button-wide" type="submit" :disabled="loading">
          <UserRoundPlus :size="17" aria-hidden="true" />
          {{ loading ? 'Creating account…' : 'Create my account' }}
        </button>
      </form>
      <p class="auth-switch">
        Already have an account?
        <RouterLink :to="{ name: 'login' }">Sign in</RouterLink>
      </p>
    </section>

    <aside class="auth-aside">
      <img class="auth-aside-photo" :src="heroCampus" alt="A university campus building" />
      <p class="eyebrow">Why register?</p>
      <h2>Your notices, claims, and matches in one desk drawer.</h2>
      <ul class="plain-list">
        <li><Sparkles :size="14" aria-hidden="true" /> Submit lost and found notices and track their moderation status.</li>
        <li><Sparkles :size="14" aria-hidden="true" /> Receive explainable match suggestions from public report facts.</li>
        <li><ShieldCheck :size="14" aria-hidden="true" /> Make private claims with evidence and follow each decision.</li>
        <li><ArrowRight :size="14" aria-hidden="true" /> See collection appointments and desk notifications.</li>
      </ul>
      <RouterLink class="text-link inline-link" :to="{ name: 'home' }">
        Browse the public ledger first
        <ArrowRight :size="15" aria-hidden="true" />
      </RouterLink>
    </aside>
  </div>
</template>
