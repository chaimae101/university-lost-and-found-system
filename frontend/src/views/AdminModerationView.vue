<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Check, ClipboardCheck, Eye, RefreshCw, X } from '@lucide/vue'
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
import { formatDateTime, humanize, locationLabel } from '../lib/format'
import { ownerImageUrl } from '../lib/images'
import { useToastStore } from '../stores/toast'
import type { Page, PublicItem, ReportReviewContext, ReviewUserSummary } from '../types/api'

const toasts = useToastStore()
const queue = ref<PublicItem[]>([])
const selected = ref<ReportReviewContext | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const actionLoading = ref(false)
const error = ref('')
const detailError = ref('')
const status = ref('SUBMITTED')
const kind = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const moderationStatus = ref('PUBLISHED')
const reason = ref('')

const publishBlocked = computed(
  () => moderationStatus.value === 'PUBLISHED' && selected.value?.publishAllowed === false,
)

function userLine(user: ReviewUserSummary): string {
  return [user.affiliationType, user.department].filter(Boolean).join(' · ')
}

async function fetchQueue(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = {
      status: status.value,
      page: page.value,
      size: 12,
    }
    if (kind.value) params.kind = kind.value
    const { data } = await api.get<Page<PublicItem>>('/api/v1/admin/reports', { params })
    queue.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function openReport(reportId: number): Promise<void> {
  detailLoading.value = true
  detailError.value = ''
  reason.value = ''
  try {
    const { data } = await api.get<ReportReviewContext>(
      `/api/v1/admin/reports/${reportId}/review-context`,
    )
    selected.value = data
    moderationStatus.value = defaultModerationTarget(data.report.publicationStatus)
  } catch (caught) {
    // The drawer is not open when loading fails, so surface the error on the page.
    selected.value = null
    error.value = `Could not open report #${reportId}: ${errorMessage(caught)}`
  } finally {
    detailLoading.value = false
  }
}

async function refreshSelected(): Promise<void> {
  if (!selected.value) return
  const reportId = selected.value.report.reportId
  try {
    const { data } = await api.get<ReportReviewContext>(
      `/api/v1/admin/reports/${reportId}/review-context`,
    )
    if (selected.value?.report.reportId === reportId) {
      selected.value = data
    }
  } catch {
    // Keep the last loaded context; custody errors are shown inside the panel.
  }
}

function defaultModerationTarget(current: string): string {
  if (current === 'SUBMITTED' || current === 'IN_REVIEW') return 'PUBLISHED'
  if (current === 'PUBLISHED') return 'ARCHIVED'
  return 'IN_REVIEW'
}

function closeSelected(): void {
  selected.value = null
  detailError.value = ''
}

async function moderate(): Promise<void> {
  if (!selected.value) return
  if (['REJECTED'].includes(moderationStatus.value) && !reason.value.trim()) {
    detailError.value = 'Give a reason for rejecting the report.'
    return
  }
  if (publishBlocked.value) {
    detailError.value =
      selected.value.blockers.join(' ') || 'Resolve the listed issues before publishing this report.'
    return
  }
  actionLoading.value = true
  detailError.value = ''
  try {
    await api.patch(`/api/v1/admin/reports/${selected.value.report.reportId}/moderation`, {
      status: moderationStatus.value,
      reason: reason.value.trim() || null,
    })
    toasts.push(`Report moved to ${moderationStatus.value.toLowerCase().replace('_', ' ')}.`, 'success')
    selected.value = null
    await fetchQueue()
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

useDrawerFocus(drawerEl, () => selected.value !== null, closeSelected)

onMounted(fetchQueue)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Report moderation"
      description="Review the complete report and its uploaded photos before publishing. Incomplete reports are held back until the listed issues are fixed."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="fetchQueue">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh list
        </button>
      </template>
    </PageHeader>
    <AdminTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Status</span>
          <select v-model="status" @change="page = 0; fetchQueue()">
            <option value="SUBMITTED">Submitted</option>
            <option value="IN_REVIEW">In review</option>
            <option value="PUBLISHED">Published</option>
            <option value="REJECTED">Rejected</option>
            <option value="EXPIRED">Expired</option>
            <option value="ARCHIVED">Archived</option>
          </select>
        </label>
        <label>
          <span>Type</span>
          <select v-model="kind" @change="page = 0; fetchQueue()">
            <option value="">All types</option>
            <option value="LOST">Lost</option>
            <option value="FOUND">Found</option>
          </select>
        </label>
      </div>
      <span class="results-count">{{ totalItems }} reports</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="queue.length" class="moderation-list">
        <article v-for="notice in queue" :key="notice.reportId" class="moderation-card">
          <div class="moderation-main">
            <div class="ledger-row-topline">
              <span class="kind-stamp" :class="`kind-${notice.reportKind.toLowerCase()}`">
                {{ notice.reportKind === 'LOST' ? 'Lost' : 'Found' }}
              </span>
              <span class="ledger-ref">Report no. {{ notice.reportId }}</span>
              <StatusBadge :status="notice.publicationStatus" />
            </div>
            <h2>{{ notice.title }}</h2>
            <p class="muted">
              {{ notice.categoryName }} · {{ locationLabel(notice.eventLocationDescription, notice.eventLocationUnknown) }}
            </p>
            <p class="ledger-excerpt">{{ notice.publicDescription }}</p>
          </div>
          <button class="button button-secondary button-compact" type="button" @click="openReport(notice.reportId)">
            <Eye :size="16" aria-hidden="true" /> Review report
          </button>
        </article>
      </div>
      <EmptyState
        v-else
        title="No reports in this queue"
        message="Try another status, or refresh to see reports at other stages."
      />
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchQueue()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer drawer-wide" role="dialog" aria-modal="true" aria-label="Moderation details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Report no. {{ selected.report.reportId }}</p>
            <h2>{{ selected.report.title }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close moderation details" @click="closeSelected">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <div class="review-item-heading">
            <span class="kind-stamp" :class="`kind-${selected.report.reportKind.toLowerCase()}`">
              {{ selected.report.reportKind === 'LOST' ? 'Lost' : 'Found' }}
            </span>
            <StatusBadge :status="selected.report.publicationStatus" />
            <StatusBadge
              v-if="selected.report.reportKind === 'FOUND' && selected.report.foundItemStatus"
              :status="selected.report.foundItemStatus"
              subtle
            />
          </div>

          <section class="review-section">
            <h3 class="drawer-subheading">Report details</h3>
            <dl class="detail-list">
              <div>
                <dt>Category</dt>
                <dd>{{ selected.categoryName || selected.report.categoryCode || 'Uncategorised' }}</dd>
              </div>
              <div>
                <dt>Public description</dt>
                <dd>{{ selected.report.publicDescription }}</dd>
              </div>
              <div>
                <dt>Private identifiers</dt>
                <dd>{{ selected.report.privateIdentifiers || 'None provided' }}</dd>
              </div>
              <div>
                <dt>Occurred</dt>
                <dd>{{ formatDateTime(selected.report.occurredAt) }}</dd>
              </div>
              <div>
                <dt>Location</dt>
                <dd>
                  {{ locationLabel(selected.report.eventLocationDescription, selected.report.eventLocationUnknown) }}
                  <span v-if="selected.locationName" class="muted">· {{ selected.locationName }}</span>
                </dd>
              </div>
              <div v-if="selected.report.reportKind === 'FOUND'">
                <dt>Special care</dt>
                <dd>{{ selected.report.valuable ? 'Flagged as possibly valuable' : 'No special care noted' }}</dd>
              </div>
              <div v-if="selected.report.reportKind === 'FOUND'">
                <dt>Storage arrangement</dt>
                <dd>
                  {{ selected.safekeeping?.currentCustody?.arrangementName || selected.report.storageArrangementCode || 'Not recorded' }}
                </dd>
              </div>
            </dl>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Uploaded photos</h3>
            <div v-if="selected.report.images.length" class="review-photo-grid">
              <a
                v-for="image in selected.report.images"
                :key="image.imageId"
                :href="ownerImageUrl(selected.report.reportId, image.imageId)"
                target="_blank"
                rel="noreferrer"
              >
                <img
                  :src="ownerImageUrl(selected.report.reportId, image.imageId)"
                  :alt="image.altText || selected.report.title"
                  loading="lazy"
                />
              </a>
            </div>
            <p v-else class="notice notice-warning">
              No photo was uploaded for this report. Publishing will show a default category illustration instead of an item photo.
            </p>
            <p v-if="selected.report.images.length" class="photo-origin-note">
              {{ selected.report.images.length }} photo{{ selected.report.images.length === 1 ? '' : 's' }} uploaded by the reporter. Select a photo to open it full size.
            </p>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Reporter</h3>
            <dl v-if="selected.reporter" class="detail-list">
              <div>
                <dt>Name</dt>
                <dd>{{ selected.reporter.displayName }} · account #{{ selected.reporter.userId }}</dd>
              </div>
              <div>
                <dt>Email</dt>
                <dd>{{ selected.reporter.email }}</dd>
              </div>
              <div>
                <dt>Affiliation</dt>
                <dd>
                  {{ userLine(selected.reporter) || selected.reporter.affiliationType }}
                  ({{ humanize(selected.reporter.affiliationStatus) }})
                </dd>
              </div>
              <div v-if="selected.reporter.universityId">
                <dt>University ID</dt>
                <dd>{{ selected.reporter.universityId }}</dd>
              </div>
              <div>
                <dt>Account status</dt>
                <dd>{{ humanize(selected.reporter.accountStatus) }}</dd>
              </div>
            </dl>
            <p v-else class="muted">Reporter account details are unavailable.</p>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Publishing checklist</h3>
            <ul class="check-list">
              <li
                v-for="check in selected.publishChecks"
                :key="check.code"
                :class="{
                  'check-pass': check.passed,
                  'check-blocker': !check.passed && check.severity === 'BLOCKER',
                  'check-warning': !check.passed && check.severity === 'WARNING',
                }"
              >
                <Check :size="15" aria-hidden="true" />
                <div>
                  <strong>{{ check.label }}</strong>
                  <p>{{ check.message }}</p>
                </div>
              </li>
            </ul>
            <p v-if="!selected.publishAllowed" class="notice notice-error">
              This report cannot be published until these issues are fixed:
              {{ selected.blockers.join(' ') }}
            </p>
          </section>

          <section v-if="selected.report.reportKind === 'FOUND'" class="review-section">
            <h3 class="drawer-subheading">Custody and safekeeping</h3>
            <CustodyPanel :report-id="selected.report.reportId" @updated="refreshSelected" />
          </section>

          <section v-if="selected.claims.length" class="review-section">
            <h3 class="drawer-subheading">Claims on this item</h3>
            <ul class="review-list">
              <li v-for="item in selected.claims" :key="item.claimId">
                <span>Claim #{{ item.claimId }} · {{ item.claimantDisplayName }}</span>
                <StatusBadge :status="item.status" subtle />
              </li>
            </ul>
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Matching information</h3>
            <ul v-if="selected.matches.length" class="review-list">
              <li v-for="match in selected.matches" :key="match.suggestionId">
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
          </section>

          <section class="review-section">
            <h3 class="drawer-subheading">Status history</h3>
            <ol class="timeline">
              <li v-for="entry in selected.statusHistory" :key="entry.historyId">
                <span class="timeline-dot" aria-hidden="true" />
                <div>
                  <strong>{{ humanize(entry.toStatus) }}</strong>
                  <p class="muted">
                    {{ formatDateTime(entry.changedAt) }}
                    <span v-if="entry.changedByName"> · {{ entry.changedByName }}</span>
                  </p>
                  <p v-if="entry.reason">{{ entry.reason }}</p>
                </div>
              </li>
            </ol>
          </section>

          <h3 class="drawer-subheading">Moderation decision</h3>
          <form class="stack-form" @submit.prevent="moderate">
            <label>
              <span>New status</span>
              <select v-model="moderationStatus">
                <option
                  v-if="['SUBMITTED', 'IN_REVIEW'].includes(selected.report.publicationStatus)"
                  value="PUBLISHED"
                  :disabled="!selected.publishAllowed"
                >
                  Publish{{ selected.publishAllowed ? '' : ' (resolve publishing issues first)' }}
                </option>
                <option v-if="['SUBMITTED', 'IN_REVIEW'].includes(selected.report.publicationStatus)" value="REJECTED">Reject</option>
                <option v-if="selected.report.publicationStatus === 'SUBMITTED'" value="IN_REVIEW">Move to review</option>
                <option v-if="selected.report.publicationStatus === 'IN_REVIEW'" value="SUBMITTED">Return to submitted</option>
                <option v-if="selected.report.publicationStatus === 'PUBLISHED'" value="EXPIRED">Expire</option>
                <option v-if="selected.report.publicationStatus === 'PUBLISHED'" value="ARCHIVED">Archive</option>
              </select>
            </label>
            <p v-if="publishBlocked" class="notice notice-error">
              {{ selected.blockers.join(' ') }}
            </p>
            <label>
              <span>Reason</span>
              <textarea v-model="reason" rows="3" maxlength="1000" placeholder="Why are you making this change?" />
            </label>
            <ErrorNotice v-if="detailError" :message="detailError" />
            <div class="button-row">
              <button class="button button-primary" type="submit" :disabled="actionLoading || publishBlocked">
                <Check :size="16" aria-hidden="true" />
                {{ actionLoading ? 'Saving…' : 'Save decision' }}
              </button>
              <button class="button button-secondary" type="button" @click="closeSelected">
                <X :size="16" aria-hidden="true" /> Close
              </button>
            </div>
          </form>
          <p class="view-footnote">
            <ClipboardCheck :size="15" aria-hidden="true" />
            Moderation changes whether a report is public. It does not edit report details or decide claims; custody changes are recorded separately in the history.
          </p>
        </template>
      </aside>
    </div>
  </div>
</template>
