<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Check, Eye, RefreshCw, X } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize } from '../lib/format'
import { useToastStore } from '../stores/toast'
import type { AdminClaimSummary, ClaimDetails, Page } from '../types/api'

const toasts = useToastStore()
const route = useRoute()
const router = useRouter()
const claims = ref<AdminClaimSummary[]>([])
const selected = ref<ClaimDetails | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const actionLoading = ref(false)
const error = ref('')
const detailError = ref('')
const status = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const decisionStatus = ref('UNDER_REVIEW')
const decisionReason = ref('')

async function fetchClaims(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 12 }
    if (status.value) params.status = status.value
    const { data } = await api.get<Page<AdminClaimSummary>>('/api/v1/admin/claims', { params })
    claims.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

function parseQueryId(value: unknown): number | null {
  const candidate = Array.isArray(value) ? value[0] : value
  if (typeof candidate !== 'string' || !/^\d+$/.test(candidate)) return null
  const parsed = Number(candidate)
  return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : null
}

function clearClaimQuery(): void {
  if (route.query.claim === undefined) return
  const query = { ...route.query }
  delete query.claim
  void router.replace({ query })
}

function closeSelected(): void {
  selected.value = null
  clearClaimQuery()
}

useDrawerFocus(drawerEl, () => selected.value !== null, closeSelected)

async function openClaim(claimId: number): Promise<void> {
  detailLoading.value = true
  detailError.value = ''
  decisionReason.value = ''
  try {
    const { data } = await api.get<ClaimDetails>(`/api/v1/admin/claims/${claimId}`)
    selected.value = data
    decisionStatus.value = nextStatus(data.status)
  } catch (caught) {
    const message = errorMessage(caught)
    detailError.value = message
    toasts.push(message, 'error')
    clearClaimQuery()
  } finally {
    detailLoading.value = false
  }
}

async function openFromQuery(): Promise<void> {
  const claimId = parseQueryId(route.query.claim)
  if (!claimId) return
  if (selected.value?.claimId === claimId) return
  await openClaim(claimId)
}

function nextStatus(current: string): string {
  if (current === 'PENDING') return 'UNDER_REVIEW'
  if (current === 'UNDER_REVIEW' || current === 'ADDITIONAL_INFO_REQUESTED') return 'APPROVED'
  return 'UNDER_REVIEW'
}

async function decide(): Promise<void> {
  if (!selected.value) return
  if (
    ['ADDITIONAL_INFO_REQUESTED', 'APPROVED', 'REJECTED'].includes(decisionStatus.value) &&
    !decisionReason.value.trim()
  ) {
    detailError.value = 'Add a reason for this decision.'
    return
  }
  actionLoading.value = true
  detailError.value = ''
  try {
    const { data } = await api.patch<ClaimDetails>(
      `/api/v1/admin/claims/${selected.value.claimId}/status`,
      { status: decisionStatus.value, decisionReason: decisionReason.value.trim() || null },
    )
    selected.value = data
    decisionReason.value = ''
    toasts.push(`Claim moved to ${humanize(decisionStatus.value).toLowerCase()}.`, 'success')
    await fetchClaims()
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

async function downloadEvidence(evidenceId: number): Promise<void> {
  if (!selected.value) return
  try {
    const response = await api.get(
      `/api/v1/admin/claims/${selected.value.claimId}/evidence/${evidenceId}`,
      { responseType: 'blob' },
    )
    const url = URL.createObjectURL(response.data as Blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = `claim-${selected.value.claimId}-evidence-${evidenceId}`
    anchor.click()
    URL.revokeObjectURL(url)
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

onMounted(async () => {
  await fetchClaims()
  await openFromQuery()
})

watch(
  () => route.query.claim,
  () => {
    void openFromQuery()
  },
)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Claim review"
      description="Check the private evidence, ask for more information if needed, and record your decision with a reason. Approving a claim reserves the item but does not hand it over."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="fetchClaims">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh list
        </button>
      </template>
    </PageHeader>
    <AdminTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Status</span>
          <select v-model="status" @change="page = 0; fetchClaims()">
            <option value="">All claims</option>
            <option value="PENDING">Needs review</option>
            <option value="UNDER_REVIEW">Under review</option>
            <option value="ADDITIONAL_INFO_REQUESTED">More information required</option>
            <option value="APPROVED">Approved</option>
            <option value="REJECTED">Rejected</option>
            <option value="CANCELLED">Canceled</option>
          </select>
        </label>
      </div>
      <span class="results-count">{{ totalItems }} claims</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="claims.length" class="data-table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Claim</th>
              <th>Found report</th>
              <th>Claimant</th>
              <th>Status</th>
              <th>Submitted</th>
              <th><span class="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="claim in claims" :key="claim.claimId">
              <td class="mono-cell">#{{ claim.claimId }}</td>
              <td>{{ claim.reportTitle }}</td>
              <td>{{ claim.claimantDisplayName }}</td>
              <td><StatusBadge :status="claim.status" /></td>
              <td class="muted">{{ formatDateTime(claim.createdAt) }}</td>
              <td class="table-action">
                <button class="button button-ghost button-compact" type="button" @click="openClaim(claim.claimId)">
                  <Eye :size="15" aria-hidden="true" /> Review
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <EmptyState
        v-else
        title="No claims here"
        message="Try another status, or refresh the list."
      />
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchClaims()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer drawer-wide" role="dialog" aria-modal="true" aria-label="Claim review details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Claim no. {{ selected.claimId }}</p>
            <h2>{{ selected.reportTitle }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close claim review" @click="closeSelected">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <StatusBadge :status="selected.status" />
          <dl class="detail-list">
            <div>
              <dt>Claimant</dt>
              <dd>{{ selected.claimantDisplayName }} · account #{{ selected.claimantId }}</dd>
            </div>
            <div>
              <dt>Claimant's private details</dt>
              <dd>{{ selected.privateSubmission }}</dd>
            </div>
            <div>
              <dt>Submitted</dt>
              <dd>{{ formatDateTime(selected.createdAt) }}</dd>
            </div>
          </dl>

          <template v-if="selected.evidence.length">
            <h3 class="drawer-subheading">Private evidence</h3>
            <ul class="evidence-list">
              <li v-for="evidence in selected.evidence" :key="evidence.evidenceId">
                <span>{{ evidence.mediaType }} · {{ Math.round(evidence.sizeBytes / 1024) }} KiB</span>
                <button class="text-button" type="button" @click="downloadEvidence(evidence.evidenceId)">Download</button>
              </li>
            </ul>
          </template>

          <template v-if="selected.claimantResponses.length">
            <h3 class="drawer-subheading">Claimant responses</h3>
            <ul class="response-list">
              <li v-for="response in selected.claimantResponses" :key="response.responseId">
                <p>{{ response.responseText }}</p>
                <span class="muted">{{ formatDateTime(response.createdAt) }}</span>
              </li>
            </ul>
          </template>

          <h3 class="drawer-subheading">Decision timeline</h3>
          <ol class="timeline">
            <li v-for="entry in selected.statusHistory" :key="entry.historyId">
              <span class="timeline-dot" aria-hidden="true" />
              <div>
                <strong>{{ humanize(entry.toStatus) }}</strong>
                <p class="muted">{{ formatDateTime(entry.changedAt) }}</p>
                <p v-if="entry.decisionReason">{{ entry.decisionReason }}</p>
              </div>
            </li>
          </ol>

          <template v-if="['PENDING', 'UNDER_REVIEW', 'ADDITIONAL_INFO_REQUESTED'].includes(selected.status)">
            <h3 class="drawer-subheading">Record a decision</h3>
            <form class="stack-form" @submit.prevent="decide">
              <label>
                <span>New status</span>
                <select v-model="decisionStatus">
                  <option value="UNDER_REVIEW">Under review</option>
                  <option value="ADDITIONAL_INFO_REQUESTED">Request more information</option>
                  <option value="APPROVED">Approve and reserve item</option>
                  <option value="REJECTED">Reject</option>
                </select>
              </label>
              <label>
                <span>Decision reason</span>
                <textarea v-model="decisionReason" rows="3" maxlength="1000" placeholder="Required when you approve, reject, or ask for more information." />
              </label>
              <ErrorNotice v-if="detailError" :message="detailError" />
              <div class="button-row">
                <button class="button button-primary" type="submit" :disabled="actionLoading">
                  <Check :size="16" aria-hidden="true" />
                  {{ actionLoading ? 'Saving decision…' : 'Save decision' }}
                </button>
                <button class="button button-secondary" type="button" @click="closeSelected">
                  <X :size="16" aria-hidden="true" /> Close
                </button>
              </div>
            </form>
          </template>
        </template>
      </aside>
    </div>
  </div>
</template>
