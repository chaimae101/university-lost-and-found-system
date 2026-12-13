<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowRight,
  ArrowUpRight,
  CalendarDays,
  CheckCircle2,
  FilePlus2,
  Handshake,
  MapPin,
  Search,
  ShieldCheck,
  SlidersHorizontal,
  Sparkles,
  UsersRound,
} from '@lucide/vue'
import ItemCard from '../components/ItemCard.vue'
import PaginationBar from '../components/PaginationBar.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import CountUp from '../components/CountUp.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDate } from '../lib/format'
import { categoryPhoto, itemPhoto } from '../lib/photos'
import { useReferenceStore } from '../stores/reference'
import type { Page, PublicItem } from '../types/api'
import heroStudents from '../assets/photos/hero-students.webp'
import heroCampus from '../assets/photos/hero-campus.webp'
import heroGraduation from '../assets/photos/hero-graduation.webp'
import studentsOutside from '../assets/photos/students-outside.webp'
import storageArchive from '../assets/photos/storage-archive.webp'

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
const stats = reactive({ total: 0, lost: 0, found: 0 })
const returnedItems = ref<PublicItem[]>([])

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

async function fetchHighlights(): Promise<void> {
  try {
    const [all, lost, found, returned] = await Promise.all([
      api.get<Page<PublicItem>>('/api/v1/items', { params: { size: 1 } }),
      api.get<Page<PublicItem>>('/api/v1/items', { params: { kind: 'LOST', size: 1 } }),
      api.get<Page<PublicItem>>('/api/v1/items', { params: { kind: 'FOUND', size: 1 } }),
      api.get<Page<PublicItem>>('/api/v1/items', { params: { kind: 'FOUND', size: 50 } }),
    ])
    stats.total = all.data.totalItems
    stats.lost = lost.data.totalItems
    stats.found = found.data.totalItems
    returnedItems.value = returned.data.content
      .filter((item) => item.foundItemStatus === 'RETURNED')
      .slice(0, 3)
  } catch {
    // Highlights are supplementary; the public ledger remains fully usable without them.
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

async function selectCategory(categoryId: number): Promise<void> {
  filters.categoryId = String(categoryId)
  await applyFilters()
  document.getElementById('browse')?.scrollIntoView({ behavior: 'smooth', block: 'start' })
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
  await Promise.all([fetchItems(), fetchHighlights()])
})
</script>

<template>
  <div class="home-view">
    <section class="home-hero">
      <div v-reveal class="hero-copy">
        <p class="hero-badge"><Sparkles :size="14" aria-hidden="true" /> Campus lost &amp; found, with a human desk</p>
        <h1 class="hero-title">
          Lost it?<br />
          <span class="hero-em">Let's bring it</span><br />
          home<span class="hero-dot">.</span>
        </h1>
        <p class="hero-lede">
          One friendly place to post what you lost, celebrate what you found, and get both back
          to the right person — privately, safely, and with the desk keeping track.
        </p>
        <form class="hero-search" role="search" @submit.prevent="applyFilters">
          <Search :size="20" aria-hidden="true" />
          <label class="sr-only" for="home-search">Search the lost and found desk</label>
          <input
            id="home-search"
            v-model="filters.keyword"
            type="search"
            placeholder="Search a wallet, keys, headphones, place…"
            autocomplete="off"
          />
          <button class="button button-primary" type="submit">Search the desk</button>
        </form>
        <div class="hero-actions">
          <RouterLink class="button button-secondary" :to="{ name: 'report-create', query: { kind: 'LOST' } }">
            <FilePlus2 :size="16" aria-hidden="true" /> I lost something
          </RouterLink>
          <RouterLink class="button button-secondary" :to="{ name: 'report-create', query: { kind: 'FOUND' } }">
            <CheckCircle2 :size="16" aria-hidden="true" /> I found something
          </RouterLink>
        </div>
        <div class="hero-trust">
          <span><ShieldCheck :size="14" aria-hidden="true" /> Private claims</span>
          <span><Sparkles :size="14" aria-hidden="true" /> Explainable matches</span>
          <span><Handshake :size="14" aria-hidden="true" /> Documented handovers</span>
        </div>
      </div>

      <div v-reveal="120" class="hero-collage" aria-label="University life and lost belongings">
        <div class="hero-photo hero-photo-main">
          <img :src="heroStudents" alt="University students laughing together around a table" />
        </div>
        <div class="hero-photo hero-photo-campus">
          <img :src="heroCampus" alt="A university campus building on a sunny day" />
        </div>
        <div class="hero-photo hero-photo-small">
          <img :src="heroGraduation" alt="Graduates throwing their caps in the air" />
        </div>
        <span class="hero-sticker hero-sticker-found">FOUND<br />IT!</span>
        <span class="hero-sticker hero-sticker-reunited">
          <small>one desk</small>
          REUNITED
        </span>
        <span class="hero-note">
          <UsersRound :size="18" aria-hidden="true" />
          A campus that looks out for each other — one notice at a time.
        </span>
        <svg class="hero-doodle" viewBox="0 0 90 60" fill="none" aria-hidden="true">
          <path d="M4 38C21 6 49 2 63 24c12 19-5 33-17 25-10-7 4-23 22-21 8 1 14 4 18 8" stroke="currentColor" stroke-width="4" stroke-linecap="round" />
          <path d="M78 27l8 9-11 5" stroke="currentColor" stroke-width="4" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
      </div>
    </section>

    <div class="ticker-band" aria-hidden="true">
      <div class="ticker-track">
        <span>Lost keys · found headphones · reunited backpack · one good desk</span>
        <span>Report it · match it · claim it · collect it</span>
        <span>Private by design · kind by default · campus-wide</span>
        <span>Lost keys · found headphones · reunited backpack · one good desk</span>
        <span>Report it · match it · claim it · collect it</span>
        <span>Private by design · kind by default · campus-wide</span>
      </div>
    </div>

    <section id="how-it-works" v-reveal class="process-section">
      <div class="section-shell">
        <div class="section-heading-row">
          <div>
            <p class="eyebrow">The short version</p>
            <h2>Three little steps<br />to a big relief.</h2>
          </div>
          <p class="section-intro">
            The Found Desk keeps the public facts public and the private proof private. You bring
            the details; the desk helps the right object find its way home.
          </p>
        </div>
        <div class="process-grid">
          <article class="process-card">
            <span class="process-number">01</span>
            <FilePlus2 class="process-icon" :size="28" aria-hidden="true" />
            <div>
              <h3>Post the public facts.</h3>
              <p>
                Tell the campus what was lost or found, where, and when. Add a photo if you have
                one. Private identifiers stay behind the desk.
              </p>
              <RouterLink class="card-link" :to="{ name: 'report-create' }">
                Start a notice <ArrowRight :size="14" aria-hidden="true" />
              </RouterLink>
            </div>
          </article>
          <article class="process-card">
            <span class="process-number">02</span>
            <Sparkles class="process-icon" :size="28" aria-hidden="true" />
            <div>
              <h3>Let the desk spot the match.</h3>
              <p>
                Category, wording, time, and place are scored into an explainable suggestion. A
                match is a helpful nudge, never an automatic claim.
              </p>
              <RouterLink class="card-link" :to="{ name: 'my-matches' }">
                See how matching works <ArrowRight :size="14" aria-hidden="true" />
              </RouterLink>
            </div>
          </article>
          <article class="process-card">
            <span class="process-number">03</span>
            <Handshake class="process-icon" :size="28" aria-hidden="true" />
            <div>
              <h3>Verify, meet, and reunite.</h3>
              <p>
                Submit a private claim, let designated staff review ownership, then collect in
                person. The handover is recorded only when it really happens.
              </p>
              <RouterLink class="card-link" :to="{ name: 'my-claims' }">
                Track a claim <ArrowRight :size="14" aria-hidden="true" />
              </RouterLink>
            </div>
          </article>
        </div>
      </div>
    </section>

    <section id="browse" v-reveal class="browse-section" aria-labelledby="browse-heading">
      <div class="browse-shell">
        <div class="section-heading-row">
          <div>
            <p class="eyebrow">The public ledger</p>
            <h2 id="browse-heading">Fresh on the desk.</h2>
          </div>
          <div class="kind-switch" role="group" aria-label="Filter by notice type">
            <button type="button" :class="{ active: !filters.kind }" :aria-pressed="!filters.kind" @click="filters.kind = ''; applyFilters()">
              All
            </button>
            <button type="button" :class="{ active: filters.kind === 'LOST' }" :aria-pressed="filters.kind === 'LOST'" @click="setKind('LOST')">
              Lost
            </button>
            <button type="button" :class="{ active: filters.kind === 'FOUND' }" :aria-pressed="filters.kind === 'FOUND'" @click="setKind('FOUND')">
              Found
            </button>
          </div>
        </div>

        <div class="category-chips" aria-label="Filter by category">
          <button class="category-chip" :class="{ active: !filters.categoryId }" type="button" @click="filters.categoryId = ''; applyFilters()">
            Everything
          </button>
          <button
            v-for="category in reference.categories"
            :key="category.categoryId"
            class="category-chip"
            :class="{ active: filters.categoryId === String(category.categoryId) }"
            type="button"
            @click="selectCategory(category.categoryId)"
          >
            {{ category.displayName }}
          </button>
        </div>

        <div class="filter-bar">
          <div class="filter-selects">
            <label>
              <span>Place on campus</span>
              <select v-model="filters.locationId" @change="applyFilters">
                <option value="">Anywhere on campus</option>
                <option v-for="location in reference.locations" :key="location.locationId" :value="String(location.locationId)">
                  {{ location.displayName }}
                </option>
              </select>
            </label>
            <label>
              <span>Words to look for</span>
              <span class="input-with-icon">
                <Search :size="14" aria-hidden="true" />
                <input v-model="filters.keyword" type="search" placeholder="e.g. blue, keys, library" @keyup.enter="applyFilters" />
              </span>
            </label>
          </div>
          <div class="filter-actions">
            <span class="results-count">{{ totalItems }} {{ totalItems === 1 ? 'notice' : 'notices' }}</span>
            <button class="button button-ghost button-compact filter-toggle" type="button" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
              <SlidersHorizontal :size="15" aria-hidden="true" /> Filters
            </button>
            <button v-if="hasFilters" class="text-button" type="button" @click="clearFilters">Clear</button>
            <button class="button button-primary button-compact" type="button" @click="applyFilters">
              Apply filters
            </button>
          </div>
        </div>

        <div v-if="filtersOpen" class="filter-drawer">
          <p class="muted">
            Showing {{ filters.kind ? filters.kind.toLowerCase() : 'all types' }}
            <template v-if="filters.keyword"> · “{{ filters.keyword }}”</template>
            <template v-if="filters.categoryId"> · {{ reference.categoryName(Number(filters.categoryId)) }}</template>
            <template v-if="filters.locationId"> · {{ reference.locationName(Number(filters.locationId)) }}</template>
          </p>
        </div>

        <ErrorNotice v-if="error" :message="error" />
        <LoadingBlock v-if="loading" />
        <template v-else>
          <div v-if="items.length" class="item-grid">
            <ItemCard
              v-for="(item, index) in items"
              :key="item.reportId"
              v-reveal="index * 35"
              :item="item"
              :class="{ 'item-card-featured': index === 0 && items.length >= 4 }"
            />
          </div>
          <EmptyState
            v-else
            title="No notices match this search"
            message="Try a broader word, another category, or clear the filters to see the whole ledger."
          >
            <button class="button button-secondary" type="button" @click="clearFilters">Clear the filters</button>
          </EmptyState>
        </template>

        <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="goToPage" />
      </div>
    </section>

    <section v-reveal class="stats-band" aria-label="Live desk statistics">
      <div class="stats-inner">
        <div class="stats-copy">
          <p class="eyebrow">The desk, right now</p>
          <h2>Small numbers.<br />Real relief.</h2>
          <p>
            Every number below is read live from the public ledger. Behind each one is a person
            hoping their day gets a little lighter.
          </p>
        </div>
        <div class="stats-grid">
          <div class="stat-item">
            <span class="stat-value"><CountUp :value="stats.total" /></span>
            <span class="stat-label">Live notices</span>
            <span class="stat-detail">On the public ledger today</span>
          </div>
          <div class="stat-item">
            <span class="stat-value"><CountUp :value="stats.lost" /></span>
            <span class="stat-label">Lost notices</span>
            <span class="stat-detail">Objects waiting to be spotted</span>
          </div>
          <div class="stat-item">
            <span class="stat-value"><CountUp :value="stats.found" /></span>
            <span class="stat-label">Found notices</span>
            <span class="stat-detail">Good news looking for an owner</span>
          </div>
          <div class="stat-item">
            <span class="stat-value"><CountUp :value="reference.categories.length" /></span>
            <span class="stat-label">Categories</span>
            <span class="stat-detail">From bags to bikes and beyond</span>
          </div>
        </div>
      </div>
    </section>

    <section v-reveal class="category-section">
      <div class="section-shell">
        <div class="section-heading-row">
          <div>
            <p class="eyebrow">Start with what went missing</p>
            <h2>What does the campus<br />leave behind?</h2>
          </div>
          <p class="section-intro">
            Pick a category to jump straight into the notices. These are the categories the desk
            uses to organise reports and power better matches.
          </p>
        </div>
        <div class="category-grid">
          <button
            v-for="category in reference.categories"
            :key="category.categoryId"
            class="category-tile"
            type="button"
            @click="selectCategory(category.categoryId)"
          >
            <img :src="categoryPhoto(category.code)" alt="" aria-hidden="true" loading="lazy" decoding="async" />
            <span>
              <strong>{{ category.displayName }}</strong>
              <small>Browse category <ArrowUpRight :size="12" aria-hidden="true" /></small>
            </span>
          </button>
        </div>
      </div>
    </section>

    <section id="private-by-design" v-reveal class="safety-section">
      <div class="safety-grid">
        <div class="safety-photo">
          <img :src="storageArchive" alt="Shelves of carefully stored and tagged items" loading="lazy" decoding="async" />
        </div>
        <div class="safety-copy">
          <p class="eyebrow">Private by design</p>
          <h2>Public facts. Private proof.</h2>
          <p>
            A lost-and-found desk only works when people trust it. The Found Desk keeps public
            notices separate from the details that prove ownership — so browsing is open, but
            evidence is not.
          </p>
          <div class="safety-points">
            <div class="safety-point">
              <ShieldCheck :size="18" aria-hidden="true" />
              <div>
                <strong>Ownership evidence stays private</strong>
                <span>Claim answers and files are visible only to the claimant and authorised staff.</span>
              </div>
            </div>
            <div class="safety-point">
              <Sparkles :size="18" aria-hidden="true" />
              <div>
                <strong>Matches explain themselves</strong>
                <span>Every suggestion shows the public factors behind it. A match never approves a claim.</span>
              </div>
            </div>
            <div class="safety-point">
              <Handshake :size="18" aria-hidden="true" />
              <div>
                <strong>Handovers are recorded, not assumed</strong>
                <span>An item is marked returned only after a staff-confirmed, in-person collection.</span>
              </div>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section v-if="returnedItems.length" id="recently-returned" v-reveal class="reunion-section">
      <div class="section-shell">
        <div class="section-heading-row">
          <div>
            <p class="eyebrow">Good news travels</p>
            <h2>Recently reunited.</h2>
          </div>
          <p class="section-intro">
            Real notices from the public ledger whose found-item state is now returned. A little
            proof that the desk is doing its job.
          </p>
        </div>
        <div class="reunion-grid">
          <article v-for="item in returnedItems" :key="item.reportId" class="reunion-card">
            <img :src="itemPhoto(item)" alt="" aria-hidden="true" loading="lazy" decoding="async" />
            <div class="reunion-card-body">
              <StatusBadge :status="item.foundItemStatus ?? 'RETURNED'" subtle />
              <h3>{{ item.title }}</h3>
              <p><CalendarDays :size="13" aria-hidden="true" /> {{ formatDate(item.occurredAt) }} · {{ item.eventLocationDescription }}</p>
              <RouterLink class="card-link" :to="{ name: 'item-detail', params: { id: item.reportId } }">
                Read the notice <ArrowRight :size="14" aria-hidden="true" />
              </RouterLink>
            </div>
          </article>
        </div>
      </div>
    </section>

    <section v-reveal class="cta-section">
      <div class="cta-panel">
        <div class="cta-copy">
          <p class="eyebrow">Be someone's good news</p>
          <h2>Found something?<br />Make someone's day.</h2>
          <p>
            A found notice takes a minute to post and can save someone a week of worry. The desk
            will keep the private details private and help arrange a safe return.
          </p>
          <div class="button-row">
            <RouterLink class="button button-primary" :to="{ name: 'report-create', query: { kind: 'FOUND' } }">
              <FilePlus2 :size="16" aria-hidden="true" /> Report a found item
            </RouterLink>
            <RouterLink class="button button-secondary" :to="{ name: 'register' }">
              Join the desk <ArrowRight :size="16" aria-hidden="true" />
            </RouterLink>
          </div>
        </div>
        <div class="cta-photo">
          <img :src="studentsOutside" alt="University students enjoying time together outside" loading="lazy" decoding="async" />
        </div>
      </div>
    </section>
  </div>
</template>
