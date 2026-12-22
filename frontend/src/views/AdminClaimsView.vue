<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Check, Eye, RefreshCw, ShieldCheck, X } from '@lucide/vue'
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
import { formatDate, formatDateTime, humanize, locationLabel } from '../lib/format'
import { ownerImageUrl } from '../lib/images'
import { useToastStore } from '../stores/toast'
import type {
  AdminClaimSummary,
  ClaimDetails,
  ClaimReviewContext,
  Page,
  ReviewUserSummary,
} from '../types/api'

const toasts = useToastStore()
const route = useRoute()
const router = useRouter()
const claims = ref<AdminClaimSummary[]>([])
const selected = ref<ClaimReviewContext | null>(null)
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
const evidencePreviews = ref<Record<number, string>>({})
const evidenceLoading = ref<number | null>(null)

const claim = computed(() => selected.value?.claim ?? null)
const reportContext = computed(() => selected.value?.report ?? null)
const approvalBlocked = computed(
  () => decisionStatus.value === 'APPROVED' && selected.value?.approvalAllowed === false,
)

function releasePreviews(): void {
  Object.values(evidencePreviews.value).forEach((url) => URL.revokeObjectURL(url))
  evidencePreviews.value = {}
}

async function loadEvidencePreviews(context: ClaimReviewContext): Promise<void> {
  releasePreviews()
  for (const evidence of context.claim.evidence) {
    if (!evidence.mediaType.startsWith('image/')) continue
    try {
      const response = await api.get(
        `/api/v1/admin/claims/${context.claim.claimId}/evidence/${evidence.evidenceId}`,
        { responseType: 'blob' },
      )
      if (selected.value?.claim.claimId !== context.claim.claimId) {
        return
      }
      evidencePreviews.value = {
        ...evidencePreviews.value,
        [evidence.evidenceId]: URL.createObjectURL(response.data as Blob),
      }
    } catch {
      // The download button remains available if a preview cannot be loaded.
    }
  }
}

function userLine(user: ReviewUserSummary): string {
  return [user.affiliationType, user.department].filter(Boolean).join(' · ')
}

function declarationParagraphs(text: string): string[] {
  return text.split(/\n{2,}/).filter((paragraph) => paragraph.trim().length > 0)
}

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
  releasePreviews()
  clearClaimQuery()
}

useDrawerFocus(drawerEl, () => selected.value !== null, closeSelected)

async function openClaim(claimId: number): Promise<void> {
  detailLoading.value = true
  detailError.value = ''
  decisionReason.value = ''
  try {
    const { data } = await api.get<ClaimReviewContext>(`/api/v1/admin/claims/${claimId}/context`)
    selected.value = data
    decisionStatus.value = nextStatus(data.claim.status)
    void loadEvidencePreviews(data)
  } catch (caught) {
    const message = errorMessage(caught)
    detailError.value = message
    toasts.push(message, 'error')
    clearClaimQuery()
  } finally {
    detailLoading.value = false
  }
}

async function refreshContext(): Promise<void> {
  if (!selected.value) return
  const claimId = selected.value.claim.claimId
  try {
    const { data } = await api.get<ClaimReviewContext>(`/api/v1/admin/claims/${claimId}/context`)
    if (selected.value?.claim.claimId === claimId) {
      selected.value = data
    }
  } catch {
    // Keep the last loaded context; custody errors are shown inside the panel.
  }
}

async function openFromQuery(): Promise<void> {
  const claimId = parseQueryId(route.query.claim)
  if (!claimId) return
  if (selected.value?.claim.claimId === claimId) return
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
  if (approvalBlocked.value) {
    detailError.value =
      selected.value.approvalBlockers.join(' ') ||
      'This claim cannot be approved in the current item state.'
    return
  }
  const claimId = selected.value.claim.claimId
  actionLoading.value = true
  detailError.value = ''
  try {
    await api.patch<ClaimDetails>(`/api/v1/admin/claims/${claimId}/status`, {
      status: decisionStatus.value,
      decisionReason: decisionReason.value.trim() || null,
    })
    toasts.push(`Claim moved to ${humanize(decisionStatus.value).toLowerCase()}.`, 'success')
    await fetchClaims()
    await openClaim(claimId)
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

async function downloadEvidence(evidenceId: number): Promise<void> {
  if (!selected.value) return
  evidenceLoading.value = evidenceId
  try {
    const response = await api.get(
      `/api/v1/admin/claims/${selected.value.claim.claimId}/evidence/${evidenceId}`,
      { responseType: 'blob' },
    )
    const url = URL.createObjectURL(response.data as Blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = `claim-${selected.value.claim.claimId}-evidence-${evidenceId}`
    anchor.click()
    URL.revokeObjectURL(url)
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    evidenceLoading.value = null
  }
}

onMounted(async () => {
  await fetchClaims()
  await openFromQuery()
})

onBeforeUnmount(releasePreviews)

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
      description="Review the full report, photos, claimant details and signed declaration before deciding. Approving a claim reserves the item; the handover is completed separately in person."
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
            <tr v-for="item in claims" :key="item.claimId">
              <td class="mono-cell">#{{ item.claimId }}</td>
              <td>{{ item.reportTitle }}</td>
              <td>{{ item.claimantDisplayName }}</td>
              <td><StatusBadge :status="item.status" /></td>
              <td class="muted">{{ formatDateTime(item.createdAt) }}</td>
              <td class="table-action">
                <button class="button button-ghost button-compact" type="button" @click="openClaim(item.claimId)">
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

    <div v-if="selected && claim && reportContext" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer drawer-wide" role="dialog" aria-modal="true" aria-label="Claim review details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Claim no. {{ claim.claimId }}</p>
            <h2>{{ claim.reportTitle }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close claim review" @click="closeSelected">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <StatusBadge :status="claim.status" />

          <section class="review-section">
            <h3 class="drawer-subheading">Found item report</h3>
            <div class="review-item-heading">
              <span class="kind-stamp kind-found">Found</span>
              <span class="ledger-ref">Report no. {{ reportContext.report.reportId }}</span>
              <StatusBadge :status="reportContext.report.publicationStatus" />
              <StatusBadge
                v-if="reportContext.report.foundItemStatus"
                :status="reportContext.report.foundItemStatus"
                subtle
              />
            </div>
            <h4 class="review-title">{{ reportContext.report.title }}</h4>
            <p class="review-description">{{ reportContext.report.publicDescription }}</p>
            <dl class="detail-list">
              <div>
                <dt>Category</dt>
                <dd>{{ reportContext.categoryName || reportContext.report.categoryCode || 'Uncategorised' }}</dd>
              </div>
              <div>
                <dt>Date &amp; time</dt>
                <dd>{{ formatDateTime(reportContext.report.occurredAt) }}</dd>
              </div>
              <div>
                <dt>Location</dt>
                <dd>
                  {{ locationLabel(reportContext.report.eventLocationDescription, reportContext.report.eventLocationUnknown) }}
                  <span v-if="reportContext.locationName" class="muted">· {{ reportContext.locationName }}</span>
                </dd>
              </div>
              <div>
                <dt>Private identifiers</dt>
                <dd>{{ reportContext.report.privateIdentifiers || 'None recorded' }}</dd>
              </div>
              <div>
                <dt>Special care</dt>
                <dd>{{ reportContext.report.valuable ? 'Flagged as possibly valuable' : 'No special care noted' }}</dd>
              </div>
            </dl>

            <h4 class="review-subheading">Uploaded photos</h4>
            <div v-if="reportContext.report.images.length" class="review-photo-grid">
              <a
                v-for="image in reportContext.report.images"
                :key="image.imageId"
                :href="ownerImageUrl(reportContext.report.reportId, image.imageId)"
                target="_blank"
                rel="noreferrer"
              >
                <img
                  :src="ownerImageUrl(reportContext.report.reportId, image.imageId)"
                  :alt="image.altText || reportContext.report.title"
                  loading="lazy"
                />
              </a>
            </div>
            <p v-else class="muted">
              No photo was uploaded by the reporter. The public page uses a default illustration for this category.
            </p>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Reporter</h3>
            <dl v-if="reportContext.reporter" class="detail-list">
              <div>
                <dt>Name</dt>
                <dd>{{ reportContext.reporter.displayName }} · account #{{ reportContext.reporter.userId }}</dd>
              </div>
              <div>
                <dt>Email</dt>
                <dd>{{ reportContext.reporter.email }}</dd>
              </div>
              <div>
                <dt>Affiliation</dt>
                <dd>
                  {{ userLine(reportContext.reporter) || reportContext.reporter.affiliationType }}
                  ({{ humanize(reportContext.reporter.affiliationStatus) }})
                </dd>
              </div>
              <div v-if="reportContext.reporter.universityId">
                <dt>University ID</dt>
                <dd>{{ reportContext.reporter.universityId }}</dd>
              </div>
              <div>
                <dt>Account status</dt>
                <dd>{{ humanize(reportContext.reporter.accountStatus) }}</dd>
              </div>
            </dl>
            <p v-else class="muted">Reporter account details are unavailable.</p>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Claimant</h3>
            <dl class="detail-list">
              <div>
                <dt>Name</dt>
                <dd>{{ claim.claimantDisplayName }} · account #{{ claim.claimantId }}</dd>
              </div>
              <template v-if="selected.claimant">
                <div>
                  <dt>Email</dt>
                  <dd>{{ selected.claimant.email }}</dd>
                </div>
                <div>
                  <dt>Affiliation</dt>
                  <dd>
                    {{ userLine(selected.claimant) || selected.claimant.affiliationType }}
                    ({{ humanize(selected.claimant.affiliationStatus) }})
                  </dd>
                </div>
                <div v-if="selected.claimant.universityId">
                  <dt>University ID</dt>
                  <dd>{{ selected.claimant.universityId }}</dd>
                </div>
                <div>
                  <dt>Account status</dt>
                  <dd>{{ humanize(selected.claimant.accountStatus) }}</dd>
                </div>
              </template>
              <div>
                <dt>Claimant's private details</dt>
                <dd>{{ claim.privateSubmission }}</dd>
              </div>
              <div>
                <dt>Submitted</dt>
                <dd>{{ formatDateTime(claim.createdAt) }}</dd>
              </div>
            </dl>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Claimant declaration</h3>
            <template v-if="claim.declaration">
              <div class="declaration-box">
                <p class="eyebrow">Version {{ claim.declaration.declarationVersion }}</p>
                <p v-for="(paragraph, index) in declarationParagraphs(claim.declaration.declarationText)" :key="index">
                  {{ paragraph }}
                </p>
              </div>
              <dl class="detail-list">
                <div>
                  <dt>Typed signature</dt>
                  <dd><strong>{{ claim.declaration.typedSignature }}</strong></dd>
                </div>
                <div>
                  <dt>Signed by</dt>
                  <dd>{{ claim.declaration.claimantDisplayName }} · account #{{ claim.declaration.claimantId }}</dd>
                </div>
                <div>
                  <dt>Accepted</dt>
                  <dd>{{ formatDateTime(claim.declaration.acceptedAt) }}</dd>
                </div>
              </dl>
            </template>
            <p v-else class="notice notice-info">
              No claimant declaration is stored for this claim. It was submitted before declarations were introduced.
            </p>
          </section>

          <section v-if="claim.evidence.length" class="review-section">
            <h3 class="drawer-subheading">Private evidence</h3>
            <div v-if="claim.evidence.some((item) => item.mediaType.startsWith('image/'))" class="review-photo-grid">
              <figure v-for="evidence in claim.evidence.filter((item) => item.mediaType.startsWith('image/'))" :key="`preview-${evidence.evidenceId}`">
                <img
                  v-if="evidencePreviews[evidence.evidenceId]"
                  :src="evidencePreviews[evidence.evidenceId]"
                  alt="Claimant private evidence"
                />
                <div v-else class="muted">Loading preview…</div>
              </figure>
            </div>
            <ul class="evidence-list">
              <li v-for="evidence in claim.evidence" :key="evidence.evidenceId">
                <span>{{ evidence.mediaType }} · {{ Math.round(evidence.sizeBytes / 1024) }} KiB</span>
                <button
                  class="text-button"
                  type="button"
                  :disabled="evidenceLoading === evidence.evidenceId"
                  @click="downloadEvidence(evidence.evidenceId)"
                >
                  {{ evidenceLoading === evidence.evidenceId ? 'Preparing…' : 'Download' }}
                </button>
              </li>
            </ul>
          </section>

          <section v-if="claim.claimantResponses.length" class="review-section">
            <h3 class="drawer-subheading">Claimant responses</h3>
            <ul class="response-list">
              <li v-for="response in claim.claimantResponses" :key="response.responseId">
                <p>{{ response.responseText }}</p>
                <span class="muted">{{ formatDateTime(response.createdAt) }}</span>
              </li>
            </ul>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Matching information</h3>
            <ul v-if="reportContext.matches.length" class="review-list">
              <li v-for="match in reportContext.matches" :key="match.suggestionId">
                <div>
                  <strong>{{ match.lostTitle }}</strong>
                  <span class="muted"> ↔ </span>
                  <strong>{{ match.foundTitle }}</strong>
                  <p class="muted">
                    Score {{ Number(match.score).toFixed(2) }} · {{ humanize(match.strength) }} ·
                    {{ humanize(match.reviewStatus) }}{{ match.currentSnapshot ? '' : ' · replaced snapshot' }}
                  </p>
                </div>
              </li>
            </ul>
            <p v-else class="muted">No suggested matches involve this report.</p>
            <template v-if="selected.otherClaims.length">
              <h4 class="review-subheading">Other claims on this item</h4>
              <ul class="review-list">
                <li v-for="other in selected.otherClaims" :key="other.claimId">
                  <span>Claim #{{ other.claimId }} · {{ other.claimantDisplayName }}</span>
                  <StatusBadge :status="other.status" subtle />
                </li>
              </ul>
            </template>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Custody and safekeeping</h3>
            <CustodyPanel
              :report-id="reportContext.report.reportId"
              @updated="refreshContext"
            />
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Decision checks</h3>
            <ul class="check-list">
              <li
                v-for="check in selected.decisionChecks"
                :key="check.code"
                :class="{
                  'check-pass': check.passed,
                  'check-blocker': !check.passed && check.severity === 'BLOCKER',
                  'check-warning': !check.passed && check.severity === 'WARNING',
                }"
              >
                <ShieldCheck :size="15" aria-hidden="true" />
                <div>
                  <strong>{{ check.label }}</strong>
                  <p>{{ check.message }}</p>
                </div>
              </li>
            </ul>
          </section>

          <h3 class="drawer-subheading">Decision timeline</h3>
          <ol class="timeline">
            <li v-for="entry in claim.statusHistory" :key="entry.historyId">
              <span class="timeline-dot" aria-hidden="true" />
              <div>
                <strong>{{ humanize(entry.toStatus) }}</strong>
                <p class="muted">{{ formatDateTime(entry.changedAt) }}</p>
                <p v-if="entry.decisionReason">{{ entry.decisionReason }}</p>
              </div>
            </li>
          </ol>

          <template v-if="selected.decisionOpen">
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
              <p v-if="approvalBlocked" class="notice notice-error">
                {{ selected.approvalBlockers.join(' ') }}
              </p>
              <label>
                <span>Decision reason</span>
                <textarea v-model="decisionReason" rows="3" maxlength="1000" placeholder="Required when you approve, reject, or ask for more information." />
              </label>
              <ErrorNotice v-if="detailError" :message="detailError" />
              <div class="button-row">
                <button class="button button-primary" type="submit" :disabled="actionLoading || approvalBlocked">
                  <Check :size="16" aria-hidden="true" />
                  {{ actionLoading ? 'Saving decision…' : 'Save decision' }}
                </button>
                <button class="button button-secondary" type="button" @click="closeSelected">
                  <X :size="16" aria-hidden="true" /> Close
                </button>
              </div>
            </form>
          </template>
          <ErrorNotice v-else-if="detailError" :message="detailError" />
        </template>
      </aside>
    </div>
  </div>
</template>
