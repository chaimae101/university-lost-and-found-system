<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { RefreshCw, ScrollText } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import { api, errorMessage } from '../lib/api'
import { formatDateTime } from '../lib/format'
import type { AuditLogEntry, Page } from '../types/api'

const logs = ref<AuditLogEntry[]>([])
const loading = ref(true)
const error = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)

const filters = reactive({
  actionCode: '',
  resourceType: '',
  resourceId: '',
  actorId: '',
  from: '',
  to: '',
})

async function fetchLogs(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 20 }
    if (filters.actionCode.trim()) params.actionCode = filters.actionCode.trim()
    if (filters.resourceType.trim()) params.resourceType = filters.resourceType.trim()
    if (filters.resourceId) params.resourceId = filters.resourceId
    if (filters.actorId) params.actorId = filters.actorId
    if (filters.from) params.from = filters.from
    if (filters.to) params.to = filters.to
    const { data } = await api.get<Page<AuditLogEntry>>('/api/v1/admin/audit-logs', { params })
    logs.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

function clearFilters(): void {
  filters.actionCode = ''
  filters.resourceType = ''
  filters.resourceId = ''
  filters.actorId = ''
  filters.from = ''
  filters.to = ''
  page.value = 0
  void fetchLogs()
}

onMounted(fetchLogs)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Audit history"
      description="Append-only administrative and workflow actions, filterable by action, resource, actor, and inclusive dates. Summaries never contain private evidence."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="fetchLogs">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh
        </button>
      </template>
    </PageHeader>
    <AdminTabs />

    <section class="panel filter-panel">
      <form class="form-grid six" @submit.prevent="page = 0; fetchLogs()">
        <label>
          <span>Action code</span>
          <input v-model="filters.actionCode" type="text" placeholder="REPORT_CREATED" />
        </label>
        <label>
          <span>Resource type</span>
          <input v-model="filters.resourceType" type="text" placeholder="REPORT" />
        </label>
        <label>
          <span>Resource ID</span>
          <input v-model="filters.resourceId" type="number" min="1" />
        </label>
        <label>
          <span>Actor ID</span>
          <input v-model="filters.actorId" type="number" min="1" />
        </label>
        <label>
          <span>From</span>
          <input v-model="filters.from" type="date" />
        </label>
        <label>
          <span>To</span>
          <input v-model="filters.to" type="date" />
        </label>
        <div class="form-grid-footer">
          <div class="button-row">
            <button class="button button-primary button-compact" type="submit">Apply filters</button>
            <button class="button button-secondary button-compact" type="button" @click="clearFilters">Clear</button>
          </div>
        </div>
      </form>
    </section>

    <div class="toolbar">
      <span class="results-count">{{ totalItems }} audit entries</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="logs.length" class="data-table-wrap">
        <table class="data-table audit-table">
          <thead>
            <tr>
              <th>When</th>
              <th>Actor</th>
              <th>Action</th>
              <th>Resource</th>
              <th>Summary</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="entry in logs" :key="entry.auditId">
              <td class="muted nowrap">{{ formatDateTime(entry.occurredAt) }}</td>
              <td>
                {{ entry.actorDisplayName || 'System' }}
                <span v-if="entry.actorId" class="muted">#{{ entry.actorId }}</span>
              </td>
              <td><code class="code-chip">{{ entry.actionCode }}</code></td>
              <td class="mono-cell">
                {{ entry.resourceType }}
                <span v-if="entry.resourceId">#{{ entry.resourceId }}</span>
              </td>
              <td>{{ entry.eventSummary || '—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <EmptyState
        v-else
        title="No audit entries match"
        message="Broaden the filters, clear the dates, or perform a workflow action first."
      >
        <ScrollText :size="18" aria-hidden="true" />
      </EmptyState>
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchLogs()" />
  </div>
</template>
