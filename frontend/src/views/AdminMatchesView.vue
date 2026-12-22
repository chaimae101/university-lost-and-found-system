<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Check, Eye, RefreshCw, X } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDateTime, humanize, locationLabel } from '../lib/format'
import { formatScore } from '../lib/matches'
import { useToastStore } from '../stores/toast'
import type { AdminMatchDetails, AdminMatchSummary, Page } from '../types/api'

const toasts = useToastStore()
const matches = ref<AdminMatchSummary[]>([])
const selected = ref<AdminMatchDetails | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const loading = ref(true)
const detailLoading = ref(false)
const actionLoading = ref(false)
const error = ref('')
const detailError = ref('')
const reviewStatus = ref('PENDING')
const strength = ref('')
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const decision = ref('CONFIRMED')
const reason = ref('')

async function fetchMatches(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const params: Record<string, string | number> = {
      reviewStatus: reviewStatus.value,
      page: page.value,
      size: 12,
    }
    if (strength.value) params.strength = strength.value
    const { data } = await api.get<Page<AdminMatchSummary>>('/api/v1/admin/matches', { params })
    matches.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function openMatch(suggestionId: number): Promise<void> {
  detailLoading.value = true
  detailError.value = ''
  reason.value = ''
  try {
    const { data } = await api.get<AdminMatchDetails>(`/api/v1/admin/matches/${suggestionId}`)
    selected.value = data
    decision.value = 'CONFIRMED'
  } catch (caught) {
    // The drawer is not open when loading fails, so surface the error on the page.
    selected.value = null
    error.value = `Could not open suggestion #${suggestionId}: ${errorMessage(caught)}`
  } finally {
    detailLoading.value = false
  }
}

async function review(): Promise<void> {
  if (!selected.value) return
  if (!reason.value.trim()) {
    detailError.value = 'Give a reason for confirming or dismissing this suggestion.'
    return
  }
  actionLoading.value = true
  detailError.value = ''
  try {
    const { data } = await api.patch<AdminMatchDetails>(
      `/api/v1/admin/matches/${selected.value.suggestionId}/review`,
      { status: decision.value, reason: reason.value.trim() },
    )
    selected.value = data
    reason.value = ''
    toasts.push(`Suggestion ${decision.value.toLowerCase()}.`, 'success')
    await fetchMatches()
  } catch (caught) {
    detailError.value = errorMessage(caught)
  } finally {
    actionLoading.value = false
  }
}

useDrawerFocus(drawerEl, () => selected.value !== null, () => {
  selected.value = null
})

onMounted(fetchMatches)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Match review"
      description="Review the saved score and how each factor added points. Confirming a suggestion does not prove ownership or move the item. Claims and handovers are separate steps."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="fetchMatches">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh list
        </button>
      </template>
    </PageHeader>
    <AdminTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Review status</span>
          <select v-model="reviewStatus" @change="page = 0; fetchMatches()">
            <option value="PENDING">Needs review</option>
            <option value="CONFIRMED">Confirmed</option>
            <option value="DISMISSED">Dismissed</option>
          </select>
        </label>
        <label>
          <span>Strength</span>
          <select v-model="strength" @change="page = 0; fetchMatches()">
            <option value="">All strengths</option>
            <option value="STRONG">Strong match</option>
            <option value="POTENTIAL">Possible match</option>
          </select>
        </label>
      </div>
      <span class="results-count">{{ totalItems }} match suggestions</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="matches.length" class="data-table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th>Score</th>
              <th>Lost report</th>
              <th>Found report</th>
              <th>Strength</th>
              <th>Review status</th>
              <th><span class="sr-only">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="match in matches" :key="match.suggestionId">
              <td class="score-cell">{{ formatScore(match.score) }}</td>
              <td>{{ match.lostTitle }}</td>
              <td>{{ match.foundTitle }}</td>
              <td><StatusBadge :status="match.strength" /></td>
              <td><StatusBadge :status="match.reviewStatus" subtle /></td>
              <td class="table-action">
                <button class="button button-ghost button-compact" type="button" @click="openMatch(match.suggestionId)">
                  <Eye :size="15" aria-hidden="true" /> Review
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <EmptyState
        v-else
        title="No suggestions here"
        message="Try another review status, or wait for new reports to create suggestions."
      />
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchMatches()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="selected = null">
      <aside ref="drawerEl" class="detail-drawer drawer-wide" role="dialog" aria-modal="true" aria-label="Match review details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Suggestion no. {{ selected.suggestionId }}</p>
            <h2>{{ selected.lostReport.title }} ↔ {{ selected.foundReport.title }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close match review" @click="selected = null">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <div class="match-summary-strip">
            <div>
              <strong>{{ formatScore(selected.score) }}</strong>
              <span>match score</span>
            </div>
            <StatusBadge :status="selected.strength" />
            <StatusBadge :status="selected.reviewStatus" subtle />
            <span class="muted">Scoring version {{ selected.algorithmVersion }}</span>
          </div>

          <div class="report-pair">
            <article>
              <p class="eyebrow">Lost report</p>
              <h3>{{ selected.lostReport.title }}</h3>
              <p class="muted">{{ selected.lostReport.categoryName }} · {{ locationLabel(selected.lostReport.eventLocationDescription, selected.lostReport.eventLocationUnknown) }}</p>
              <p>{{ selected.lostReport.publicDescription }}</p>
              <RouterLink class="card-link" :to="{ name: 'item-detail', params: { id: selected.lostReport.reportId } }">
                View public report →
              </RouterLink>
            </article>
            <article>
              <p class="eyebrow">Found report</p>
              <h3>{{ selected.foundReport.title }}</h3>
              <p class="muted">{{ selected.foundReport.categoryName }} · {{ locationLabel(selected.foundReport.eventLocationDescription, selected.foundReport.eventLocationUnknown) }}</p>
              <p>{{ selected.foundReport.publicDescription }}</p>
              <RouterLink class="card-link" :to="{ name: 'item-detail', params: { id: selected.foundReport.reportId } }">
                View public report →
              </RouterLink>
            </article>
          </div>

          <h3 class="drawer-subheading">Score breakdown</h3>
          <ul class="factor-list">
            <li v-for="factor in selected.factors" :key="factor.factorCode">
              <span>{{ factor.displayName }}</span>
              <strong>+{{ formatScore(factor.contributionPoints) }}</strong>
              <p>{{ factor.explanation }}</p>
            </li>
          </ul>

          <template v-if="selected.reviewHistory.length">
            <h3 class="drawer-subheading">Review history</h3>
            <ol class="timeline">
              <li v-for="entry in selected.reviewHistory" :key="entry.historyId">
                <span class="timeline-dot" aria-hidden="true" />
                <div>
                  <strong>{{ humanize(entry.toStatus) }}</strong>
                  <p class="muted">{{ formatDateTime(entry.changedAt) }}</p>
                  <p>{{ entry.reason }}</p>
                </div>
              </li>
            </ol>
          </template>

          <template v-if="selected.reviewStatus === 'PENDING'">
            <h3 class="drawer-subheading">Record your review</h3>
            <form class="stack-form" @submit.prevent="review">
              <label>
                <span>Decision</span>
                <select v-model="decision">
                  <option value="CONFIRMED">Confirm this suggestion</option>
                  <option value="DISMISSED">Dismiss this suggestion</option>
                </select>
              </label>
              <label>
                <span>Reason</span>
                <textarea v-model="reason" rows="3" maxlength="1000" placeholder="Why did you confirm or dismiss this suggestion?" required />
              </label>
              <ErrorNotice v-if="detailError" :message="detailError" />
              <div class="button-row">
                <button class="button button-primary" type="submit" :disabled="actionLoading">
                  <Check :size="16" aria-hidden="true" />
                  {{ actionLoading ? 'Saving review…' : 'Save review' }}
                </button>
                <button class="button button-secondary" type="button" @click="selected = null">
                  <X :size="16" aria-hidden="true" /> Close
                </button>
              </div>
            </form>
          </template>
        </template>
      </aside>
    </div>
  </div>
</template>
