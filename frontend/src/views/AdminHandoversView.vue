<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { CalendarPlus, CheckCircle2, Eye, RefreshCw, XCircle } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import CustodyPanel from '../components/CustodyPanel.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize, localInputToUtc, locationLabel } from '../lib/format'
import { ownerImageUrl } from '../lib/images'
import { useToastStore } from '../stores/toast'
import type {
  AdminClaimSummary,
  ClaimReviewContext,
  HandoverDetails,
  HandoverSummary,
  Page,
  ReviewUserSummary,
} from '../types/api'

const toasts = useToastStore()
const handovers = ref<HandoverSummary[]>([])
const approvedClaims = ref<AdminClaimSummary[]>([])
const selected = ref<HandoverDetails | null>(null)
const context = ref<ClaimReviewContext | null>(null)
const contextLoading = ref(false)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const actionLoading = ref(false)
const error = ref('')
const detailError = ref('')
const outcome = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const createOpen = ref(false)
const cancelReason = ref('')
const completionNotes = ref('')

function localNow(): string {
  return new Date(Date.now() - new Date().getTimezoneOffset() * 60_000)
    .toISOString()
    .slice(0, 16)
}

const createForm = reactive({
  claimId: '',
  scheduledAt: localNow(),
  collectionInstructions: '',
})

const completeForm = reactive({
  completedAt: localNow(),
  completionNotes: '',
})

async function fetchHandovers(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 12 }
    if (outcome.value) params.outcome = outcome.value
    const { data } = await api.get<Page<HandoverSummary>>('/api/v1/admin/handovers', { params })
    handovers.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function fetchApprovedClaims(): Promise<void> {
  try {
    const { data } = await api.get<Page<AdminClaimSummary>>('/api/v1/admin/claims', {
      params: { status: 'APPROVED', size: 50 },
    })
    approvedClaims.value = data.content
  } catch {
    approvedClaims.value = []
  }
}

function declarationParagraphs(text: string): string[] {
  return text.split(/\n{2,}/).filter((paragraph) => paragraph.trim().length > 0)
}

function userLine(user: ReviewUserSummary): string {
  return [user.affiliationType, user.department].filter(Boolean).join(' · ')
}

async function loadContext(claimId: number): Promise<void> {
  contextLoading.value = true
  try {
    const { data } = await api.get<ClaimReviewContext>(`/api/v1/admin/claims/${claimId}/context`)
    context.value = data
  } catch {
    context.value = null
  } finally {
    contextLoading.value = false
  }
}

function closeSelected(): void {
  selected.value = null
  context.value = null
  detailError.value = ''
}

async function onCustodyUpdated(): Promise<void> {
  if (context.value) await loadContext(context.value.claim.claimId)
}

async function openHandover(handoverId: number): Promise<void> {
  detailLoading.value = true
  detailError.value = ''
  cancelReason.value = ''
  completionNotes.value = ''
  context.value = null
  try {
    const { data } = await api.get<HandoverDetails>(`/api/v1/admin/handovers/${handoverId}`)
    selected.value = data
    completeForm.completedAt = localNow()
    await loadContext(data.claimId)
  } catch (caught) {
    // The drawer is not open when loading fails, so surface the error on the page.
    selected.value = null
    context.value = null
    error.value = `Could not open handover #${handoverId}: ${errorMessage(caught)}`
  } finally {
    detailLoading.value = false
  }
}

async function createHandover(): Promise<void> {
  detailError.value = ''
  if (!createForm.claimId || !createForm.scheduledAt) {
    detailError.value = 'Choose an approved claim and a future collection time.'
    return
  }
  actionLoading.value = true
  try {
    const { data } = await api.post<HandoverDetails>('/api/v1/admin/handovers', {
      claimId: Number(createForm.claimId),
      scheduledAt: localInputToUtc(createForm.scheduledAt),
      collectionInstructions: createForm.collectionInstructions.trim() || null,
    })
    toasts.push('Collection appointment scheduled.', 'success')
    createOpen.value = false
    createForm.claimId = ''
    createForm.collectionInstructions = ''
    selected.value = data
    await loadContext(data.claimId)
    await fetchHandovers()
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

async function cancelHandover(): Promise<void> {
  if (!selected.value) return
  if (!cancelReason.value.trim()) {
    detailError.value = 'Give a reason for canceling the appointment.'
    return
  }
  actionLoading.value = true
  detailError.value = ''
  try {
    const { data } = await api.patch<HandoverDetails>(
      `/api/v1/admin/handovers/${selected.value.handoverId}/cancel`,
      { reason: cancelReason.value.trim() },
    )
    selected.value = data
    cancelReason.value = ''
    toasts.push('Appointment canceled; the claim remains approved.', 'success')
    await fetchHandovers()
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

async function completeHandover(): Promise<void> {
  if (!selected.value) return
  if (!completionNotes.value.trim()) {
    detailError.value = 'Record collection confirmation notes.'
    return
  }
  actionLoading.value = true
  detailError.value = ''
  try {
    const { data } = await api.patch<HandoverDetails>(
      `/api/v1/admin/handovers/${selected.value.handoverId}/complete`,
      {
        completedAt: localInputToUtc(completeForm.completedAt),
        completionNotes: completionNotes.value.trim(),
      },
    )
    selected.value = data
    completionNotes.value = ''
    toasts.push('Collection confirmed. The item is now marked as returned.', 'success')
    await fetchHandovers()
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

useDrawerFocus(drawerEl, () => selected.value !== null, closeSelected)

onMounted(async () => {
  await Promise.all([fetchHandovers(), fetchApprovedClaims()])
})
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Physical handovers"
      description="Book a collection time for an approved claim. You can cancel an appointment and keep the claim approved, or confirm that the item was collected in person."
    >
      <template #actions>
        <div class="button-row">
          <button class="button button-ghost button-compact" type="button" @click="fetchHandovers">
            <RefreshCw :size="16" aria-hidden="true" /> Refresh list
          </button>
          <button class="button button-primary button-compact" type="button" @click="createOpen = !createOpen">
            <CalendarPlus :size="16" aria-hidden="true" /> Schedule collection
          </button>
        </div>
      </template>
    </PageHeader>
    <AdminTabs />

    <section v-if="createOpen" class="panel inline-form-panel">
      <div class="form-section-heading">
        <span>+</span>
        <div>
          <h2>Schedule a collection</h2>
          <p>Only approved claims with a reserved item can be scheduled.</p>
        </div>
      </div>
      <form class="form-grid three" @submit.prevent="createHandover">
        <label>
          <span>Approved claim</span>
          <select v-model="createForm.claimId" required>
            <option value="" disabled>Select an approved claim</option>
            <option v-for="claim in approvedClaims" :key="claim.claimId" :value="String(claim.claimId)">
              #{{ claim.claimId }} · {{ claim.reportTitle }} · {{ claim.claimantDisplayName }}
            </option>
          </select>
        </label>
        <label>
          <span>Collection time</span>
          <input v-model="createForm.scheduledAt" type="datetime-local" required />
        </label>
        <label>
          <span>Collection instructions</span>
          <input v-model="createForm.collectionInstructions" type="text" maxlength="1000" placeholder="Where to go, what to bring…" />
        </label>
        <div class="form-grid-footer">
          <ErrorNotice v-if="detailError" :message="detailError" />
          <div class="button-row">
            <button class="button button-primary" type="submit" :disabled="actionLoading">
              {{ actionLoading ? 'Scheduling…' : 'Schedule appointment' }}
            </button>
            <button class="button button-secondary" type="button" @click="createOpen = false">Cancel</button>
          </div>
        </div>
      </form>
    </section>

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Outcome</span>
          <select v-model="outcome" @change="page = 0; fetchHandovers()">
            <option value="">All handovers</option>
            <option value="SCHEDULED">Scheduled</option>
            <option value="CANCELLED">Canceled</option>
            <option value="COMPLETED">Completed</option>
          </select>
        </label>
      </div>
      <span class="results-count">{{ totalItems }} handovers</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="handovers.length" class="data-table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Handover</th>
              <th>Found report</th>
              <th>Outcome</th>
              <th>Scheduled</th>
              <th>Completed</th>
              <th><span class="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="handover in handovers" :key="handover.handoverId">
              <td class="mono-cell">#{{ handover.handoverId }}</td>
              <td>{{ handover.reportTitle }}</td>
              <td><StatusBadge :status="handover.outcome" /></td>
              <td class="muted">{{ formatDateTime(handover.scheduledAt) }}</td>
              <td class="muted">{{ formatDateTime(handover.completedAt) }}</td>
              <td class="table-action">
                <button class="button button-ghost button-compact" type="button" @click="openHandover(handover.handoverId)">
                  <Eye :size="15" aria-hidden="true" /> View
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <EmptyState
        v-else
        title="No handovers here"
        message="Schedule a collection for an approved claim, or pick another outcome."
      />
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchHandovers()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer drawer-wide" role="dialog" aria-modal="true" aria-label="Handover details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Handover no. {{ selected.handoverId }}</p>
            <h2>{{ selected.reportTitle }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close handover details" @click="closeSelected">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <StatusBadge :status="selected.outcome" />

          <section v-if="context" class="review-section">
            <h3 class="drawer-subheading">Item and report</h3>
            <div class="review-item-heading">
              <span class="kind-stamp kind-found">Found</span>
              <span class="ledger-ref">Report no. {{ context.report.report.reportId }}</span>
              <StatusBadge :status="context.report.report.publicationStatus" />
              <StatusBadge
                v-if="context.report.report.foundItemStatus"
                :status="context.report.report.foundItemStatus"
                subtle
              />
            </div>
            <h4 class="review-title">{{ context.report.report.title }}</h4>
            <p class="review-description">{{ context.report.report.publicDescription }}</p>
            <dl class="detail-list">
              <div>
                <dt>Category</dt>
                <dd>{{ context.report.categoryName || context.report.report.categoryCode || 'Uncategorised' }}</dd>
              </div>
              <div>
                <dt>Location</dt>
                <dd>{{ locationLabel(context.report.report.eventLocationDescription, context.report.report.eventLocationUnknown) }}</dd>
              </div>
              <div>
                <dt>Found at</dt>
                <dd>{{ formatDateTime(context.report.report.occurredAt) }}</dd>
              </div>
              <div>
                <dt>Private identifiers</dt>
                <dd>{{ context.report.report.privateIdentifiers || 'None recorded' }}</dd>
              </div>
            </dl>
            <div v-if="context.report.report.images.length" class="review-photo-grid">
              <a
                v-for="image in context.report.report.images"
                :key="image.imageId"
                :href="ownerImageUrl(context.report.report.reportId, image.imageId)"
                target="_blank"
                rel="noreferrer"
              >
                <img
                  :src="ownerImageUrl(context.report.report.reportId, image.imageId)"
                  :alt="image.altText || context.report.report.title"
                  loading="lazy"
                />
              </a>
            </div>
            <p v-else class="muted">No uploaded photo for this item.</p>
          </section>

          <section v-if="context" class="review-section">
            <h3 class="drawer-subheading">Claimant declaration</h3>
            <template v-if="context.claim.declaration">
              <div class="declaration-box">
                <p class="eyebrow">Version {{ context.claim.declaration.declarationVersion }}</p>
                <p v-for="(paragraph, index) in declarationParagraphs(context.claim.declaration.declarationText)" :key="index">
                  {{ paragraph }}
                </p>
              </div>
              <dl class="detail-list">
                <div>
                  <dt>Typed signature</dt>
                  <dd><strong>{{ context.claim.declaration.typedSignature }}</strong></dd>
                </div>
                <div>
                  <dt>Accepted</dt>
                  <dd>{{ formatDateTime(context.claim.declaration.acceptedAt) }}</dd>
                </div>
              </dl>
            </template>
            <p v-else class="notice notice-info">
              No claimant declaration is stored for this claim. It was submitted before declarations were introduced.
            </p>
          </section>

          <dl class="detail-list">
            <div>
              <dt>Claim / claimant</dt>
              <dd>Claim #{{ selected.claimId }} · {{ selected.claimantDisplayName }}</dd>
            </div>
            <template v-if="context?.claimant">
              <div>
                <dt>Claimant account</dt>
                <dd>{{ context.claimant.email }} · {{ userLine(context.claimant) || context.claimant.affiliationType }}</dd>
              </div>
              <div>
                <dt>Claimant verification</dt>
                <dd>{{ context.claimant.affiliationStatus }} · {{ context.claimant.accountStatus }}</dd>
              </div>
            </template>
            <div>
              <dt>Scheduled</dt>
              <dd>{{ formatDateTime(selected.scheduledAt) }}</dd>
            </div>
            <div>
              <dt>Collection instructions</dt>
              <dd>{{ selected.collectionInstructions || 'None' }}</dd>
            </div>
            <div v-if="selected.completedAt">
              <dt>Completed</dt>
              <dd>{{ formatDateTime(selected.completedAt) }}</dd>
            </div>
            <div v-if="selected.completionNotes">
              <dt>Completion notes</dt>
              <dd>{{ selected.completionNotes }}</dd>
            </div>
          </dl>

          <section class="review-section">
            <h3 class="drawer-subheading">Custody and safekeeping</h3>
            <CustodyPanel :report-id="selected.foundReportId" @updated="onCustodyUpdated" />
          </section>

          <h3 class="drawer-subheading">Status history</h3>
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

          <template v-if="selected.outcome === 'SCHEDULED'">
            <h3 class="drawer-subheading">Confirm collection</h3>
            <form class="stack-form" @submit.prevent="completeHandover">
              <label>
                <span>Collected at</span>
                <input v-model="completeForm.completedAt" type="datetime-local" required />
              </label>
              <label>
                <span>Confirmation notes</span>
                <textarea v-model="completionNotes" rows="3" maxlength="1000" placeholder="ID checked, item handed over…" required />
              </label>
              <ErrorNotice v-if="detailError" :message="detailError" />
              <button class="button button-primary" type="submit" :disabled="actionLoading">
                <CheckCircle2 :size="16" aria-hidden="true" />
                {{ actionLoading ? 'Completing…' : 'Complete handover' }}
              </button>
            </form>

            <h3 class="drawer-subheading">Cancel appointment</h3>
            <form class="stack-form" @submit.prevent="cancelHandover">
              <label>
                <span>Cancellation reason</span>
                <textarea v-model="cancelReason" rows="2" maxlength="1000" required />
              </label>
              <button class="button button-secondary danger-text" type="submit" :disabled="actionLoading">
                <XCircle :size="16" aria-hidden="true" /> Cancel appointment
              </button>
            </form>
          </template>
        </template>
      </aside>
    </div>
  </div>
</template>
