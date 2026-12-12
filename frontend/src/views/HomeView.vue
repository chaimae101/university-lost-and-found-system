<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, BookOpen, MapPin, Search, SlidersHorizontal, Sparkles } from '@lucide/vue'
import ItemCard from '../components/ItemCard.vue'
import PaginationBar from '../components/PaginationBar.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import { api, errorMessage } from '../lib/api'
import { useReferenceStore } from '../stores/reference'
import type { Page, PublicItem } from '../types/api'

const route = useRoute()
const router = useRouter()
const reference = useReferenceStore()

const filters = reactive({
  kind: (route.query.kind as string) || '',
  keyword: (route.query.keyword as string) || '',
  categoryId: (route.query.category as string) || '',
  locationId: (route.query.location as string) || '',
})
const page = ref(Number(route.query.page ?? 0) || 0)
const size = 12
const items = ref<PublicItem[]>([])
const totalItems = ref(0)
const totalPages = ref(0)
const loading = ref(true)
const error = ref('')
const filtersOpen = ref(false)

const hasFilters = computed(
  () => Boolean(filters.kind || filters.keyword || filters.categoryId || filters.locationId),
)

function buildParams(): Record<string, string | number> {
  const params: Record<string, string | number> = { page: page.value, size }
  if (filters.kind) params.kind = filters.kind
  if (filters.keyword.trim()) params.keyword = filters.keyword.trim()
  if (filters.categoryId) params.categoryId = filters.categoryId
  if (filters.locationId) params.locationId = filters.locationId
  return params
}

async function fetchItems(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.get<Page<PublicItem>>('/api/v1/items', {
      params: buildParams(),
    })
    items.value = data.content
    totalItems.value = data.totalItems
    totalPages.value = data.totalPages
  } catch (caught) {
    error.value = errorMessage(caught)
    items.value = []
    totalItems.value = 0
    totalPages.value = 0
  } finally {
    loading.value = false
  }
}

async function applyFilters(): Promise<void> {
  page.value = 0
  await syncRoute()
}

function clearFilters(): void {
  filters.kind = ''
  filters.keyword = ''
  filters.categoryId = ''
  filters.locationId = ''
  void applyFilters()
}

function setKind(kind: string): void {
  filters.kind = filters.kind === kind ? '' : kind
  void applyFilters()
}

function goToPage(nextPage: number): void {
  page.value = nextPage
  void syncRoute()
}

async function syncRoute(): Promise<void> {
  const query: Record<string, string> = {}
  if (filters.kind) query.kind = filters.kind
  if (filters.keyword.trim()) query.keyword = filters.keyword.trim()
  if (filters.categoryId) query.category = filters.categoryId
  if (filters.locationId) query.location = filters.locationId
  if (page.value > 0) query.page = String(page.value)
  await router.replace({ name: 'home', query })
  await fetchItems()
}

watch(
  () => route.query,
  (query) => {
    filters.kind = (query.kind as string) || ''
    filters.keyword = (query.keyword as string) || ''
    filters.categoryId = (query.category as string) || ''
    filters.locationId = (query.location as string) || ''
    page.value = Number(query.page ?? 0) || 0
    void fetchItems()
  },
)

onMounted(async () => {
  await reference.load().catch(() => undefined)
  await fetchItems()
})
</script>

<template>
  <div class="home-view">
    <section class="hero">
      <div class="hero-copy">
        <p class="eyebrow">Campus property desk · Est. for the lost and the found</p>
        <h1>Lost something?<br /><em>Let the desk help.</em></h1>
        <p class="hero-lede">
          A calm, privacy-minded place to post lost and found notices, receive explainable
          matches, and arrange a verified handover.
        </p>
        <form class="hero-search" role="search" @submit.prevent="applyFilters">
          <Search :size="21" aria-hidden="true" />
          <label class="sr-only" for="home-search">Search the lost and found desk</label>
          <input
            id="home-search"
            v-model="filters.keyword"
            type="search"
            placeholder="Search a name, colour, place, or detail…"
            autocomplete="off"
          />
          <button class="button button-primary" type="submit">Search</button>
        </form>
        <div class="hero-actions">
          <RouterLink class="button button-secondary" :to="{ name: 'report-create', query: { kind: 'LOST' } }">
            Report a lost item
          </RouterLink>
          <RouterLink class="button button-secondary" :to="{ name: 'report-create', query: { kind: 'FOUND' } }">
            Report a found item
          </RouterLink>
        </div>
      </div>
      <aside class="hero-ledger" aria-label="Desk notes">
        <img class="ledger-illustration" src="../assets/hero-desk.svg" alt="" aria-hidden="true" />
        <div class="ledger-pin" aria-hidden="true" />
        <p class="ledger-kicker">Notice to campus</p>
        <p class="ledger-quote">
          “Every object has a small story. The desk keeps the details that matter, and keeps
          the private ones private.”
        </p>
        <dl class="ledger-facts">
          <div>
            <dt>01</dt>
            <dd>Post a notice with the public facts.</dd>
          </div>
          <div>
            <dt>02</dt>
            <dd>Review explainable match suggestions.</dd>
          </div>
          <div>
            <dt>03</dt>
            <dd>Claim privately, collect in person.</dd>
          </div>
        </dl>
        <p class="ledger-stamp">Property Desk · Main Campus</p>
      </aside>
    </section>

    <section class="browse-section" aria-labelledby="browse-heading">
      <div class="section-heading-row">
        <div>
          <p class="eyebrow">The public ledger</p>
          <h2 id="browse-heading">Browse recent notices</h2>
        </div>
        <div class="kind-switch" role="group" aria-label="Filter by notice type">
          <button
            type="button"
            :class="{ active: filters.kind === 'LOST' }"
            :aria-pressed="filters.kind === 'LOST'"
            @click="setKind('LOST')"
          >
            Lost
          </button>
          <button
            type="button"
            :class="{ active: filters.kind === 'FOUND' }"
            :aria-pressed="filters.kind === 'FOUND'"
            @click="setKind('FOUND')"
          >
            Found
          </button>
          <button
            type="button"
            :class="{ active: !filters.kind }"
            :aria-pressed="!filters.kind"
            @click="filters.kind = ''; applyFilters()"
          >
            All
          </button>
        </div>
      </div>

      <div class="filter-bar">
        <div class="filter-selects">
          <label>
            <span>Category</span>
            <select v-model="filters.categoryId" @change="applyFilters">
              <option value="">All categories</option>
              <option
                v-for="category in reference.categories"
                :key="category.categoryId"
                :value="String(category.categoryId)"
              >
                {{ category.displayName }}
              </option>
            </select>
          </label>
          <label>
            <span>Location</span>
            <select v-model="filters.locationId" @change="applyFilters">
              <option value="">Anywhere on campus</option>
              <option
                v-for="location in reference.locations"
                :key="location.locationId"
                :value="String(location.locationId)"
              >
                {{ location.displayName }}
              </option>
            </select>
          </label>
        </div>
        <div class="filter-actions">
          <span class="results-count">
            {{ totalItems }} {{ totalItems === 1 ? 'notice' : 'notices' }}
          </span>
          <button
            class="button button-ghost button-compact filter-toggle"
            type="button"
            :aria-expanded="filtersOpen"
            @click="filtersOpen = !filtersOpen"
          >
            <SlidersHorizontal :size="16" aria-hidden="true" /> Filters
          </button>
          <button
            v-if="hasFilters"
            class="text-button"
            type="button"
            @click="clearFilters"
          >
            Clear
          </button>
        </div>
      </div>

      <div v-if="filtersOpen" class="filter-drawer">
        <p class="muted">
          Showing notices matching
          <strong>{{ filters.kind ? filters.kind.toLowerCase() : 'all types' }}</strong>
          <template v-if="filters.keyword"> · “{{ filters.keyword }}”</template>
          <template v-if="filters.categoryId">
            · {{ reference.categoryName(Number(filters.categoryId)) }}
          </template>
          <template v-if="filters.locationId">
            · {{ reference.locationName(Number(filters.locationId)) }}
          </template>
        </p>
      </div>

      <ErrorNotice v-if="error" :message="error" />
      <LoadingBlock v-if="loading" />
      <template v-else>
        <div v-if="items.length" class="item-grid">
          <ItemCard v-for="item in items" :key="item.reportId" :item="item" />
        </div>
        <EmptyState
          v-else
          title="No notices match this search"
          message="Try a broader keyword, another category, or clear the filters to see the whole ledger."
        >
          <button class="button button-secondary" type="button" @click="clearFilters">
            Clear the filters
          </button>
        </EmptyState>
      </template>

      <PaginationBar
        :page="page"
        :total-pages="totalPages"
        :total-items="totalItems"
        @change="goToPage"
      />
    </section>

    <section id="how-it-works" class="how-section" aria-labelledby="how-heading">
      <div class="section-heading-row">
        <div>
          <p class="eyebrow">From notice to handover</p>
          <h2 id="how-heading">How the Found Desk works</h2>
        </div>
        <BookOpen :size="28" class="section-glyph" aria-hidden="true" />
      </div>
      <div class="how-grid">
        <article>
          <span class="how-number">01</span>
          <h3>Post the public facts</h3>
          <p>
            Describe what was lost or found, where, and when. Private identifiers stay behind
            the desk, visible only to authorised reviewers.
          </p>
          <RouterLink class="card-link" :to="{ name: 'report-create' }">
            Start a notice <ArrowRight :size="15" aria-hidden="true" />
          </RouterLink>
        </article>
        <article>
          <span class="how-number">02</span>
          <h3>Review suggested matches</h3>
          <p>
            The desk scores category, wording, time, and place. Every suggestion explains its
            reasoning; a suggestion never approves a claim on its own.
          </p>
          <RouterLink class="card-link" :to="{ name: 'my-matches' }">
            See the match logic <Sparkles :size="15" aria-hidden="true" />
          </RouterLink>
        </article>
        <article>
          <span class="how-number">03</span>
          <h3>Claim with confidence</h3>
          <p>
            Submit a private claim and any evidence. Designated staff review ownership and
            record a clear decision with reasons.
          </p>
          <RouterLink class="card-link" :to="{ name: 'my-claims' }">
            Track a claim <ArrowRight :size="15" aria-hidden="true" />
          </RouterLink>
        </article>
        <article>
          <span class="how-number">04</span>
          <h3>Collect in person</h3>
          <p>
            An approved claim reserves the item. The desk records the scheduled collection and
            confirms the physical handover before closing the record.
          </p>
          <RouterLink class="card-link" :to="{ name: 'my-handovers' }">
            Collection details <MapPin :size="15" aria-hidden="true" />
          </RouterLink>
        </article>
      </div>
    </section>
  </div>
</template>
