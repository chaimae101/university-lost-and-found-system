<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowRight,
  Bell,
  Eye,
  FilePlus2,
  Handshake,
  PackageCheck,
  Pencil,
  RefreshCw,
  Sparkles,
  Undo2,
  WalletCards,
} from '@lucide/vue'
import AccountTabs from '../components/AccountTabs.vue'
import CountUp from '../components/CountUp.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PaginationBar from '../components/PaginationBar.vue'
import ReportImageManager from '../components/ReportImageManager.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDate, humanize, locationLabel } from '../lib/format'
import {
  imageOriginAfterChange,
  ownerImageUrl,
  uploadedImages,
  usesDefaultImage,
} from '../lib/images'
import { itemPhoto, photoForKey } from '../lib/photos'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
import type { OwnedReport, Page, ReportImage, ReportImageOrigin } from '../types/api'
import heroStudents from '../assets/photos/hero-students.webp'

const auth = useAuthStore()
const toasts = useToastStore()
const route = useRoute()
const router = useRouter()
const reports = ref<OwnedReport[]>([])
const selected = ref<OwnedReport | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const error = ref('')
const kind = ref('')
const status = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const summary = ref({ claims: 0, handovers: 0, notifications: 0 })

const firstName = computed(() => auth.displayName.split(' ')[0] || 'there')
const nextStep = computed(() => {
  if (summary.value.claims > 0) return 'A private claim is being reviewed by staff.'
  if (summary.value.handovers > 0) return 'You have a handover appointment scheduled.'
  if (totalItems.value > 0) return 'Your reports are on the public board. Keep an eye out for new possible matches.'
  return 'Post your first lost or found report and let the campus help.'
})

function reportThumb(report: OwnedReport): string {
  const lead = uploadedImages(report.images)[0]
  if (lead) return ownerImageUrl(report.reportId, lead.imageId)
  return photoForKey(report.defaultImageKey) ?? itemPhoto(report)
}

function updateReportImages(
  report: OwnedReport,
  images: ReportImage[],
  origin?: ReportImageOrigin,
): void {
  report.images = images
  report.imageOrigin =
    origin ?? imageOriginAfterChange(images, report.defaultImageKey)
}

function selectedImagesUpdated(images: ReportImage[], origin: ReportImageOrigin): void {
  if (!selected.value) return
  updateReportImages(selected.value, images, origin)
  const row = reports.value.find((report) => report.reportId === selected.value?.reportId)
  if (row) updateReportImages(row, images, origin)
}

async function fetchSummary(): Promise<void> {
  try {
    const [claims, handovers, notifications] = await Promise.all([
      api.get<{ totalItems: number }>('/api/v1/claims', { params: { size: 1 } }),
      api.get<{ totalItems: number }>('/api/v1/handovers/mine', { params: { size: 1 } }),
      api.get<{ unreadCount: number }>('/api/v1/notifications/unread-count'),
    ])
    summary.value = {
      claims: claims.data.totalItems,
      handovers: handovers.data.totalItems,
      notifications: notifications.data.unreadCount,
    }
  } catch {
    // The report list is the primary content; summary cards are supplementary.
  }
}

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

function parseQueryId(value: unknown): number | null {
  const candidate = Array.isArray(value) ? value[0] : value
  if (typeof candidate !== 'string' || !/^\d+$/.test(candidate)) return null
  const parsed = Number(candidate)
  return Number.isSafeInteger(parsed) && parsed > 0 ? parsed : null
}

function clearReportQuery(): void {
  if (route.query.report === undefined) return
  const query = { ...route.query }
  delete query.report
  void router.replace({ query })
}

function closeSelected(): void {
  selected.value = null
  clearReportQuery()
}

useDrawerFocus(drawerEl, () => selected.value !== null, closeSelected)

async function openDetails(reportId: number): Promise<void> {
  detailLoading.value = true
  try {
    const { data } = await api.get<OwnedReport>(`/api/v1/reports/${reportId}`)
    selected.value = data
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
    clearReportQuery()
  } finally {
    detailLoading.value = false
  }
}

async function openFromQuery(): Promise<void> {
  const reportId = parseQueryId(route.query.report)
  if (!reportId) return
  if (selected.value?.reportId === reportId) return
  await openDetails(reportId)
}

function canWithdraw(report: OwnedReport): boolean {
  if (!['SUBMITTED', 'IN_REVIEW', 'PUBLISHED'].includes(report.publicationStatus)) return false
  if (report.reportKind === 'LOST' && report.recoveryStatus === 'RECOVERED') return false
  if (
    report.reportKind === 'FOUND' &&
    ['RESERVED_FOR_COLLECTION', 'RETURNED'].includes(report.foundItemStatus ?? '')
  ) {
    return false
  }
  return true
}

async function withdraw(report: OwnedReport): Promise<void> {
  if (!window.confirm(`Withdraw “${report.title}” from the public board?`)) return
  try {
    await api.delete(`/api/v1/reports/${report.reportId}`)
    toasts.push('Report withdrawn.', 'success')
    closeSelected()
    await fetchReports()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function markRecovered(report: OwnedReport): Promise<void> {
  const reason = window.prompt('Why is this lost item marked as recovered?', 'The owner got the item back.')
  if (reason === null) return
  try {
    await api.post(`/api/v1/reports/${report.reportId}/recovery`, { reason })
    toasts.push('Lost item marked as recovered.', 'success')
    closeSelected()
    await fetchReports()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

function changePage(nextPage: number): void {
  page.value = nextPage
  void fetchReports()
}

onMounted(async () => {
  void fetchSummary()
  await fetchReports()
  await openFromQuery()
})

watch(
  () => route.query.report,
  () => {
    void openFromQuery()
  },
)
</script>

<template>
  <div class="account-view">
    <section class="desk-hero">
      <div class="desk-hero-copy">
        <p class="eyebrow">My desk</p>
        <h1>Welcome back,<br />{{ firstName }}.</h1>
        <p>
          Everything you have posted, claimed, matched, and picked up is here. Pick up where you
          left off, or start a new report for the campus.
        </p>
        <div class="button-row">
          <RouterLink class="button button-primary" :to="{ name: 'report-create', query: { kind: 'LOST' } }">
            <FilePlus2 :size="16" aria-hidden="true" /> Report a lost item
          </RouterLink>
          <RouterLink class="button button-secondary" :to="{ name: 'report-create', query: { kind: 'FOUND' } }">
            <Sparkles :size="16" aria-hidden="true" /> Report a found item
          </RouterLink>
        </div>
      </div>
      <div class="desk-hero-art">
        <img :src="heroStudents" alt="Students studying together on campus" />
      </div>
    </section>

    <div class="desk-stat-grid">
      <RouterLink class="desk-stat-card" :to="{ name: 'my-reports' }">
        <span>
          <span class="desk-stat-value"><CountUp :value="totalItems" /></span>
          <span class="desk-stat-label">My reports</span>
          <span class="desk-stat-detail">Lost and found reports</span>
        </span>
        <FilePlus2 :size="18" aria-hidden="true" />
      </RouterLink>
      <RouterLink class="desk-stat-card" :to="{ name: 'my-claims' }">
        <span>
          <span class="desk-stat-value"><CountUp :value="summary.claims" /></span>
          <span class="desk-stat-label">Private claims</span>
          <span class="desk-stat-detail">Ownership reviews in progress</span>
        </span>
        <Handshake :size="18" aria-hidden="true" />
      </RouterLink>
      <RouterLink class="desk-stat-card" :to="{ name: 'my-handovers' }">
        <span>
          <span class="desk-stat-value"><CountUp :value="summary.handovers" /></span>
          <span class="desk-stat-label">Handovers</span>
          <span class="desk-stat-detail">Scheduled and completed</span>
        </span>
        <PackageCheck :size="18" aria-hidden="true" />
      </RouterLink>
      <RouterLink class="desk-stat-card" :to="{ name: 'notifications' }">
        <span>
          <span class="desk-stat-value"><CountUp :value="summary.notifications" /></span>
          <span class="desk-stat-label">Unread updates</span>
          <span class="desk-stat-detail">From staff and the campus</span>
        </span>
        <Bell :size="18" aria-hidden="true" />
      </RouterLink>
    </div>

    <p class="desk-tip">
      <Bell :size="16" aria-hidden="true" />
      <span><strong>What's next:</strong> {{ nextStep }}</span>
      <RouterLink class="text-link" :to="{ name: 'notifications' }">View notifications <ArrowRight :size="13" aria-hidden="true" /></RouterLink>
    </p>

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
          <div class="ledger-row-thumb">
            <img :src="reportThumb(report)" alt="" aria-hidden="true" loading="lazy" />
            <span v-if="usesDefaultImage(report)" class="thumb-default-tag">Illustration</span>
          </div>
          <div class="ledger-row-main">
            <div class="ledger-row-topline">
              <span class="kind-stamp" :class="`kind-${report.reportKind.toLowerCase()}`">
                {{ report.reportKind === 'LOST' ? 'Lost' : 'Found' }}
              </span>
              <span class="ledger-ref">Report no. {{ report.reportId }}</span>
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
              {{ formatDate(report.occurredAt) }} · {{ locationLabel(report.eventLocationDescription, report.eventLocationUnknown) }}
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
              <Undo2 :size="16" aria-hidden="true" /> Mark recovered
            </button>
            <button
              v-if="canWithdraw(report)"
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
        title="You have no reports yet"
        message="Post a lost or found report and it will show up here with its review status."
      >
        <RouterLink class="button button-primary" :to="{ name: 'report-create' }">
          Post your first report
        </RouterLink>
      </EmptyState>
    </template>

    <PaginationBar
      :page="page"
      :total-pages="totalPages"
      :total-items="totalItems"
      @change="changePage"
    />

    <div v-if="selected" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer" role="dialog" aria-modal="true" aria-label="Report details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Report no. {{ selected.reportId }}</p>
            <h2>{{ selected.title }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close details" @click="closeSelected">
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
            :title="selected.title"
            :category-code="selected.categoryCode"
            :default-image-key="selected.defaultImageKey"
            :image-origin="selected.imageOrigin"
            @updated="selectedImagesUpdated"
          />
          <dl class="detail-list">
            <div>
              <dt>Type</dt>
              <dd>{{ humanize(selected.reportKind) }}</dd>
            </div>
            <div>
              <dt>Date &amp; time</dt>
              <dd>{{ formatDate(selected.occurredAt) }}</dd>
            </div>
            <div>
              <dt>Location</dt>
              <dd>{{ locationLabel(selected.eventLocationDescription, selected.eventLocationUnknown) }}</dd>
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
              <dt>Found item status</dt>
              <dd>{{ humanize(selected.foundItemStatus) }}</dd>
            </div>
            <div v-if="selected.storageArrangementCode">
              <dt>Storage arrangement</dt>
              <dd>{{ humanize(selected.storageArrangementCode) }}</dd>
            </div>
            <div v-if="selected.reportKind === 'FOUND'">
              <dt>Special care</dt>
              <dd>{{ selected.valuable ? 'May be valuable — check the procedure with staff' : 'No special care noted' }}</dd>
            </div>
          </dl>
          <div class="button-row">
            <RouterLink
              v-if="selected.publicationStatus === 'PUBLISHED'"
              class="button button-secondary"
              :to="{ name: 'item-detail', params: { id: selected.reportId } }"
            >
              View public report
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
              v-if="canWithdraw(selected)"
              class="button button-secondary danger-text"
              type="button"
              @click="withdraw(selected)"
            >
              Withdraw report
            </button>
          </div>
        </template>
      </aside>
    </div>

    <p class="view-footnote">
      <WalletCards :size="15" aria-hidden="true" />
      Private identifiers are only shown here, to you and to authorized reviewers.
    </p>
  </div>
</template>
