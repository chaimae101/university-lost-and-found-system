<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, CalendarDays, Handshake, MapPin, ShieldCheck } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDate, reportKindLabel } from '../lib/format'
import { publicImageUrl } from '../lib/images'
import { itemPhoto } from '../lib/photos'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
import type { ClaimDetails, PublicItem } from '../types/api'

const route = useRoute()
const auth = useAuthStore()
const toasts = useToastStore()

const item = ref<PublicItem | null>(null)
const loading = ref(true)
const error = ref('')
const notFound = ref(false)
const privateSubmission = ref('')
const claimError = ref('')
const claimLoading = ref(false)
const submittedClaim = ref<ClaimDetails | null>(null)
const fallbackPhoto = computed(() =>
  item.value ? itemPhoto(item.value) : null,
)

const canClaim = computed(() => {
  if (!item.value || !auth.isAuthenticated) return false
  return (
    item.value.reportKind === 'FOUND' &&
    item.value.publicationStatus === 'PUBLISHED' &&
    item.value.foundItemStatus === 'AVAILABLE' &&
    !submittedClaim.value
  )
})

async function fetchItem(): Promise<void> {
  loading.value = true
  error.value = ''
  notFound.value = false
  try {
    const { data } = await api.get<PublicItem>(`/api/v1/items/${route.params.id}`)
    item.value = data
  } catch (caught) {
    const message = errorMessage(caught)
    if (message.toLowerCase().includes('not found')) {
      notFound.value = true
    } else {
      error.value = message
    }
  } finally {
    loading.value = false
  }
}

async function submitClaim(): Promise<void> {
  if (!item.value) return
  claimError.value = ''
  if (privateSubmission.value.trim().length < 20) {
    claimError.value = 'Describe at least 20 characters of private ownership evidence.'
    return
  }
  claimLoading.value = true
  try {
    const { data } = await api.post<ClaimDetails>('/api/v1/claims', {
      foundReportId: item.value.reportId,
      privateSubmission: privateSubmission.value.trim(),
    })
    submittedClaim.value = data
    privateSubmission.value = ''
    toasts.push('Claim submitted. The desk will review it privately.', 'success')
  } catch (caught) {
    claimError.value = errorMessage(caught)
  } finally {
    claimLoading.value = false
  }
}

onMounted(fetchItem)
</script>

<template>
  <div class="detail-view">
    <RouterLink class="back-link" :to="{ name: 'home' }">
      <ArrowLeft :size="16" aria-hidden="true" /> Back to the ledger
    </RouterLink>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />

    <section v-else-if="notFound" class="state-block state-empty">
      <h2>This notice is not on the public ledger</h2>
      <p>It may have been withdrawn, archived, or it never existed.</p>
      <RouterLink class="button button-secondary" :to="{ name: 'home' }">Browse notices</RouterLink>
    </section>

    <template v-else-if="item">
      <div class="detail-layout">
        <article class="notice-sheet">
          <div class="notice-sheet-topline">
            <span class="kind-stamp" :class="`kind-${item.reportKind.toLowerCase()}`">
              {{ reportKindLabel(item.reportKind) }}
            </span>
            <span class="notice-ref">Notice no. {{ item.reportId }}</span>
          </div>
          <div v-if="item.images.length" class="notice-gallery">
            <a
              v-for="image in item.images"
              :key="image.imageId"
              :href="publicImageUrl(item.reportId, image.imageId)"
              target="_blank"
              rel="noreferrer"
            >
              <img
                :src="publicImageUrl(item.reportId, image.imageId)"
                :alt="image.altText || item.title"
                loading="lazy"
              />
            </a>
          </div>
          <img
            v-else-if="fallbackPhoto"
            class="notice-fallback"
            :src="fallbackPhoto"
            alt=""
            aria-hidden="true"
          />
          <p class="eyebrow">{{ item.categoryName }}</p>
          <h1>{{ item.title }}</h1>
          <p v-if="item.valuable" class="notice notice-info">
            <ShieldCheck :size="18" aria-hidden="true" />
            <span>
              This item was reported as potentially valuable. If you found it, contact the
              university police station or designated university staff to confirm the appropriate
              safekeeping procedure before depositing it. The exact arrangements may vary.
            </span>
          </p>
          <p class="notice-description">{{ item.publicDescription }}</p>
          <dl class="notice-facts">
            <div>
              <dt><CalendarDays :size="17" aria-hidden="true" /> Date &amp; time</dt>
              <dd>{{ formatDate(item.occurredAt) }}</dd>
            </div>
            <div>
              <dt><MapPin :size="17" aria-hidden="true" /> Place</dt>
              <dd>{{ item.eventLocationDescription }}</dd>
            </div>
            <div>
              <dt><ShieldCheck :size="17" aria-hidden="true" /> Status</dt>
              <dd>
                <StatusBadge
                  :status="
                    item.reportKind === 'FOUND'
                      ? item.foundItemStatus ?? 'AVAILABLE'
                      : item.publicationStatus
                  "
                />
              </dd>
            </div>
          </dl>
          <p class="notice-privacy">
            Only public report facts are shown here. Private identifiers and claim evidence are
            never displayed on a public notice.
          </p>
        </article>

        <aside class="detail-sidebar">
          <section v-if="item.reportKind === 'FOUND'" class="panel claim-panel">
            <p class="eyebrow">Is this yours?</p>
            <h2>Make a private claim</h2>
            <template v-if="submittedClaim">
              <div class="notice notice-success">
                <ShieldCheck :size="18" aria-hidden="true" />
                <span>
                  Claim #{{ submittedClaim.claimId }} is
                  <strong>{{ submittedClaim.status.toLowerCase().replace('_', ' ') }}</strong>.
                </span>
              </div>
              <RouterLink class="button button-primary" :to="{ name: 'my-claims' }">
                Track this claim
              </RouterLink>
            </template>
            <template v-else-if="canClaim">
              <p>
                Describe a detail only the owner would know. This submission stays private and is
                reviewed by designated staff.
              </p>
              <form class="stack-form" @submit.prevent="submitClaim">
                <label>
                  <span>Private ownership evidence</span>
                  <textarea
                    v-model="privateSubmission"
                    rows="5"
                    maxlength="4000"
                    placeholder="e.g. a scratch, an engraving, the contents inside…"
                  />
                  <small>{{ privateSubmission.length }} / 4000 · at least 20 characters</small>
                </label>
                <ErrorNotice v-if="claimError" :message="claimError" />
                <button class="button button-primary" type="submit" :disabled="claimLoading">
                  <Handshake :size="17" aria-hidden="true" />
                  {{ claimLoading ? 'Submitting…' : 'Submit private claim' }}
                </button>
              </form>
            </template>
            <template v-else-if="!auth.isAuthenticated">
              <p>Sign in to submit a private claim for this item.</p>
              <RouterLink
                class="button button-primary"
                :to="{ name: 'login', query: { next: route.fullPath } }"
              >
                Sign in to claim
              </RouterLink>
            </template>
            <template v-else>
              <p class="muted">
                This item is no longer accepting new claims. If you already hold an approved
                claim, check your collection details.
              </p>
              <RouterLink class="button button-secondary" :to="{ name: 'my-claims' }">
                View my claims
              </RouterLink>
            </template>
          </section>

          <section v-else class="panel claim-panel">
            <p class="eyebrow">Did you find this?</p>
            <h2>Post a found notice</h2>
            <p>
              If this lost notice matches an object you found, post a found notice so the desk
              can suggest the match and keep the handover documented.
            </p>
            <RouterLink
              class="button button-primary"
              :to="{ name: 'report-create', query: { kind: 'FOUND' } }"
            >
              Report a found item
            </RouterLink>
          </section>

          <section class="panel quiet-panel">
            <p class="eyebrow">At the desk</p>
            <ul class="plain-list">
              <li>Claims are reviewed by designated staff, not by the finder.</li>
              <li>A match suggestion is advice; it never approves a claim.</li>
              <li>Collection is recorded only after an in-person handover.</li>
            </ul>
          </section>
        </aside>
      </div>
    </template>
  </div>
</template>
