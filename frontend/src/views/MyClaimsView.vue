<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { FileUp, Handshake, MessageSquareReply, RefreshCw } from '@lucide/vue'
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
import { useToastStore } from '../stores/toast'
import type { ClaimDetails, ClaimSummary, Page } from '../types/api'

const toasts = useToastStore()
const route = useRoute()
const router = useRouter()
const claims = ref<ClaimSummary[]>([])
const selected = ref<ClaimDetails | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const status = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const responseText = ref('')
const responseError = ref('')
const responseLoading = ref(false)
const uploadInput = ref<HTMLInputElement | null>(null)
const uploadLoading = ref(false)

async function fetchClaims(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 10 }
    if (status.value) params.status = status.value
    const { data } = await api.get<Page<ClaimSummary>>('/api/v1/claims', { params })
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
  responseError.value = ''
  try {
    const { data } = await api.get<ClaimDetails>(`/api/v1/claims/${claimId}`)
    selected.value = data
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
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

function declarationParagraphs(text: string): string[] {
  return text.split(/\n{2,}/).filter((paragraph) => paragraph.trim().length > 0)
}

async function cancelClaim(): Promise<void> {
  if (!selected.value) return
  if (!window.confirm('Cancel this claim? You cannot undo this.')) return
  try {
    const { data } = await api.post<ClaimDetails>(`/api/v1/claims/${selected.value.claimId}/cancel`)
    selected.value = data
    toasts.push('Claim canceled.', 'success')
    await fetchClaims()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function respond(): Promise<void> {
  if (!selected.value) return
  responseError.value = ''
  if (responseText.value.trim().length < 10) {
    responseError.value = 'Please write at least 10 characters.'
    return
  }
  responseLoading.value = true
  try {
    const { data } = await api.post<ClaimDetails>(
      `/api/v1/claims/${selected.value.claimId}/responses`,
      { responseText: responseText.value.trim() },
    )
    selected.value = data
    responseText.value = ''
    toasts.push('Your information was sent to the review team.', 'success')
    await fetchClaims()
  } catch (caught) {
    responseError.value = errorMessage(caught)
  } finally {
    responseLoading.value = false
  }
}

async function uploadEvidence(event: Event): Promise<void> {
  if (!selected.value) return
  const claimId = selected.value.claimId
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  uploadLoading.value = true
  try {
    const formData = new FormData()
    formData.append('file', file)
    await api.post(`/api/v1/claims/${claimId}/evidence`, formData, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
    const { data } = await api.get<ClaimDetails>(`/api/v1/claims/${claimId}`)
    selected.value = data
    toasts.push('Evidence uploaded. It stays private.', 'success')
    input.value = ''
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    uploadLoading.value = false
  }
}

async function downloadEvidence(evidenceId: number, mediaType: string): Promise<void> {
  if (!selected.value) return
  try {
    const response = await api.get(
      `/api/v1/claims/${selected.value.claimId}/evidence/${evidenceId}`,
      { responseType: 'blob' },
    )
    const url = URL.createObjectURL(response.data as Blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = `claim-${selected.value.claimId}-evidence-${evidenceId}`
    anchor.click()
    URL.revokeObjectURL(url)
    if (!mediaType) return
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
  <div class="account-view">
    <PageHeader
      eyebrow="My desk"
      title="My claims"
      description="Track your private ownership claims, review decisions, evidence, and requests for more information."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="fetchClaims">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh
        </button>
      </template>
    </PageHeader>
    <AccountTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Status</span>
          <select v-model="status" @change="page = 0; fetchClaims()">
            <option value="">Any status</option>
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
      <div v-if="claims.length" class="ledger-list">
        <article v-for="claim in claims" :key="claim.claimId" class="ledger-row">
          <div class="ledger-row-main">
            <div class="ledger-row-topline">
              <span class="ledger-ref">Claim no. {{ claim.claimId }}</span>
              <StatusBadge :status="claim.status" />
            </div>
            <h2>{{ claim.reportTitle }}</h2>
            <p class="muted">Updated {{ formatDateTime(claim.updatedAt) }}</p>
          </div>
          <div class="ledger-row-actions">
            <button class="button button-ghost button-compact" type="button" @click="openClaim(claim.claimId)">
              <Handshake :size="16" aria-hidden="true" /> View claim
            </button>
          </div>
        </article>
      </div>
      <EmptyState
        v-else
        title="No private claims yet"
        message="When you make a claim on a found item, your private evidence and review history will show up here."
      >
        <RouterLink class="button button-secondary" :to="{ name: 'home' }">Browse found reports</RouterLink>
      </EmptyState>
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchClaims()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer" role="dialog" aria-modal="true" aria-label="Claim details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Claim no. {{ selected.claimId }}</p>
            <h2>{{ selected.reportTitle }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close claim details" @click="closeSelected">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <StatusBadge :status="selected.status" />
          <dl class="detail-list">
            <div>
              <dt>Your private submission</dt>
              <dd>{{ selected.privateSubmission }}</dd>
            </div>
            <div>
              <dt>Submitted</dt>
              <dd>{{ formatDateTime(selected.createdAt) }}</dd>
            </div>
          </dl>

          <template v-if="selected.declaration">
            <h3 class="drawer-subheading">Claimant declaration</h3>
            <div class="declaration-box">
              <p class="eyebrow">
                Version {{ selected.declaration.declarationVersion }} · accepted
                {{ formatDateTime(selected.declaration.acceptedAt) }}
              </p>
              <p v-for="(paragraph, index) in declarationParagraphs(selected.declaration.declarationText)" :key="index">
                {{ paragraph }}
              </p>
            </div>
            <dl class="detail-list">
              <div>
                <dt>Typed signature</dt>
                <dd><strong>{{ selected.declaration.typedSignature }}</strong></dd>
              </div>
              <div>
                <dt>Signed by</dt>
                <dd>{{ selected.declaration.claimantDisplayName }}</dd>
              </div>
            </dl>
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

          <template v-if="selected.claimantResponses.length">
            <h3 class="drawer-subheading">Your responses</h3>
            <ul class="response-list">
              <li v-for="response in selected.claimantResponses" :key="response.responseId">
                <p>{{ response.responseText }}</p>
                <span class="muted">{{ formatDateTime(response.createdAt) }}</span>
              </li>
            </ul>
          </template>

          <template v-if="selected.status === 'ADDITIONAL_INFO_REQUESTED'">
            <h3 class="drawer-subheading">Reply to staff</h3>
            <form class="stack-form" @submit.prevent="respond">
              <label>
                <span>Additional information</span>
                <textarea v-model="responseText" rows="4" maxlength="4000" required />
                <small>{{ responseText.length }} / 4000 · at least 10 characters</small>
              </label>
              <ErrorNotice v-if="responseError" :message="responseError" />
              <button class="button button-primary" type="submit" :disabled="responseLoading">
                <MessageSquareReply :size="16" aria-hidden="true" />
                {{ responseLoading ? 'Sending…' : 'Send response' }}
              </button>
            </form>
          </template>

          <template v-if="['PENDING', 'ADDITIONAL_INFO_REQUESTED'].includes(selected.status)">
            <h3 class="drawer-subheading">Supporting evidence</h3>
            <p class="muted">
              PNG, JPEG, or PDF. Up to 5 MiB per file and up to 5 files per claim.
            </p>
            <ul v-if="selected.evidence.length" class="evidence-list">
              <li v-for="evidence in selected.evidence" :key="evidence.evidenceId">
                <span>{{ evidence.mediaType }} · {{ Math.round(evidence.sizeBytes / 1024) }} KiB</span>
                <button class="text-button" type="button" @click="downloadEvidence(evidence.evidenceId, evidence.mediaType)">
                  Download
                </button>
              </li>
            </ul>
            <input ref="uploadInput" class="sr-only" type="file" accept="image/png,image/jpeg,application/pdf" @change="uploadEvidence" />
            <button class="button button-secondary button-compact" type="button" :disabled="uploadLoading" @click="uploadInput?.click()">
              <FileUp :size="16" aria-hidden="true" />
              {{ uploadLoading ? 'Uploading…' : 'Add evidence' }}
            </button>
          </template>

          <div class="button-row drawer-actions">
            <RouterLink
              v-if="selected.status === 'APPROVED'"
              class="button button-secondary"
              :to="{ name: 'my-handovers' }"
            >
              View handover details
            </RouterLink>
            <button
              v-if="['PENDING', 'ADDITIONAL_INFO_REQUESTED'].includes(selected.status)"
              class="button button-secondary danger-text"
              type="button"
              @click="cancelClaim"
            >
              Cancel claim
            </button>
          </div>
        </template>
      </aside>
    </div>
  </div>
</template>
