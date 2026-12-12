<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Eye, FilePlus2, Pencil, RefreshCw, Undo2, WalletCards } from '@lucide/vue'
import AccountTabs from '../components/AccountTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import ReportImageManager from '../components/ReportImageManager.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDate, humanize } from '../lib/format'
import { useToastStore } from '../stores/toast'
import type { OwnedReport, Page } from '../types/api'

const toasts = useToastStore()
const reports = ref<OwnedReport[]>([])
const selected = ref<OwnedReport | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const kind = ref('')
const status = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)

async function fetchReports(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 10 }
    if (kind.value) params.kind = kind.value
    if (status.value) params.status = status.value
    const { data } = await api.get<Page<OwnedReport>>('/api/v1/reports/mine', { params })
    reports.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function openDetails(reportId: number): Promise<void> {
  detailLoading.value = true
  try {
    const { data } = await api.get<OwnedReport>(`/api/v1/reports/${reportId}`)
    selected.value = data
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    detailLoading.value = false
  }
}

async function withdraw(report: OwnedReport): Promise<void> {
  if (!window.confirm(`Withdraw “${report.title}” from the public ledger?`)) return
  try {
    await api.delete(`/api/v1/reports/${report.reportId}`)
    toasts.push('Notice withdrawn.', 'success')
    selected.value = null
    await fetchReports()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function markRecovered(report: OwnedReport): Promise<void> {
  const reason = window.prompt('Why is this lost item marked recovered?', 'The owner recovered the item.')
  if (reason === null) return
  try {
    await api.post(`/api/v1/reports/${report.reportId}/recovery`, { reason })
    toasts.push('Lost item marked recovered.', 'success')
    selected.value = null
    await fetchReports()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

function changePage(nextPage: number): void {
  page.value = nextPage
  void fetchReports()
}

onMounted(fetchReports)
</script>

<template>
  <div class="account-view">
    <PageHeader
      eyebrow="My desk"
      title="My reports"
      description="Every notice you have posted, its moderation state, and the actions still available to you."
    >
      <template #actions>
        <RouterLink class="button button-primary" :to="{ name: 'report-create' }">
          <FilePlus2 :size="17" aria-hidden="true" /> New notice
        </RouterLink>
      </template>
    </PageHeader>
    <AccountTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Type</span>
          <select v-model="kind" @change="page = 0; fetchReports()">
            <option value="">All</option>
            <option value="LOST">Lost</option>
            <option value="FOUND">Found</option>
          </select>
        </label>
        <label>
          <span>Status</span>
          <select v-model="status" @change="page = 0; fetchReports()">
            <option value="">Any status</option>
            <option value="SUBMITTED">Submitted</option>
            <option value="IN_REVIEW">In review</option>
            <option value="PUBLISHED">Published</option>
            <option value="REJECTED">Rejected</option>
            <option value="WITHDRAWN">Withdrawn</option>
            <option value="EXPIRED">Expired</option>
            <option value="ARCHIVED">Archived</option>
          </select>
        </label>
      </div>
      <button class="button button-ghost button-compact" type="button" @click="fetchReports">
        <RefreshCw :size="16" aria-hidden="true" /> Refresh
      </button>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="reports.length" class="ledger-list">
        <article v-for="report in reports" :key="report.reportId" class="ledger-row">
          <div class="ledger-row-main">
            <div class="ledger-row-topline">
              <span class="kind-stamp" :class="`kind-${report.reportKind.toLowerCase()}`">
                {{ report.reportKind === 'LOST' ? 'Lost' : 'Found' }}
              </span>
              <span class="ledger-ref">Notice no. {{ report.reportId }}</span>
              <StatusBadge :status="report.publicationStatus" />
              <StatusBadge
                v-if="report.reportKind === 'LOST' && report.recoveryStatus"
                :status="report.recoveryStatus"
                subtle
              />
              <StatusBadge
                v-if="report.reportKind === 'FOUND' && report.foundItemStatus"
                :status="report.foundItemStatus"
                subtle
              />
            </div>
            <h2>{{ report.title }}</h2>
            <p class="muted">
              {{ formatDate(report.occurredAt) }} · {{ report.eventLocationDescription }}
            </p>
            <p class="ledger-excerpt">{{ report.publicDescription }}</p>
          </div>
          <div class="ledger-row-actions">
            <button class="button button-ghost button-compact" type="button" @click="openDetails(report.reportId)">
              <Eye :size="16" aria-hidden="true" /> Details
            </button>
            <RouterLink
              v-if="['SUBMITTED', 'IN_REVIEW', 'PUBLISHED'].includes(report.publicationStatus)"
              class="button button-ghost button-compact"
              :to="{ name: 'report-edit', params: { id: report.reportId } }"
            >
              <Pencil :size="16" aria-hidden="true" /> Edit
            </RouterLink>
            <RouterLink
              v-if="report.publicationStatus === 'PUBLISHED'"
              class="button button-ghost button-compact"
              :to="{ name: 'item-detail', params: { id: report.reportId } }"
            >
              Public view
            </RouterLink>
            <button
              v-if="report.reportKind === 'LOST' && report.recoveryStatus === 'OPEN'"
              class="button button-ghost button-compact"
              type="button"
              @click="markRecovered(report)"
            >
              <Undo2 :size="16" aria-hidden="true" /> Recovered
            </button>
            <button
              v-if="!['WITHDRAWN', 'ARCHIVED', 'EXPIRED'].includes(report.publicationStatus)"
              class="button button-ghost button-compact danger-text"
              type="button"
              @click="withdraw(report)"
            >
              Withdraw
            </button>
          </div>
        </article>
      </div>
      <EmptyState
        v-else
        title="Your desk drawer is empty"
        message="Post a lost or found notice and it will appear here with its review status."
      >
        <RouterLink class="button button-primary" :to="{ name: 'report-create' }">
          Post the first notice
        </RouterLink>
      </EmptyState>
    </template>

    <PaginationBar
      :page="page"
      :total-pages="totalPages"
      :total-items="totalItems"
      @change="changePage"
    />

    <div v-if="selected" class="drawer-backdrop" @click.self="selected = null">
      <aside class="detail-drawer" aria-label="Report details">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Notice no. {{ selected.reportId }}</p>
            <h2>{{ selected.title }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close details" @click="selected = null">
            ✕
          </button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <StatusBadge :status="selected.publicationStatus" />
          <StatusBadge
            v-if="selected.reportKind === 'LOST' && selected.recoveryStatus"
            :status="selected.recoveryStatus"
            subtle
          />
          <StatusBadge
            v-if="selected.reportKind === 'FOUND' && selected.foundItemStatus"
            :status="selected.foundItemStatus"
            subtle
          />
          <h3 class="drawer-subheading">Photos</h3>
          <ReportImageManager
            :report-id="selected.reportId"
            :images="selected.images"
            :editable="['SUBMITTED', 'IN_REVIEW', 'PUBLISHED'].includes(selected.publicationStatus)"
            @updated="selected.images = $event"
          />
          <dl class="detail-list">
            <div>
              <dt>Type</dt>
              <dd>{{ humanize(selected.reportKind) }}</dd>
            </div>
            <div>
              <dt>Occurred</dt>
              <dd>{{ formatDate(selected.occurredAt) }}</dd>
            </div>
            <div>
              <dt>Location</dt>
              <dd>{{ selected.eventLocationDescription }}</dd>
            </div>
            <div>
              <dt>Public description</dt>
              <dd>{{ selected.publicDescription }}</dd>
            </div>
            <div>
              <dt>Private identifiers</dt>
              <dd>{{ selected.privateIdentifiers || 'None recorded' }}</dd>
            </div>
            <div v-if="selected.foundItemStatus">
              <dt>Found-item state</dt>
              <dd>{{ humanize(selected.foundItemStatus) }}</dd>
            </div>
            <div v-if="selected.storageArrangementCode">
              <dt>Storage arrangement</dt>
              <dd>{{ humanize(selected.storageArrangementCode) }}</dd>
            </div>
            <div v-if="selected.reportKind === 'FOUND'">
              <dt>Special safekeeping</dt>
              <dd>{{ selected.valuable ? 'Potentially valuable — confirm procedure with staff' : 'Not flagged' }}</dd>
            </div>
          </dl>
          <div class="button-row">
            <RouterLink
              v-if="selected.publicationStatus === 'PUBLISHED'"
              class="button button-secondary"
              :to="{ name: 'item-detail', params: { id: selected.reportId } }"
            >
              Open public notice
            </RouterLink>
            <button
              v-if="selected.reportKind === 'LOST' && selected.recoveryStatus === 'OPEN'"
              class="button button-secondary"
              type="button"
              @click="markRecovered(selected)"
            >
              Mark recovered
            </button>
            <button
              v-if="!['WITHDRAWN', 'ARCHIVED', 'EXPIRED'].includes(selected.publicationStatus)"
              class="button button-secondary danger-text"
              type="button"
              @click="withdraw(selected)"
            >
              Withdraw notice
            </button>
          </div>
        </template>
      </aside>
    </div>

    <p class="view-footnote">
      <WalletCards :size="15" aria-hidden="true" />
      Private identifiers are shown only in this owner view and to authorised reviewers.
    </p>
  </div>
</template>
