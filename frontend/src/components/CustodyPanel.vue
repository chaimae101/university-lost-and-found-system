<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Archive, ArrowRight, RefreshCw, ShieldCheck } from '@lucide/vue'
import ErrorNotice from './ErrorNotice.vue'
import LoadingBlock from './LoadingBlock.vue'
import StatusBadge from './StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize, localInputToUtc } from '../lib/format'
import { useReferenceStore } from '../stores/reference'
import { useToastStore } from '../stores/toast'
import type { CustodyEvent, SafekeepingDetails } from '../types/api'

const props = withDefaults(
  defineProps<{
    reportId: number
    canEdit?: boolean
    showAvailability?: boolean
  }>(),
  { canEdit: true, showAvailability: true },
)

const emit = defineEmits<{
  (event: 'updated', details: SafekeepingDetails): void
}>()

const reference = useReferenceStore()
const toasts = useToastStore()
const details = ref<SafekeepingDetails | null>(null)
const loading = ref(true)
const error = ref('')
const eventLoading = ref(false)
const eventError = ref('')
const availabilityLoading = ref(false)
const availabilityError = ref('')

function localNow(): string {
  const now = new Date()
  const local = new Date(now.getTime() - now.getTimezoneOffset() * 60_000)
  return local.toISOString().slice(0, 19)
}

const eventForm = reactive({
  eventType: 'DEPOSITED' as 'DEPOSITED' | 'TRANSFERRED',
  arrangementCode: '',
  storageLocationId: '',
  custodianUserId: '',
  notes: '',
  occurredAt: localNow(),
})

const availabilityForm = reactive({
  status: 'AVAILABLE' as 'AVAILABLE' | 'AWAITING_STORAGE',
  reason: '',
})

const current = computed(() => details.value?.currentCustody ?? null)
const foundItemStatus = computed(() => details.value?.foundItemStatus ?? '')
const selectedArrangement = computed(() => reference.arrangement(eventForm.arrangementCode))
const storageRequired = computed(() => selectedArrangement.value?.requiresStorageLocation ?? false)
const custodianRequired = computed(() => selectedArrangement.value?.requiresCustodian ?? false)

const allowedEventTypes = computed<Array<'DEPOSITED' | 'TRANSFERRED'>>(() => {
  const status = foundItemStatus.value
  if (status === 'RETURNED') return []
  if (status === 'AWAITING_STORAGE') return ['DEPOSITED']
  if (status === 'RESERVED_FOR_COLLECTION') return ['TRANSFERRED']
  return ['DEPOSITED', 'TRANSFERRED']
})

const eventTypeLabels: Record<string, string> = {
  DEPOSITED: 'Received / deposited into safekeeping',
  TRANSFERRED: 'Moved or transferred to another location or custodian',
  REPORTED: 'Reported by the finder',
  RELEASED: 'Released',
  COLLECTED: 'Collected during handover',
}

const statusMeaning: Record<string, string> = {
  AWAITING_STORAGE:
    'The item has been reported but has not yet been placed in its designated safekeeping location. It cannot be claimed yet.',
  AVAILABLE: 'The item is stored in its designated safekeeping location and can be claimed.',
  RESERVED_FOR_COLLECTION:
    'An approved claim has reserved this item for its claimant. It is not available to any other claimant.',
  RETURNED: 'The item has been handed over to its claimant and is no longer in safekeeping.',
}

const eventGuidance = computed(() => {
  switch (foundItemStatus.value) {
    case 'AWAITING_STORAGE':
      return 'This item is awaiting storage. Record that it has been received or deposited with its safekeeping arrangement and storage location. Once the custody details are complete, the item becomes Available automatically.'
    case 'RESERVED_FOR_COLLECTION':
      return 'This item is reserved for an approved claim. You can still record a transfer to another storage location or authorized custodian. The release itself is recorded automatically when the handover is completed.'
    case 'RETURNED':
      return 'This item has been returned to its claimant. The custody history is kept for audit but can no longer be changed.'
    default:
      return 'Record a custody change when the item moves to another storage room, office, or authorized custodian (for example, from the finder to the university office). This updates only where and by whom the item is kept. It does not edit the original report or affect any active claim or handover.'
  }
})

const availabilityBlockedReason = computed(() => {
  if (!props.canEdit) {
    return 'Availability cannot be changed in this view.'
  }
  if (foundItemStatus.value === 'RESERVED_FOR_COLLECTION') {
    return 'Reserved for handover is set automatically when a claim is approved and cannot be selected manually. Reject or otherwise resolve the claim through the claim workflow to release the item.'
  }
  if (foundItemStatus.value === 'RETURNED') {
    return 'Returned is set automatically when the handover is completed. It cannot be changed manually.'
  }
  if (foundItemStatus.value === 'AVAILABLE' && details.value?.activeClaimExists) {
    return 'This item has an active claim, so its availability cannot be suspended. Resolve the pending or approved claim first; moving the item is still possible by recording a custody event.'
  }
  return ''
})

const showAvailabilityForm = computed(
  () =>
    props.canEdit &&
    !availabilityBlockedReason.value &&
    ['AWAITING_STORAGE', 'AVAILABLE'].includes(foundItemStatus.value),
)

const availabilityTargetLabel = computed(() =>
  foundItemStatus.value === 'AWAITING_STORAGE' ? 'Available' : 'Awaiting storage',
)

const newCustodyPreview = computed(() => {
  const arrangement = selectedArrangement.value?.displayName ?? 'Selected arrangement'
  const location = reference.storageLocations.find(
    (option) => String(option.storageLocationId) === eventForm.storageLocationId,
  )?.displayName
  const rawCustodian = String(eventForm.custodianUserId ?? '').trim()
  const custodian = rawCustodian ? `custodian user #${rawCustodian}` : 'no custodian'
  return `${arrangement} · ${location || 'no storage location'} · ${custodian}`
})

function eventTypeLabel(type: string): string {
  return eventTypeLabels[type] ?? humanize(type)
}

function custodyStateText(event: CustodyEvent): string {
  const parts = [event.arrangementName]
  parts.push(event.storageLocationName || 'No storage location')
  if (event.eventType === 'COLLECTED') {
    parts.push(
      event.custodianDisplayName
        ? `Collected by ${event.custodianDisplayName}`
        : 'Collected by claimant',
    )
  } else {
    parts.push(event.custodianDisplayName ? `Custodian: ${event.custodianDisplayName}` : 'No custodian')
  }
  return parts.join(' · ')
}

function previousStateText(event: CustodyEvent): string {
  const hasPrevious = Boolean(
    event.previousArrangementId ||
      event.previousStorageLocationId ||
      event.previousCustodianUserId ||
      event.previousArrangementName ||
      event.previousStorageLocationName ||
      event.previousCustodianDisplayName,
  )
  if (!hasPrevious) {
    return 'No previous custody record (initial event)'
  }
  const parts = [event.previousArrangementName || 'Previous arrangement']
  parts.push(event.previousStorageLocationName || 'No storage location')
  parts.push(
    event.previousCustodianDisplayName
      ? `Custodian: ${event.previousCustodianDisplayName}`
      : 'No custodian',
  )
  return parts.join(' · ')
}

function apply(data: SafekeepingDetails): void {
  details.value = data
  const status = data.foundItemStatus
  availabilityForm.status = status === 'AWAITING_STORAGE' ? 'AVAILABLE' : 'AWAITING_STORAGE'
  if (!eventForm.arrangementCode) {
    eventForm.arrangementCode =
      data.currentCustody?.arrangementCode ??
      reference.arrangements.find((option) => option.code === 'FINDER_HELD')?.code ??
      reference.arrangements[0]?.code ??
      ''
  }
  if (!allowedEventTypes.value.includes(eventForm.eventType)) {
    eventForm.eventType = allowedEventTypes.value[0] ?? 'DEPOSITED'
  }
  emit('updated', data)
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  eventError.value = ''
  availabilityError.value = ''
  try {
    const { data } = await api.get<SafekeepingDetails>(
      `/api/v1/admin/found-reports/${props.reportId}/safekeeping`,
    )
    apply(data)
    eventForm.occurredAt = localNow()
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
  if (!allowedEventTypes.value.includes(eventForm.eventType)) {
    eventError.value = 'Choose an event type that is allowed for the current item status.'
    return
  }
  if (!eventForm.arrangementCode || !eventForm.occurredAt) {
    eventError.value = 'Choose a safekeeping arrangement and set the date and time.'
    return
  }
  if (storageRequired.value && !eventForm.storageLocationId) {
    eventError.value = 'This arrangement requires a storage location.'
    return
  }
  const custodianUserId = String(eventForm.custodianUserId ?? '').trim()
  if (custodianRequired.value && !custodianUserId) {
    eventError.value = 'This arrangement requires a custodian user ID.'
    return
  }
  eventLoading.value = true
  try {
    const { data } = await api.post<SafekeepingDetails>(
      `/api/v1/admin/found-reports/${details.value.foundReportId}/safekeeping/events`,
      {
        eventType: eventForm.eventType,
        arrangementCode: eventForm.arrangementCode,
        storageLocationId: eventForm.storageLocationId
          ? Number(eventForm.storageLocationId)
          : null,
        custodianUserId: custodianUserId ? Number(custodianUserId) : null,
        notes: eventForm.notes.trim() || null,
        occurredAt: localInputToUtc(eventForm.occurredAt),
      },
    )
    apply(data)
    eventForm.notes = ''
    eventForm.occurredAt = localNow()
    toasts.push('Custody event recorded.', 'success')
  } catch (caught) {
    eventError.value = errorMessage(caught)
  } finally {
    eventLoading.value = false
  }
}

async function updateAvailability(): Promise<void> {
  if (!details.value) return
  availabilityError.value = ''
  if (!availabilityForm.reason.trim()) {
    availabilityError.value = 'Add a reason for this availability change.'
    return
  }
  availabilityLoading.value = true
  try {
    const { data } = await api.patch<SafekeepingDetails>(
      `/api/v1/admin/found-reports/${details.value.foundReportId}/safekeeping/availability`,
      {
        status: availabilityForm.status,
        reason: availabilityForm.reason.trim(),
      },
    )
    apply(data)
    availabilityForm.reason = ''
    toasts.push('Availability updated.', 'success')
  } catch (caught) {
    availabilityError.value = errorMessage(caught)
  } finally {
    availabilityLoading.value = false
  }
}

watch(
  () => props.reportId,
  () => {
    void load()
  },
)

watch(
  () => eventForm.eventType,
  (next) => {
    if (allowedEventTypes.value.includes(next)) return
    eventForm.eventType = allowedEventTypes.value[0] ?? 'DEPOSITED'
  },
)

onMounted(async () => {
  await reference.load().catch(() => undefined)
  await load()
})

defineExpose({ refresh: load })
</script>

<template>
  <div class="custody-panel">
    <LoadingBlock v-if="loading" />
    <ErrorNotice v-else-if="error" :message="error" />
    <template v-else-if="details">
      <section class="custody-current">
        <div class="chart-panel-heading">
          <div>
            <p class="eyebrow">Current custody</p>
            <h3 class="custody-heading">Where the item is kept now</h3>
          </div>
          <div class="button-row">
            <StatusBadge :status="details.foundItemStatus" />
            <button
              class="button button-ghost button-compact"
              type="button"
              :disabled="loading"
              @click="load"
            >
              <RefreshCw :size="15" aria-hidden="true" /> Refresh
            </button>
          </div>
        </div>
        <template v-if="current">
          <dl class="detail-list">
            <div>
              <dt>Arrangement</dt>
              <dd>{{ current.arrangementName }}</dd>
            </div>
            <div>
              <dt>Storage location</dt>
              <dd>{{ current.storageLocationName || 'No storage location recorded' }}</dd>
            </div>
            <div>
              <dt>Custodian</dt>
              <dd>
                {{
                  current.eventType === 'COLLECTED'
                    ? current.custodianDisplayName
                      ? `Collected by ${current.custodianDisplayName}`
                      : 'Collected by claimant'
                    : current.custodianDisplayName || 'No custodian recorded'
                }}
              </dd>
            </div>
            <div>
              <dt>Latest change</dt>
              <dd>
                {{ eventTypeLabel(current.eventType) }} ·
                {{ formatDateTime(current.occurredAt) }}
              </dd>
            </div>
            <div>
              <dt>Recorded by</dt>
              <dd>
                {{ current.recordedByName || `User #${current.recordedBy}` }}
                <span class="muted">· {{ formatDateTime(current.recordedAt) }}</span>
              </dd>
            </div>
            <div v-if="current.notes">
              <dt>Notes</dt>
              <dd>{{ current.notes }}</dd>
            </div>
          </dl>
        </template>
        <p v-else class="muted">
          No custody history yet. Record the first event when the item is received.
        </p>
        <div class="custody-explain">
          <Archive :size="17" aria-hidden="true" />
          <p>
            Custody records describe the item's physical safekeeping: which arrangement applies,
            where it is stored, and who is responsible for it. Each change is added to the history
            below and keeps the previous state.
          </p>
        </div>
      </section>

      <section v-if="canEdit" class="custody-event-form">
        <h3 class="drawer-subheading">Record a custody event</h3>
        <p class="muted">{{ eventGuidance }}</p>
        <template v-if="allowedEventTypes.length">
          <form class="stack-form" @submit.prevent="recordEvent">
            <div class="form-grid two">
              <label>
                <span>What changed?</span>
                <select v-model="eventForm.eventType">
                  <option v-for="type in allowedEventTypes" :key="type" :value="type">
                    {{ eventTypeLabel(type) }}
                  </option>
                </select>
              </label>
              <label>
                <span>When did it happen?</span>
                <input v-model="eventForm.occurredAt" type="datetime-local" step="1" required />
              </label>
            </div>
            <label>
              <span>Safekeeping arrangement</span>
              <select v-model="eventForm.arrangementCode" required>
                <option
                  v-for="arrangement in reference.arrangements"
                  :key="arrangement.code"
                  :value="arrangement.code"
                >
                  {{ arrangement.displayName }}
                </option>
              </select>
              <small v-if="selectedArrangement">{{ selectedArrangement.instructions }}</small>
            </label>
            <div class="form-grid two">
              <label>
                <span>New storage location {{ storageRequired ? '(required)' : '(optional)' }}</span>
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
                <span>New custodian user ID {{ custodianRequired ? '(required)' : '(optional)' }}</span>
                <input
                  v-model="eventForm.custodianUserId"
                  type="number"
                  min="1"
                  placeholder="Staff or administrator user ID"
                />
                <small>Use a designated staff member or administrator, unless the arrangement allows the finder.</small>
              </label>
            </div>
            <label>
              <span>Notes</span>
              <textarea
                v-model="eventForm.notes"
                rows="2"
                maxlength="1000"
                placeholder="e.g. Moved from the library cabinet to the property desk safe."
              />
            </label>
            <div class="custody-preview">
              <span class="eyebrow">New custody state</span>
              <p>{{ newCustodyPreview }}</p>
            </div>
            <ErrorNotice v-if="eventError" :message="eventError" />
            <button class="button button-primary" type="submit" :disabled="eventLoading">
              <ShieldCheck :size="16" aria-hidden="true" />
              {{ eventLoading ? 'Recording…' : 'Record custody event' }}
            </button>
          </form>
        </template>
        <p v-else class="notice notice-info">The item is returned, so no further custody events can be recorded.</p>
      </section>

      <section class="custody-history">
        <h3 class="drawer-subheading">Custody history</h3>
        <ol v-if="details.custodyHistory.length" class="timeline custody-timeline">
          <li v-for="event in details.custodyHistory" :key="event.custodyEventId">
            <span class="timeline-dot" aria-hidden="true" />
            <div>
              <div class="custody-event-title">
                <strong>{{ eventTypeLabel(event.eventType) }}</strong>
                <StatusBadge
                  v-if="current && event.custodyEventId === current.custodyEventId"
                  status="Current"
                  subtle
                />
              </div>
              <p class="muted">{{ formatDateTime(event.occurredAt) }}</p>
              <p class="custody-flow">
                <span><strong>Previous:</strong> {{ previousStateText(event) }}</span>
                <ArrowRight :size="14" aria-hidden="true" />
                <span><strong>New:</strong> {{ custodyStateText(event) }}</span>
              </p>
              <p class="muted">
                Recorded by {{ event.recordedByName || `user #${event.recordedBy}` }}
              </p>
              <p v-if="event.notes">{{ event.notes }}</p>
            </div>
          </li>
        </ol>
        <p v-else class="muted">No custody events recorded yet.</p>
      </section>

      <section v-if="showAvailability" class="custody-availability">
        <div class="chart-panel-heading">
          <div>
            <p class="eyebrow">Availability</p>
            <h3 class="custody-heading">Can this item be claimed?</h3>
          </div>
          <StatusBadge :status="details.foundItemStatus" />
        </div>
        <p>{{ statusMeaning[details.foundItemStatus] || humanize(details.foundItemStatus) }}</p>
        <ul class="plain-list availability-rules">
          <li>Recording the first deposit for an item awaiting storage marks it as Available automatically.</li>
          <li>Approving a claim reserves the item (Reserved for handover), so no one else can claim it.</li>
          <li>Completing the handover marks the item as Returned.</li>
          <li>Availability is separate from physical custody: moving an item to another room changes custody, not whether it can be claimed.</li>
        </ul>

        <p v-if="availabilityBlockedReason" class="notice notice-info">
          {{ availabilityBlockedReason }}
        </p>

        <form v-if="showAvailabilityForm" class="stack-form" @submit.prevent="updateAvailability">
          <label>
            <span>New availability</span>
            <select v-model="availabilityForm.status">
              <option :value="availabilityForm.status">{{ availabilityTargetLabel }}</option>
            </select>
            <small v-if="foundItemStatus === 'AWAITING_STORAGE'">
              Only Available can be selected. Saving checks that the current custody details are complete.
            </small>
            <small v-else>
              Use this only if the item needs to be re-checked and stored again. It is unavailable while any claim is active.
            </small>
          </label>
          <label>
            <span>Reason for the change</span>
            <textarea
              v-model="availabilityForm.reason"
              rows="2"
              maxlength="500"
              placeholder="e.g. Item re-checked and stored in the library cabinet."
              required
            />
          </label>
          <ErrorNotice v-if="availabilityError" :message="availabilityError" />
          <button class="button button-secondary" type="submit" :disabled="availabilityLoading">
            {{ availabilityLoading ? 'Saving…' : 'Update availability' }}
          </button>
        </form>

        <h3 class="drawer-subheading">Availability history</h3>
        <ol v-if="details.availabilityHistory.length" class="timeline">
          <li v-for="entry in details.availabilityHistory" :key="entry.historyId">
            <span class="timeline-dot" aria-hidden="true" />
            <div>
              <strong>
                {{ entry.fromState ? `${humanize(entry.fromState)} → ` : '' }}{{ humanize(entry.toState) }}
              </strong>
              <p class="muted">{{ formatDateTime(entry.changedAt) }}</p>
              <p v-if="entry.reason">{{ entry.reason }}</p>
            </div>
          </li>
        </ol>
        <p v-else class="muted">No availability changes recorded yet.</p>
      </section>
    </template>
  </div>
</template>
