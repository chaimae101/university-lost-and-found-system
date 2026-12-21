<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { BadgeCheck, LockKeyhole, Save } from '@lucide/vue'
import AccountTabs from '../components/AccountTabs.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { errorMessage } from '../lib/api'
import { humanize } from '../lib/format'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'

const auth = useAuthStore()
const toasts = useToastStore()
const form = reactive({
  displayName: '',
  universityId: '',
  affiliationType: 'STUDENT',
  department: '',
})
const saving = ref(false)
const error = ref('')

const user = computed(() => auth.user)
const verificationNote = computed(
  () =>
    user.value?.verificationNote ??
    'Your university affiliation is not verified yet. An admin can review it. Entering an ID alone does not verify your account.',
)

function fillForm(): void {
  if (!user.value) return
  form.displayName = user.value.displayName
  form.universityId = user.value.universityId ?? ''
  form.affiliationType = user.value.affiliationType ?? 'STUDENT'
  form.department = user.value.department ?? ''
}

async function save(): Promise<void> {
  error.value = ''
  if (!form.displayName.trim()) {
    error.value = 'Display name is required.'
    return
  }
  saving.value = true
  try {
    await auth.updateProfile({
      displayName: form.displayName.trim(),
      universityId: form.universityId.trim() || null,
      affiliationType: form.affiliationType,
      department: form.department.trim() || null,
    })
    fillForm()
    toasts.push('Profile updated.', 'success')
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  await auth.bootstrap()
  fillForm()
})
</script>

<template>
  <div class="account-view">
    <PageHeader
      eyebrow="My desk"
      title="Profile and university details"
      description="Your university ID is private. It is never shown in public reports or on item cards."
    />
    <AccountTabs />

    <div v-if="user" class="profile-layout">
      <section class="panel">
        <div class="profile-heading">
          <div class="profile-avatar" aria-hidden="true">
            {{ user.displayName.slice(0, 1).toUpperCase() }}
          </div>
          <div>
            <h2>{{ user.displayName }}</h2>
            <p class="muted">{{ user.email }}</p>
            <div class="button-row profile-badges">
              <StatusBadge :status="user.accountStatus" />
              <StatusBadge :status="user.affiliationStatus" />
              <span v-for="role in user.roles" :key="role" class="chip">{{ humanize(role) }}</span>
            </div>
          </div>
        </div>

        <div class="notice notice-info verification-note">
          <BadgeCheck :size="18" aria-hidden="true" />
          <span>{{ verificationNote }}</span>
        </div>

        <form class="stack-form" @submit.prevent="save">
          <label>
            <span>Display name</span>
            <input v-model="form.displayName" type="text" maxlength="120" required />
          </label>
          <div class="form-grid two">
            <label>
              <span>Affiliation</span>
              <select v-model="form.affiliationType">
                <option value="STUDENT">Student</option>
                <option value="TEACHER">Teacher</option>
                <option value="STAFF">University staff</option>
                <option value="OTHER">Other / prefer not to say</option>
              </select>
            </label>
            <label>
              <span>University ID (student or staff ID)</span>
              <input
                v-model="form.universityId"
                type="text"
                maxlength="64"
                autocomplete="off"
                placeholder="Private, not shown publicly"
              />
            </label>
          </div>
          <label>
            <span>Department or school <span class="optional-label">optional</span></span>
            <input v-model="form.department" type="text" maxlength="160" />
          </label>
          <p class="privacy-stamp">
            <LockKeyhole :size="15" aria-hidden="true" />
            If you change your university ID or affiliation, your verification status goes back to unverified.
          </p>
          <ErrorNotice v-if="error" :message="error" />
          <button class="button button-primary" type="submit" :disabled="saving">
            <Save :size="16" aria-hidden="true" />
            {{ saving ? 'Saving…' : 'Save profile' }}
          </button>
        </form>
      </section>

      <aside class="panel quiet-panel">
        <p class="eyebrow">Verification</p>
        <h2>How affiliation checks work</h2>
        <ul class="plain-list">
          <li>Entering a student or staff ID does not verify your account automatically.</li>
          <li>An admin can review your affiliation and mark it as verified or rejected.</li>
          <li>If the university offers it later, a university email address or single sign-on could replace manual review.</li>
          <li>This is a course project, so it does not check any official university database.</li>
        </ul>
        <p class="view-footnote">
          <LockKeyhole :size="15" aria-hidden="true" />
          Public reports never show your university ID, department, or verification note.
        </p>
      </aside>
    </div>
  </div>
</template>
