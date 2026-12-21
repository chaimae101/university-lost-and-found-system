<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  Archive,
  CheckCircle2,
  Clock3,
  FileText,
  Handshake,
  PackageCheck,
  Users,
} from '@lucide/vue'
import type { ChartData, ChartOptions } from 'chart.js'
import AdminTabs from '../components/AdminTabs.vue'
import ChartPanel from '../components/ChartPanel.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import { api, errorMessage } from '../lib/api'
import { humanize } from '../lib/format'
import type {
  ActivityPoint,
  AnalyticsOverview,
  CategoryReportCount,
  HandoverOutcomeCount,
  LocationReportCount,
  StatusCount,
} from '../types/api'

const overview = ref<AnalyticsOverview | null>(null)
const categories = ref<CategoryReportCount[]>([])
const locations = ref<LocationReportCount[]>([])
const reportStatuses = ref<StatusCount[]>([])
const claimStatuses = ref<StatusCount[]>([])
const handoverOutcomes = ref<HandoverOutcomeCount[]>([])
const activity = ref<ActivityPoint[]>([])
const loading = ref(true)
const error = ref('')
const activityDays = ref(30)
const activityLoading = ref(false)
const activityError = ref('')

const gridColor = 'rgba(17, 25, 54, 0.1)'
const textColor = '#3d4664'
const forest = '#2457e6'
const forestSoft = 'rgba(36, 87, 230, 0.18)'
const amber = '#ff6b4a'
const amberSoft = 'rgba(255, 107, 74, 0.18)'
const rust = '#8b5cf6'

const chartOptions: ChartOptions = {
  plugins: {
    legend: {
      labels: { color: textColor, boxWidth: 10, boxHeight: 10, usePointStyle: true },
    },
  },
  scales: {
    x: {
      ticks: { color: textColor, maxRotation: 0, autoSkip: true },
      grid: { color: gridColor },
    },
    y: {
      beginAtZero: true,
      ticks: { color: textColor, precision: 0 },
      grid: { color: gridColor },
    },
  },
}

const doughnutOptions: ChartOptions<'doughnut'> = {
  cutout: '62%',
  font: { family: "'DM Sans', sans-serif" },
  plugins: {
    legend: {
      position: 'bottom',
      labels: { color: textColor, boxWidth: 10, boxHeight: 10, usePointStyle: true },
    },
  },
}

const activityChart = computed<ChartData>(() => ({
  labels: activity.value.map((point) => point.date.slice(5)),
  datasets: [
    {
      label: 'Reports',
      data: activity.value.map((point) => point.reportsCreated),
      borderColor: forest,
      backgroundColor: forestSoft,
      fill: true,
      tension: 0.35,
      pointRadius: 0,
      borderWidth: 2,
    },
    {
      label: 'Claims',
      data: activity.value.map((point) => point.claimsSubmitted),
      borderColor: amber,
      backgroundColor: amberSoft,
      fill: true,
      tension: 0.35,
      pointRadius: 0,
      borderWidth: 2,
    },
    {
      label: 'Handovers',
      data: activity.value.map((point) => point.handoversCompleted),
      borderColor: rust,
      backgroundColor: 'rgba(166, 71, 53, 0.15)',
      fill: false,
      tension: 0.35,
      pointRadius: 0,
      borderWidth: 2,
    },
  ],
}))

const categoryChart = computed<ChartData>(() => ({
  labels: categories.value.map((category) => category.categoryName),
  datasets: [
    {
      label: 'Lost',
      data: categories.value.map((category) => category.lostReports),
      backgroundColor: forest,
      borderRadius: 4,
      stack: 'reports',
    },
    {
      label: 'Found',
      data: categories.value.map((category) => category.foundReports),
      backgroundColor: amber,
      borderRadius: 4,
      stack: 'reports',
    },
  ],
}))

const locationChart = computed<ChartData>(() => ({
  labels: locations.value.slice(0, 8).map((location) =>
    location.locationName.replace(' (demonstration location)', ''),
  ),
  datasets: [
    {
      label: 'Published reports',
      data: locations.value.slice(0, 8).map((location) => location.reportCount),
      backgroundColor: amber,
      borderRadius: 4,
    },
  ],
}))

const claimChart = computed<ChartData>(() => ({
  labels: claimStatuses.value.map((entry) => humanize(entry.status)),
  datasets: [
    {
      label: 'Claims',
      data: claimStatuses.value.map((entry) => entry.count),
      backgroundColor: ['#087f5b', '#ff6b4a', '#2457e6', '#8b5cf6', '#c9f36b', '#cbb8ff'],
      borderWidth: 0,
    },
  ],
}))

const handoverChart = computed<ChartData>(() => ({
  labels: handoverOutcomes.value.map((entry) => humanize(entry.outcome)),
  datasets: [
    {
      label: 'Handovers',
      data: handoverOutcomes.value.map((entry) => entry.count),
      backgroundColor: [forest, '#cbb8ff', '#087f5b'],
      borderRadius: 4,
    },
  ],
}))

async function fetchAnalytics(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const [overviewResponse, categoryResponse, locationResponse, statusResponse, claimResponse, handoverResponse, activityResponse] =
      await Promise.all([
        api.get<AnalyticsOverview>('/api/v1/admin/analytics/overview'),
        api.get<CategoryReportCount[]>('/api/v1/admin/analytics/reports-by-category'),
        api.get<LocationReportCount[]>('/api/v1/admin/analytics/reports-by-location'),
        api.get<StatusCount[]>('/api/v1/admin/analytics/reports-by-status'),
        api.get<StatusCount[]>('/api/v1/admin/analytics/claims-by-status'),
        api.get<HandoverOutcomeCount[]>('/api/v1/admin/analytics/handovers-by-outcome'),
        api.get<ActivityPoint[]>('/api/v1/admin/analytics/activity', {
          params: { days: activityDays.value },
        }),
      ])
    overview.value = overviewResponse.data
    categories.value = categoryResponse.data.filter((category) => category.totalReports > 0)
    locations.value = locationResponse.data.filter((location) => location.reportCount > 0)
    reportStatuses.value = statusResponse.data
    claimStatuses.value = claimResponse.data
    handoverOutcomes.value = handoverResponse.data
    activity.value = activityResponse.data
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function changeDays(): Promise<void> {
  activityLoading.value = true
  activityError.value = ''
  try {
    const response = await api.get<ActivityPoint[]>('/api/v1/admin/analytics/activity', {
      params: { days: activityDays.value },
    })
    activity.value = response.data
  } catch (caught) {
    activityError.value = errorMessage(caught)
  } finally {
    activityLoading.value = false
  }
}

onMounted(fetchAnalytics)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Analytics"
      description="See totals and trends for reports, claims, and handovers. This page is read-only."
    >
      <template #actions>
        <label class="compact-field">
          <span>Period</span>
          <select v-model.number="activityDays" :disabled="activityLoading" @change="changeDays">
            <option :value="7">7 days</option>
            <option :value="30">30 days</option>
            <option :value="60">60 days</option>
            <option :value="90">90 days</option>
          </select>
        </label>
      </template>
    </PageHeader>
    <AdminTabs />

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />

    <template v-else-if="overview">
      <section class="metric-grid" aria-label="Overview">
        <article class="metric-card">
          <Users :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.totalUsers }}</span>
          <span class="metric-label">Accounts</span>
        </article>
        <article class="metric-card">
          <FileText :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.publishedReports }}</span>
          <span class="metric-label">Published reports</span>
          <span class="metric-detail">{{ overview.lostReports }} lost · {{ overview.foundReports }} found</span>
        </article>
        <article class="metric-card">
          <Clock3 :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.openClaims }}</span>
          <span class="metric-label">Open claims</span>
          <span class="metric-detail">{{ overview.approvedClaims }} approved</span>
        </article>
        <article class="metric-card">
          <Handshake :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.scheduledHandovers }}</span>
          <span class="metric-label">Scheduled handovers</span>
        </article>
        <article class="metric-card">
          <CheckCircle2 :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.completedHandovers }}</span>
          <span class="metric-label">Completed handovers</span>
        </article>
        <article class="metric-card">
          <Archive :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.returnedFoundItems }}</span>
          <span class="metric-label">Found items returned</span>
          <span class="metric-detail">{{ overview.availableFoundItems }} currently available</span>
        </article>
        <article class="metric-card">
          <CheckCircle2 :size="20" aria-hidden="true" />
          <span class="metric-value">{{ overview.recoveryRatePercent.toFixed(1) }}%</span>
          <span class="metric-label">Lost item recovery rate</span>
          <span class="metric-detail">{{ overview.recoveredLostItems }} recovered reports</span>
        </article>
        <article class="metric-card">
          <Clock3 :size="20" aria-hidden="true" />
          <span class="metric-value">
            {{ overview.averageRecoveryDays == null ? '—' : overview.averageRecoveryDays.toFixed(1) }}
          </span>
          <span class="metric-label">Average recovery days</span>
          <span class="metric-detail">{{ overview.pendingClaims }} pending · {{ overview.rejectedClaims }} rejected claims</span>
        </article>
      </section>

      <div class="chart-grid">
        <section class="chart-panel chart-wide">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">Last {{ activityDays }} days</p>
              <h2>Activity</h2>
            </div>
            <PackageCheck :size="22" aria-hidden="true" />
          </div>
          <ErrorNotice v-if="activityError" :message="activityError" />
          <p v-if="activityLoading" class="chart-empty" role="status">Loading activity…</p>
          <ChartPanel
            v-else
            type="line"
            :data="activityChart"
            :options="chartOptions"
            label="Daily reports, claims, and handovers"
            :empty-message="`No reports, claims, or handovers in the last ${activityDays} days.`"
          />
        </section>

        <section class="chart-panel">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">Published reports</p>
              <h2>Reports by category</h2>
            </div>
          </div>
          <ChartPanel
            type="bar"
            :data="categoryChart"
            :options="chartOptions"
            label="Published lost and found reports grouped by category"
          />
        </section>

        <section class="chart-panel">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">Published reports</p>
              <h2>Reports by location</h2>
            </div>
          </div>
          <ChartPanel
            type="bar"
            :data="locationChart"
            :options="{ ...chartOptions, indexAxis: 'y' }"
            label="Published reports grouped by campus location"
          />
        </section>

        <section class="chart-panel">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">All claims</p>
              <h2>Claims by status</h2>
            </div>
          </div>
          <ChartPanel
            type="doughnut"
            :data="claimChart"
            :options="doughnutOptions"
            label="Claims grouped by status"
          />
        </section>

        <section class="chart-panel">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">All handovers</p>
              <h2>Handovers by outcome</h2>
            </div>
          </div>
          <ChartPanel
            type="bar"
            :data="handoverChart"
            :options="{ ...chartOptions, indexAxis: 'y' }"
            label="Handovers grouped by outcome"
          />
        </section>

        <section class="chart-panel">
          <div class="chart-panel-heading">
            <div>
              <p class="eyebrow">All reports</p>
              <h2>Reports by status</h2>
            </div>
          </div>
          <ul class="status-summary">
            <li v-for="entry in reportStatuses" :key="entry.status">
              <span>{{ humanize(entry.status) }}</span>
              <strong>{{ entry.count }}</strong>
            </li>
          </ul>
        </section>
      </div>

      <p class="view-footnote">
        These totals come from live data. The activity chart shows every day in the range, including
        days with no activity.
      </p>
    </template>
  </div>
</template>
