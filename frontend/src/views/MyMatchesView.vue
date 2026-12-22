<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Sparkles } from '@lucide/vue'
import AccountTabs from '../components/AccountTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { useDrawerFocus } from '../composables/useDrawerFocus'
import { api, errorMessage } from '../lib/api'
import { formatDate, humanize, locationLabel } from '../lib/format'
import { formatScore, topFactors } from '../lib/matches'
import { useToastStore } from '../stores/toast'
import type { Page, UserMatch } from '../types/api'

const toasts = useToastStore()
const route = useRoute()
const router = useRouter()
const matches = ref<UserMatch[]>([])
const loading = ref(true)
const error = ref('')
const strength = ref('')
const selected = ref<UserMatch | null>(null)
const drawerEl = ref<HTMLElement | null>(null)
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)
const detailLoading = ref(false)
const staleMatches = ref(false)

async function fetchMatches(): Promise<void> {
  loading.value = true
  error.value = ''
  staleMatches.value = false
  try {
    const params: Record<string, string | number> = { page: page.value, size: 10 }
    if (strength.value) params.strength = strength.value
    const { data } = await api.get<Page<UserMatch>>('/api/v1/matches', { params })
    matches.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
  } catch (caught) {
    const message = errorMessage(caught)
    if (message.toLowerCase().includes('no longer current')) {
      staleMatches.value = true
      matches.value = []
      totalPages.value = 0
      totalItems.value = 0
    } else {
      error.value = message
    }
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

function clearSuggestionQuery(): void {
  if (route.query.suggestion === undefined) return
  const query = { ...route.query }
  delete query.suggestion
  void router.replace({ query })
}

function closeSelected(): void {
  selected.value = null
  clearSuggestionQuery()
}

useDrawerFocus(drawerEl, () => selected.value !== null, closeSelected)

async function openMatch(suggestionId: number): Promise<void> {
  detailLoading.value = true
  try {
    const { data } = await api.get<UserMatch>(`/api/v1/matches/${suggestionId}`)
    selected.value = data
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
    clearSuggestionQuery()
  } finally {
    detailLoading.value = false
  }
}

async function openFromQuery(): Promise<void> {
  const suggestionId = parseQueryId(route.query.suggestion)
  if (!suggestionId) return
  if (selected.value?.suggestionId === suggestionId) return
  await openMatch(suggestionId)
}

async function dismiss(suggestionId: number): Promise<void> {
  if (!window.confirm('Hide this possible match for your account? This does not change either report.')) return
  try {
    await api.post(`/api/v1/matches/${suggestionId}/dismiss`)
    toasts.push('Possible match hidden for your account.', 'success')
    closeSelected()
    await fetchMatches()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

onMounted(async () => {
  await fetchMatches()
  await openFromQuery()
})

watch(
  () => route.query.suggestion,
  () => {
    void openFromQuery()
  },
)
</script>

<template>
  <div class="account-view">
    <PageHeader
      eyebrow="My desk"
      title="Possible matches"
      description="Possible matches are based on details from public reports. A match is a suggestion only; it does not approve a claim or change a report by itself."
    />
    <AccountTabs />

    <div class="toolbar">
      <div class="toolbar-filters">
        <label>
          <span>Strength</span>
          <select v-model="strength" @change="page = 0; fetchMatches()">
            <option value="">All possible matches</option>
            <option value="STRONG">Strong match</option>
            <option value="POTENTIAL">Possible match</option>
          </select>
        </label>
      </div>
      <span class="results-count">{{ totalItems }} possible matches</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <p v-if="staleMatches" class="notice notice-info">
      <Sparkles :size="18" aria-hidden="true" />
      We are updating a few older possible matches. They will show up again as public reports
      change.
    </p>
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="matches.length" class="match-list">
        <article v-for="match in matches" :key="match.suggestionId" class="match-card">
          <div class="match-score">
            <span>{{ formatScore(match.score) }}</span>
            <small>match score</small>
          </div>
          <div class="match-main">
            <div class="ledger-row-topline">
              <StatusBadge :status="match.strength" />
              <StatusBadge :status="match.reviewStatus" subtle />
              <span class="ledger-ref">Possible match no. {{ match.suggestionId }}</span>
            </div>
            <h2>{{ match.otherReport.title }}</h2>
            <p class="muted">
              {{ match.otherReport.categoryName }} · {{ formatDate(match.otherReport.occurredAt) }} ·
              {{ locationLabel(match.otherReport.eventLocationDescription, match.otherReport.eventLocationUnknown) }}
            </p>
            <p class="ledger-excerpt">{{ match.otherReport.publicDescription }}</p>
            <div class="factor-row">
              <span v-for="factor in topFactors(match.factors)" :key="factor.factorCode" class="factor-chip">
                {{ factor.displayName }} +{{ formatScore(factor.contributionPoints) }}
              </span>
            </div>
          </div>
          <div class="match-actions">
            <button class="button button-secondary button-compact" type="button" @click="openMatch(match.suggestionId)">
              Score breakdown
            </button>
            <button class="button button-ghost button-compact danger-text" type="button" @click="dismiss(match.suggestionId)">
              Hide
            </button>
          </div>
        </article>
      </div>
      <EmptyState
        v-else
        title="No possible matches right now"
        message="When another report matches enough public details, possible matches will show up here."
      >
        <RouterLink class="button button-secondary" :to="{ name: 'my-reports' }">Open my reports</RouterLink>
      </EmptyState>
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchMatches()" />

    <div v-if="selected" class="drawer-backdrop" @click.self="closeSelected">
      <aside ref="drawerEl" class="detail-drawer" role="dialog" aria-modal="true" aria-label="Possible match details" tabindex="-1">
        <div class="drawer-heading">
          <div>
            <p class="eyebrow">Possible match no. {{ selected.suggestionId }}</p>
            <h2>{{ selected.otherReport.title }}</h2>
          </div>
          <button class="icon-button" type="button" aria-label="Close possible match details" @click="closeSelected">✕</button>
        </div>
        <LoadingBlock v-if="detailLoading" />
        <template v-else>
          <div class="score-hero">
            <strong>{{ formatScore(selected.score) }}</strong>
            <span>{{ humanize(selected.strength) }} · {{ humanize(selected.reviewStatus) }}</span>
          </div>
          <p class="muted">{{ selected.otherReport.publicDescription }}</p>
          <dl class="detail-list">
            <div>
              <dt>Category</dt>
              <dd>{{ selected.otherReport.categoryName }}</dd>
            </div>
            <div>
              <dt>Date</dt>
              <dd>{{ formatDate(selected.otherReport.occurredAt) }}</dd>
            </div>
            <div>
              <dt>Place</dt>
              <dd>{{ locationLabel(selected.otherReport.eventLocationDescription, selected.otherReport.eventLocationUnknown) }}</dd>
            </div>
          </dl>
          <h3 class="drawer-subheading">Score breakdown</h3>
          <ul class="factor-list">
            <li v-for="factor in selected.factors" :key="factor.factorCode">
              <span>{{ factor.displayName }}</span>
              <strong>+{{ formatScore(factor.contributionPoints) }}</strong>
              <p>{{ factor.explanation }}</p>
            </li>
          </ul>
          <div class="button-row">
            <RouterLink class="button button-secondary" :to="{ name: 'item-detail', params: { id: selected.otherReport.reportId } }">
              Open the other report
            </RouterLink>
            <button class="button button-secondary danger-text" type="button" @click="dismiss(selected.suggestionId)">
              Hide for me
            </button>
          </div>
          <p class="view-footnote">Hiding a possible match removes it for your account only. It does not edit either report.</p>
        </template>
      </aside>
    </div>
  </div>
</template>
