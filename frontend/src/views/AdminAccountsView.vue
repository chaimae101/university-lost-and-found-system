<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { BadgeCheck, Ban, CheckCircle2, RefreshCw, Search, ShieldPlus, UserRoundCog } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize } from '../lib/format'
import { useToastStore } from '../stores/toast'
import type { AdminAccount, Page } from '../types/api'

const toasts = useToastStore()
const accounts = ref<AdminAccount[]>([])
const loading = ref(true)
const error = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const filters = reactive({ q: '', role: '', status: '', affiliation: '' })

async function fetchAccounts(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = { page: page.value, size: 20 }
    if (filters.q.trim()) params.q = filters.q.trim()
    if (filters.role) params.role = filters.role
    if (filters.status) params.status = filters.status
    if (filters.affiliation) params.affiliation = filters.affiliation
    const { data } = await api.get<Page<AdminAccount>>('/api/v1/admin/accounts', { params })
    accounts.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function setStaff(account: AdminAccount): Promise<void> {
  const hasStaff = account.roles.includes('STAFF')
  if (!window.confirm(`${hasStaff ? 'Remove staff access from' : 'Give staff access to'} ${account.displayName}?`)) return
  try {
    await api.patch(`/api/v1/admin/accounts/${account.userId}/staff`, { staff: !hasStaff })
    toasts.push(`Staff access ${hasStaff ? 'removed' : 'given'}.`, 'success')
    await fetchAccounts()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function toggleStatus(account: AdminAccount): Promise<void> {
  const next = account.accountStatus === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE'
  const reason = window.prompt(`Reason for ${next === 'SUSPENDED' ? 'suspending' : 'reactivating'} this account:`)
  if (!reason?.trim()) return
  try {
    await api.patch(`/api/v1/admin/accounts/${account.userId}/status`, { status: next, reason: reason.trim() })
    toasts.push(`Account ${next === 'SUSPENDED' ? 'suspended' : 'reactivated'}.`, 'success')
    await fetchAccounts()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function verify(account: AdminAccount, status: string): Promise<void> {
  const note = window.prompt(`Verification note for ${account.displayName} (optional):`)
  if (note === null) return
  try {
    await api.patch(`/api/v1/admin/accounts/${account.userId}/verification`, { status, note: note.trim() || null })
    toasts.push(`Affiliation ${status === 'VERIFIED' ? 'verified' : 'rejected'}.`, 'success')
    await fetchAccounts()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

onMounted(fetchAccounts)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Accounts and access"
      description="Check university affiliation, give or remove staff access, and suspend or reactivate accounts. Every change is recorded in the audit log."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="fetchAccounts">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh list
        </button>
      </template>
    </PageHeader>
    <AdminTabs />

    <section class="panel filter-panel">
      <form class="form-grid five" @submit.prevent="page = 0; fetchAccounts()">
        <label class="search-field">
          <span>Search</span>
          <span class="input-with-icon">
            <Search :size="15" aria-hidden="true" />
            <input v-model="filters.q" type="search" placeholder="Name, email, or university ID" />
          </span>
        </label>
        <label>
          <span>Role</span>
          <select v-model="filters.role">
            <option value="">All roles</option>
            <option value="USER">User</option>
            <option value="STAFF">Staff</option>
            <option value="ADMIN">Admin</option>
          </select>
        </label>
        <label>
          <span>Status</span>
          <select v-model="filters.status">
            <option value="">All statuses</option>
            <option value="ACTIVE">Active</option>
            <option value="SUSPENDED">Suspended</option>
            <option value="CLOSED">Closed</option>
          </select>
        </label>
        <label>
          <span>Affiliation</span>
          <select v-model="filters.affiliation">
            <option value="">All</option>
            <option value="STUDENT">Student</option>
            <option value="TEACHER">Teacher</option>
            <option value="STAFF">Staff</option>
            <option value="OTHER">Other</option>
          </select>
        </label>
        <div class="form-grid-footer">
          <button class="button button-primary button-compact" type="submit">Apply filters</button>
        </div>
      </form>
    </section>

    <div class="toolbar">
      <span class="results-count">{{ totalItems }} accounts</span>
    </div>
    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="accounts.length" class="data-table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Account</th>
              <th>University details</th>
              <th>Roles</th>
              <th>Status</th>
              <th>Created</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="account in accounts" :key="account.userId">
              <td>
                <strong>{{ account.displayName }}</strong><br />
                <span class="muted">{{ account.email }}</span>
              </td>
              <td>
                <span>{{ humanize(account.affiliationType) }}</span>
                <span v-if="account.universityId" class="mono-cell"> · {{ account.universityId }}</span>
                <br />
                <StatusBadge :status="account.affiliationStatus" subtle />
                <span v-if="account.department" class="muted"> · {{ account.department }}</span>
              </td>
              <td>
                <span v-for="role in account.roles" :key="role" class="chip">{{ humanize(role) }}</span>
              </td>
              <td><StatusBadge :status="account.accountStatus" /></td>
              <td class="muted">{{ formatDateTime(account.createdAt) }}</td>
              <td class="account-actions">
                <button class="button button-ghost button-compact" type="button" @click="setStaff(account)">
                  <ShieldPlus :size="15" aria-hidden="true" />
                  {{ account.roles.includes('STAFF') ? 'Remove staff access' : 'Give staff access' }}
                </button>
                <button class="button button-ghost button-compact" type="button" @click="toggleStatus(account)">
                  <Ban v-if="account.accountStatus === 'ACTIVE'" :size="15" aria-hidden="true" />
                  <CheckCircle2 v-else :size="15" aria-hidden="true" />
                  {{ account.accountStatus === 'ACTIVE' ? 'Suspend' : 'Reactivate' }}
                </button>
                <button
                  v-if="account.affiliationStatus !== 'VERIFIED'"
                  class="button button-ghost button-compact"
                  type="button"
                  @click="verify(account, 'VERIFIED')"
                >
                  <BadgeCheck :size="15" aria-hidden="true" /> Verify
                </button>
                <button
                  v-else
                  class="button button-ghost button-compact danger-text"
                  type="button"
                  @click="verify(account, 'REJECTED')"
                >
                  Reject affiliation
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <EmptyState v-else title="No accounts found" message="Try different filters or search for another name.">
        <UserRoundCog :size="18" aria-hidden="true" />
      </EmptyState>
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchAccounts()" />
  </div>
</template>
