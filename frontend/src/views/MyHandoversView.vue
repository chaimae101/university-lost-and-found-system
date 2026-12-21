<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { CalendarClock, MapPin } from '@lucide/vue'
import AccountTabs from '../components/AccountTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize } from '../lib/format'
import type { HandoverDetails, HandoverSummary, Page } from '../types/api'

const handovers = ref<HandoverSummary[]>([])
const selected = ref<HandoverDetails | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const error = ref('')
const outcome = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)

async function fetchHandovers(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 10 }
    if (outcome.value) params.outcome = outcome.value
    const { data } = await api.get<Page<HandoverSummary>>('/api/v1/handovers/mine', { params })
    handovers.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function openHandover(handoverId: number): Promise<void> {
  try {
    const { data } = await api.get<HandoverDetails>(`/api/v1/handovers/${handoverId}`)
    selected.value = data
  } catch (caught) {
    error.value = errorMessage(caught)
  }
}

useDrawerFocus(drawerEl, () => selected.value !== null, () => {
  selected.value = null
})

onMounted(fetchHandovers)
</script>

<template>
  <div class="account-view">
    <PageHeader
      eyebrow="My desk"
      title="Handover appointments"
      description="A scheduled appointment is not a completed handover. Staff mark an item as collected only after it has been handed over in person."
    />
    <AccountTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Outcome</span>
          <select v-model="outcome" @change="page = 0; fetchHandovers()">
            <option value="">All appointments</option>
            <option value="SCHEDULED">Scheduled</option>
            <option value="CANCELLED">Canceled</option>
            <option value="COMPLETED">Completed</option>
          </select>
        </label>
      </div>
      <span class="results-count">{{ totalItems }} appointments</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="handovers.length" class="ledger-list">
        <article v-for="handover in handovers" :key="handover.handoverId" class="ledger-row">
          <div class="ledger-row-main">
            <div class="ledger-row-topline">
              <span class="ledger-ref">Handover no. {{ handover.handoverId }}</span>
              <StatusBadge :status="handover.outcome" />
            </div>
            <h2>{{ handover.reportTitle }}</h2>
            <p class="muted">
              <CalendarClock :size="14" aria-hidden="true" />
              Scheduled {{ formatDateTime(handover.scheduledAt) }}
            </p>
            <p v-if="handover.collectionInstructions" class="ledger-excerpt">
              {{ handover.collectionInstructions }}
            </p>
          </div>
          <div class="ledger-row-actions">
            <button class="button button-ghost button-compact" type="button" @click="openHandover(handover.handoverId)">
              <MapPin :size="16" aria-hidden="true" /> Handover details
            </button>
          </div>
        </article>
      </div>
      <EmptyState
        v-else
        title="No handover appointments"
        message="Once your approved claim has a scheduled handover, the appointment will show up here."
      >
        <RouterLink class="button button-secondary" :to="{ name: 'my-claims' }">Open my claims</RouterLink>
      </EmptyState>
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchHandovers()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="selected = null">
      <aside ref="drawerEl" class="detail-drawer" role="dialog" aria-modal="true" aria-label="Handover details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Handover no. {{ selected.handoverId }}</p>
            <h2>{{ selected.reportTitle }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close handover details" @click="selected = null">✕</button>
        </div>
        <StatusBadge :status="selected.outcome" />
        <dl class="detail-list">
          <div>
            <dt>Scheduled</dt>
            <dd>{{ formatDateTime(selected.scheduledAt) }}</dd>
          </div>
          <div>
            <dt>Handover instructions</dt>
            <dd>{{ selected.collectionInstructions || 'Staff will add instructions here.' }}</dd>
          </div>
          <div v-if="selected.completedAt">
            <dt>Handed over</dt>
            <dd>{{ formatDateTime(selected.completedAt) }}</dd>
          </div>
          <div v-if="selected.completionNotes">
            <dt>Handover notes</dt>
            <dd>{{ selected.completionNotes }}</dd>
          </div>
        </dl>
        <h3 class="drawer-subheading">Appointment timeline</h3>
        <ol class="timeline">
          <li v-for="entry in selected.history" :key="entry.historyId">
            <span class="timeline-dot" aria-hidden="true" />
            <div>
              <strong>{{ humanize(entry.toOutcome) }}</strong>
              <p class="muted">{{ formatDateTime(entry.changedAt) }}</p>
              <p v-if="entry.reason">{{ entry.reason }}</p>
            </div>
          </li>
        </ol>
        <p class="view-footnote">Bring a valid university ID to the lost and found desk.</p>
      </aside>
    </div>
  </div>
</template>
