<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Check, ClipboardCheck, Eye, RefreshCw, X } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDateTime } from '../lib/format'
import { useToastStore } from '../stores/toast'
import type { OwnedReport, Page, PublicItem } from '../types/api'

const toasts = useToastStore()
const queue = ref<PublicItem[]>([])
const selected = ref<OwnedReport | null>(null)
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
    const { data } = await api.get<OwnedReport>(`/api/v1/admin/reports/${reportId}`)
    selected.value = data
    moderationStatus.value = defaultModerationTarget(data.publicationStatus)
  } catch (caught) {
    // The drawer is not open when loading fails, so surface the error on the page.
    selected.value = null
    error.value = `Could not open report #${reportId}: ${errorMessage(caught)}`
  } finally {
    detailLoading.value = false
  }
}

function defaultModerationTarget(current: string): string {
  if (current === 'SUBMITTED' || current === 'IN_REVIEW') return 'PUBLISHED'
  if (current === 'PUBLISHED') return 'ARCHIVED'
  return 'IN_REVIEW'
}

async function moderate(): Promise<void> {
  if (!selected.value) return
  if (['REJECTED'].includes(moderationStatus.value) && !reason.value.trim()) {
    detailError.value = 'Give a reason for rejecting the report.'
    return
  }
  actionLoading.value = true
  detailError.value = ''
  try {
    await api.patch(`/api/v1/admin/reports/${selected.value.reportId}/moderation`, {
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

useDrawerFocus(drawerEl, () => selected.value !== null, () => {
  selected.value = null
})

onMounted(fetchQueue)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Report moderation"
      description="Check the public details and private identifiers before a report goes public."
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
            <p class="muted">{{ notice.categoryName }} · {{ notice.eventLocationDescription }}</p>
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

    <div v-if="selected" class="drawer-backdrop" @click.self="selected = null">
      <aside ref="drawerEl" class="detail-drawer drawer-wide" role="dialog" aria-modal="true" aria-label="Moderation details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Report no. {{ selected.reportId }}</p>
            <h2>{{ selected.title }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close moderation details" @click="selected = null">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <StatusBadge :status="selected.publicationStatus" />
          <dl class="detail-list">
            <div>
              <dt>Type</dt>
              <dd>{{ selected.reportKind === 'LOST' ? 'Lost' : 'Found' }}</dd>
            </div>
            <div>
              <dt>Public description</dt>
              <dd>{{ selected.publicDescription }}</dd>
            </div>
            <div>
              <dt>Private identifiers</dt>
              <dd>{{ selected.privateIdentifiers || 'None provided' }}</dd>
            </div>
            <div>
              <dt>Occurred</dt>
              <dd>{{ formatDateTime(selected.occurredAt) }}</dd>
            </div>
            <div>
              <dt>Location</dt>
              <dd>{{ selected.eventLocationDescription }}</dd>
            </div>
            <div v-if="selected.storageArrangementCode">
              <dt>Storage arrangement</dt>
              <dd>{{ selected.storageArrangementCode }}</dd>
            </div>
          </dl>

          <h3 class="drawer-subheading">Moderation decision</h3>
          <form class="stack-form" @submit.prevent="moderate">
            <label>
              <span>New status</span>
              <select v-model="moderationStatus">
                <option v-if="['SUBMITTED', 'IN_REVIEW'].includes(selected.publicationStatus)" value="PUBLISHED">Publish</option>
                <option v-if="['SUBMITTED', 'IN_REVIEW'].includes(selected.publicationStatus)" value="REJECTED">Reject</option>
                <option v-if="selected.publicationStatus === 'SUBMITTED'" value="IN_REVIEW">Move to review</option>
                <option v-if="selected.publicationStatus === 'IN_REVIEW'" value="SUBMITTED">Return to submitted</option>
                <option v-if="selected.publicationStatus === 'PUBLISHED'" value="EXPIRED">Expire</option>
                <option v-if="selected.publicationStatus === 'PUBLISHED'" value="ARCHIVED">Archive</option>
              </select>
            </label>
            <label>
              <span>Reason</span>
              <textarea v-model="reason" rows="3" maxlength="1000" placeholder="Why are you making this change?" />
            </label>
            <ErrorNotice v-if="detailError" :message="detailError" />
            <div class="button-row">
              <button class="button button-primary" type="submit" :disabled="actionLoading">
                <Check :size="16" aria-hidden="true" />
                {{ actionLoading ? 'Saving…' : 'Save decision' }}
              </button>
              <button class="button button-secondary" type="button" @click="selected = null">
                <X :size="16" aria-hidden="true" /> Close
              </button>
            </div>
          </form>
          <p class="view-footnote">
            <ClipboardCheck :size="15" aria-hidden="true" />
            Moderation only changes whether a report is public. It does not change claims, handovers, or report details.
          </p>
        </template>
      </aside>
    </div>
  </div>
</template>
