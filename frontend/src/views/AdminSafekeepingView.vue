<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Archive, RefreshCw, ShieldCheck } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize, localInputToUtc } from '../lib/format'
import { useAuthStore } from '../stores/auth'
import { useReferenceStore } from '../stores/reference'
import { useToastStore } from '../stores/toast'
import type { SafekeepingDetails, SafekeepingSettings } from '../types/api'

const route = useRoute()
const auth = useAuthStore()
const reference = useReferenceStore()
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
    toasts.push('Safekeeping guidance updated.', 'success')
  } catch (caught) {
    settingsError.value = errorMessage(caught)
  } finally {
    settingsSaving.value = false
  }
}

const reportId = ref(route.query.reportId ? String(route.query.reportId) : '')
const details = ref<SafekeepingDetails | null>(null)
const loading = ref(false)
const eventLoading = ref(false)
const availabilityLoading = ref(false)
const error = ref('')
const eventError = ref('')
const availabilityError = ref('')

function localNow(): string {
  return new Date(Date.now() - new Date().getTimezoneOffset() * 60_000)
    .toISOString()
    .slice(0, 16)
}

const eventForm = reactive({
  eventType: 'DEPOSITED',
  arrangementCode: '',
  storageLocationId: '',
  custodianUserId: '',
  notes: '',
  occurredAt: localNow(),
})

const availabilityForm = reactive({
  status: 'AVAILABLE',
  reason: '',
})

const selectedArrangement = computed(() => reference.arrangement(eventForm.arrangementCode))
const storageRequired = computed(() => selectedArrangement.value?.requiresStorageLocation ?? false)

async function loadSafekeeping(): Promise<void> {
  error.value = ''
  eventError.value = ''
  availabilityError.value = ''
  if (!reportId.value) {
    error.value = 'Enter a found-report ID to open its custody record.'
    return
  }
  loading.value = true
  try {
    const { data } = await api.get<SafekeepingDetails>(
      `/api/v1/admin/found-reports/${reportId.value}/safekeeping`,
    )
    details.value = data
    availabilityForm.status =
      data.foundItemStatus === 'AVAILABLE' ? 'AWAITING_STORAGE' : 'AVAILABLE'
    if (!eventForm.arrangementCode && data.currentCustody) {
      eventForm.arrangementCode = data.currentCustody.arrangementCode
    }
  } catch (caught) {
    details.value = null
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function recordEvent(): Promise<void> {
  if (!details.value) return
  eventError.value = ''
  if (!eventForm.arrangementCode || !eventForm.occurredAt) {
    eventError.value = 'Choose an arrangement and event time.'
    return
  }
  if (storageRequired.value && !eventForm.storageLocationId) {
    eventError.value = 'This arrangement requires a storage location.'
    return
  }
  eventLoading.value = true
  try {
    const { data } = await api.post<SafekeepingDetails>(
      `/api/v1/admin/found-reports/${details.value.foundReportId}/safekeeping/events`,
      {
        eventType: eventForm.eventType,
        arrangementCode: eventForm.arrangementCode,
        storageLocationId: eventForm.storageLocationId ? Number(eventForm.storageLocationId) : null,
        custodianUserId: eventForm.custodianUserId ? Number(eventForm.custodianUserId) : null,
        notes: eventForm.notes.trim() || null,
        occurredAt: localInputToUtc(eventForm.occurredAt),
      },
    )
    details.value = data
    eventForm.notes = ''
    toasts.push('Custody event appended.', 'success')
  } catch (caught) {
    eventError.value = errorMessage(caught)
  } finally {
    eventLoading.value = false
  }
}

async function updateAvailability(): Promise<void> {
  if (!details.value) return
  availabilityError.value = ''
  availabilityLoading.value = true
  try {
    const { data } = await api.patch<SafekeepingDetails>(
      `/api/v1/admin/found-reports/${details.value.foundReportId}/safekeeping/availability`,
      {
        status: availabilityForm.status,
        reason: availabilityForm.reason.trim() || null,
      },
    )
    details.value = data
    availabilityForm.reason = ''
    toasts.push('Found-item availability updated.', 'success')
  } catch (caught) {
    availabilityError.value = errorMessage(caught)
  } finally {
    availabilityLoading.value = false
  }
}

onMounted(async () => {
  await reference.load().catch(() => undefined)
  await loadSettings()
  if (reference.arrangements.length && !eventForm.arrangementCode) {
    eventForm.arrangementCode =
      reference.arrangements.find((option) => option.code === 'FINDER_HELD')?.code ??
      reference.arrangements[0].code
  }
  if (reportId.value) await loadSafekeeping()
})
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Safekeeping &amp; custody"
      description="Append custody events and move a found item between AWAITING_STORAGE and AVAILABLE. Reservation and return are owned by claims and handovers."
    />
    <AdminTabs />

    <section v-if="auth.isAdmin && settings" class="panel settings-banner">
      <div class="chart-panel-heading">
        <div>
          <p class="eyebrow">Valuable items</p>
          <h2>Demonstration guidance</h2>
        </div>
        <ShieldCheck :size="22" aria-hidden="true" />
      </div>
      <p class="muted">
        This text is shown to finders who flag an item as valuable. It is configuration, not a claim
        that the university police or a collection procedure has been verified.
      </p>
      <form class="stack-form" @submit.prevent="saveSettings">
        <label>
          <span>Finder guidance</span>
          <textarea v-model="settingsForm.valuableGuidance" rows="3" maxlength="1000" />
        </label>
        <label>
          <span>Contact / procedure instructions</span>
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
        <span>Found-report ID</span>
        <input v-model="reportId" type="number" min="1" placeholder="e.g. 42" @keyup.enter="loadSafekeeping" />
      </label>
      <button class="button button-primary" type="button" :disabled="loading" @click="loadSafekeeping">
        <RefreshCw :size="16" aria-hidden="true" /> {{ loading ? 'Opening…' : 'Open custody record' }}
      </button>
    </div>

    <ErrorNotice v-if="error" :message="error" />

    <template v-if="details">
      <section class="panel custody-summary">
        <div>
          <p class="eyebrow">Found report no. {{ details.foundReportId }}</p>
          <h2>{{ details.reportTitle }}</h2>
          <p class="muted">
            Publication <StatusBadge :status="details.publicationStatus" /> ·
            Item <StatusBadge :status="details.foundItemStatus" />
          </p>
        </div>
        <Archive :size="30" aria-hidden="true" />
      </section>

      <div class="admin-split">
        <section class="panel">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">Current arrangement</p>
              <h2>Latest custody event</h2>
            </div>
            <ShieldCheck :size="22" aria-hidden="true" />
          </div>
          <template v-if="details.currentCustody">
            <dl class="detail-list">
              <div>
                <dt>Arrangement</dt>
                <dd>{{ details.currentCustody.arrangementName }}</dd>
              </div>
              <div>
                <dt>Location</dt>
                <dd>{{ details.currentCustody.storageLocationName || 'No storage location' }}</dd>
              </div>
              <div>
                <dt>Custodian</dt>
                <dd>{{ details.currentCustody.custodianDisplayName || 'No custodian' }}</dd>
              </div>
              <div>
                <dt>Recorded</dt>
                <dd>{{ formatDateTime(details.currentCustody.occurredAt) }}</dd>
              </div>
              <div v-if="details.currentCustody.notes">
                <dt>Notes</dt>
                <dd>{{ details.currentCustody.notes }}</dd>
              </div>
            </dl>
          </template>
          <p v-else class="muted">No custody history yet. Append the first deposit event.</p>

          <h3 class="drawer-subheading">Append a custody event</h3>
          <form class="stack-form" @submit.prevent="recordEvent">
            <div class="form-grid two">
              <label>
                <span>Event type</span>
                <select v-model="eventForm.eventType">
                  <option value="DEPOSITED">Deposited</option>
                  <option value="TRANSFERRED">Transferred</option>
                </select>
              </label>
              <label>
                <span>Occurred at</span>
                <input v-model="eventForm.occurredAt" type="datetime-local" required />
              </label>
            </div>
            <label>
              <span>Arrangement</span>
              <select v-model="eventForm.arrangementCode" required>
                <option v-for="arrangement in reference.arrangements" :key="arrangement.code" :value="arrangement.code">
                  {{ arrangement.displayName }}
                </option>
              </select>
              <small v-if="selectedArrangement">{{ selectedArrangement.instructions }}</small>
            </label>
            <div class="form-grid two">
              <label>
                <span>Storage location {{ storageRequired ? '(required)' : '(optional)' }}</span>
                <select v-model="eventForm.storageLocationId">
                  <option value="">No storage location</option>
                  <option
                    v-for="location in reference.storageLocations"
                    :key="location.storageLocationId"
                    :value="String(location.storageLocationId)"
                  >
                    {{ location.displayName }}
                  </option>
                </select>
              </label>
              <label>
                <span>Custodian user ID (optional)</span>
                <input v-model="eventForm.custodianUserId" type="number" min="1" placeholder="Numeric user ID" />
              </label>
            </div>
            <label>
              <span>Notes</span>
              <textarea v-model="eventForm.notes" rows="2" maxlength="1000" />
            </label>
            <ErrorNotice v-if="eventError" :message="eventError" />
            <button class="button button-primary" type="submit" :disabled="eventLoading">
              {{ eventLoading ? 'Appending…' : 'Append custody event' }}
            </button>
          </form>
        </section>

        <div class="admin-stack">
          <section class="panel">
            <p class="eyebrow">Availability</p>
            <h2>Move found item</h2>
            <p class="muted">
              Only AWAITING_STORAGE and AVAILABLE can be set here. Approval reserves the item and
              handover completion returns it.
            </p>
            <form class="stack-form" @submit.prevent="updateAvailability">
              <label>
                <span>Target availability</span>
                <select v-model="availabilityForm.status">
                  <option value="AVAILABLE">Available</option>
                  <option value="AWAITING_STORAGE">Awaiting storage</option>
                </select>
              </label>
              <label>
                <span>Reason</span>
                <textarea v-model="availabilityForm.reason" rows="2" maxlength="500" />
              </label>
              <ErrorNotice v-if="availabilityError" :message="availabilityError" />
              <button class="button button-secondary" type="submit" :disabled="availabilityLoading">
                {{ availabilityLoading ? 'Saving…' : 'Update availability' }}
              </button>
            </form>
          </section>

          <section class="panel">
            <p class="eyebrow">History</p>
            <h2>Custody timeline</h2>
            <ol class="timeline">
              <li v-for="event in details.custodyHistory" :key="event.custodyEventId">
                <span class="timeline-dot" aria-hidden="true" />
                <div>
                  <strong>{{ humanize(event.eventType) }} · {{ event.arrangementName }}</strong>
                  <p class="muted">{{ formatDateTime(event.occurredAt) }}</p>
                  <p v-if="event.notes">{{ event.notes }}</p>
                </div>
              </li>
            </ol>
            <h3 class="drawer-subheading">Availability history</h3>
            <ol class="timeline">
              <li v-for="entry in details.availabilityHistory" :key="entry.historyId">
                <span class="timeline-dot" aria-hidden="true" />
                <div>
                  <strong>{{ humanize(entry.toState) }}</strong>
                  <p class="muted">{{ formatDateTime(entry.changedAt) }}</p>
                  <p v-if="entry.reason">{{ entry.reason }}</p>
                </div>
              </li>
            </ol>
          </section>
        </div>
      </div>
    </template>
  </div>
</template>
