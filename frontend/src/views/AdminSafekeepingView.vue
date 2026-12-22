<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Archive, RefreshCw, ShieldCheck } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import CustodyPanel from '../components/CustodyPanel.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import PageHeader from '../components/PageHeader.vue'
import { api, errorMessage } from '../lib/api'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
import type { SafekeepingDetails, SafekeepingSettings } from '../types/api'

const route = useRoute()
const auth = useAuthStore()
const toasts = useToastStore()

const settings = ref<SafekeepingSettings | null>(null)
const settingsForm = reactive({ valuableGuidance: '', contactInstructions: '' })
const settingsError = ref('')
const settingsSaving = ref(false)

async function loadSettings(): Promise<void> {
  if (!auth.isAdmin) return
  try {
    const { data } = await api.get<SafekeepingSettings>('/api/v1/admin/safekeeping/settings')
    settings.value = data
    settingsForm.valuableGuidance = data.valuableGuidance
    settingsForm.contactInstructions = data.contactInstructions
  } catch {
    // Settings are admin-only; staff can still use the custody workflow.
  }
}

async function saveSettings(): Promise<void> {
  settingsError.value = ''
  settingsSaving.value = true
  try {
    const { data } = await api.put<SafekeepingSettings>('/api/v1/admin/safekeeping/settings', {
      valuableGuidance: settingsForm.valuableGuidance.trim(),
      contactInstructions: settingsForm.contactInstructions.trim(),
    })
    settings.value = data
    toasts.push('Guidance saved.', 'success')
  } catch (caught) {
    settingsError.value = errorMessage(caught)
  } finally {
    settingsSaving.value = false
  }
}

const reportId = ref(route.query.reportId ? String(route.query.reportId) : '')
const activeReportId = ref<number | null>(null)
const lookupError = ref('')

function openCustodyRecord(): void {
  lookupError.value = ''
  const parsed = Number(reportId.value)
  if (!Number.isSafeInteger(parsed) || parsed < 1) {
    lookupError.value = 'Enter a valid found report ID to open its custody record.'
    activeReportId.value = null
    return
  }
  activeReportId.value = parsed
}

function onCustodyUpdated(_details: SafekeepingDetails): void {
  // The shared custody panel keeps its own current state after every change.
}

onMounted(async () => {
  await loadSettings()
  if (reportId.value) openCustodyRecord()
})
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Safekeeping and custody"
      description="Track where a found item is physically kept and who is responsible for it. Custody changes do not edit the original report or interrupt an active claim; availability follows the claim and handover workflow."
    />
    <AdminTabs />

    <section v-if="auth.isAdmin && settings" class="panel settings-banner">
      <div class="chart-panel-heading">
        <div>
          <p class="eyebrow">Valuable items</p>
          <h2>Guidance for finders</h2>
        </div>
        <ShieldCheck :size="22" aria-hidden="true" />
      </div>
      <p class="muted">
        Finders see this guidance when they mark a found item as valuable. Adjust the wording to
        match the university's current procedure for valuable items.
      </p>
      <form class="stack-form" @submit.prevent="saveSettings">
        <label>
          <span>Guidance for finders</span>
          <textarea v-model="settingsForm.valuableGuidance" rows="3" maxlength="1000" />
        </label>
        <label>
          <span>Contact and collection instructions</span>
          <textarea v-model="settingsForm.contactInstructions" rows="3" maxlength="1000" />
        </label>
        <ErrorNotice v-if="settingsError" :message="settingsError" />
        <button class="button button-secondary button-compact" type="submit" :disabled="settingsSaving">
          {{ settingsSaving ? 'Saving…' : 'Save guidance' }}
        </button>
      </form>
    </section>

    <div class="lookup-bar">
      <label>
        <span>Found report ID</span>
        <input v-model="reportId" type="number" min="1" placeholder="e.g. 42" @keyup.enter="openCustodyRecord" />
      </label>
      <button class="button button-primary" type="button" @click="openCustodyRecord">
        <Archive :size="16" aria-hidden="true" /> Open custody record
      </button>
    </div>

    <ErrorNotice v-if="lookupError" :message="lookupError" />

    <CustodyPanel
      v-if="activeReportId"
      :key="activeReportId"
      :report-id="activeReportId"
      @updated="onCustodyUpdated"
    />

    <section v-if="!activeReportId" class="panel quiet-panel">
      <div class="chart-panel-heading">
        <div>
          <p class="eyebrow">Getting started</p>
          <h2>Open a found item's custody record</h2>
        </div>
        <RefreshCw :size="20" aria-hidden="true" />
      </div>
      <p class="muted">
        Enter the report number of a found item to view its current custody location, record a
        move or handover to another custodian, and review its availability and audit history.
      </p>
    </section>
  </div>
</template>
