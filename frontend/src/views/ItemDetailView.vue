<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, CalendarDays, Handshake, MapPin, ShieldCheck } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { formatDate, locationLabel, reportKindLabel } from '../lib/format'
import { publicImageUrl, uploadedImages, usesDefaultImage } from '../lib/images'
import { itemPhoto } from '../lib/photos'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
import type { ClaimDeclarationTemplate, ClaimDetails, PublicItem } from '../types/api'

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
const declaration = ref<ClaimDeclarationTemplate | null>(null)
const declarationLoading = ref(false)
const declarationAccepted = ref(false)
const typedSignature = ref('')
const uploadedPhotos = computed(() => (item.value ? uploadedImages(item.value.images) : []))
const showDefaultPhoto = computed(() => (item.value ? usesDefaultImage(item.value) : false))
const fallbackPhoto = computed(() =>
  showDefaultPhoto.value && item.value ? itemPhoto(item.value) : null,
)
const isReturnedFoundItem = computed(
  () => item.value?.reportKind === 'FOUND' && item.value?.foundItemStatus === 'RETURNED',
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

function normalizeName(value: string): string {
  return value.trim().replace(/\s+/g, ' ').toLowerCase()
}

async function loadDeclaration(): Promise<void> {
  if (!auth.isAuthenticated || declaration.value || declarationLoading.value) return
  declarationLoading.value = true
  try {
    const { data } = await api.get<ClaimDeclarationTemplate>('/api/v1/claims/declaration')
    declaration.value = data
  } catch {
    // The declaration is requested again when the form is opened; failing to
    // load it blocks submission with a clear message instead of silently skipping it.
  } finally {
    declarationLoading.value = false
  }
}

async function submitClaim(): Promise<void> {
  if (!item.value) return
  claimError.value = ''
  if (privateSubmission.value.trim().length < 20) {
    claimError.value = 'Please write at least 20 characters of private proof of ownership.'
    return
  }
  if (!declaration.value) {
    claimError.value = 'The claimant declaration could not be loaded. Refresh the page and try again.'
    return
  }
  if (!declarationAccepted.value) {
    claimError.value = 'Accept the claimant declaration before submitting your claim.'
    return
  }
  const signature = typedSignature.value.trim().replace(/\s+/g, ' ')
  if (!signature) {
    claimError.value = 'Type your full name to sign the claimant declaration.'
    return
  }
  if (normalizeName(signature) !== normalizeName(auth.user?.displayName ?? '')) {
    claimError.value =
      'Type your full name exactly as it appears on your account to sign the declaration.'
    return
  }
  claimLoading.value = true
  try {
    const { data } = await api.post<ClaimDetails>('/api/v1/claims', {
      foundReportId: item.value.reportId,
      privateSubmission: privateSubmission.value.trim(),
      declarationAccepted: true,
      typedSignature: signature,
    })
    submittedClaim.value = data
    privateSubmission.value = ''
    declarationAccepted.value = false
    typedSignature.value = ''
    toasts.push('Claim submitted. Staff will review it privately.', 'success')
  } catch (caught) {
    claimError.value = errorMessage(caught)
  } finally {
    claimLoading.value = false
  }
}

watch(
  () => auth.isAuthenticated,
  (authenticated) => {
    if (authenticated) void loadDeclaration()
  },
)

onMounted(async () => {
  await fetchItem()
  if (auth.isAuthenticated) await loadDeclaration()
})
</script>

<template>
  <div class="detail-view">
    <RouterLink class="back-link" :to="{ name: 'home' }">
      <ArrowLeft :size="16" aria-hidden="true" /> Back to the public board
    </RouterLink>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />

    <section v-else-if="notFound" class="state-block state-empty">
      <h2>This report is not on the public board</h2>
      <p>It may have been withdrawn, archived, or it may never have existed.</p>
      <RouterLink class="button button-secondary" :to="{ name: 'home' }">Browse reports</RouterLink>
    </section>

    <template v-else-if="item">
      <div class="detail-layout">
        <article class="notice-sheet">
          <div class="notice-sheet-topline">
            <span class="kind-stamp" :class="`kind-${item.reportKind.toLowerCase()}`">
              {{ reportKindLabel(item.reportKind) }}
            </span>
            <span class="notice-ref">Report no. {{ item.reportId }}</span>
          </div>
          <div v-if="uploadedPhotos.length" class="notice-gallery">
            <a
              v-for="image in uploadedPhotos"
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
          <p v-if="uploadedPhotos.length" class="photo-origin-note">
            Photo uploaded by the reporter.
          </p>
          <figure v-else-if="fallbackPhoto" class="notice-fallback-wrap">
            <img
              class="notice-fallback"
              :src="fallbackPhoto"
              alt=""
              aria-hidden="true"
            />
            <figcaption class="photo-origin-note">
              <template v-if="isReturnedFoundItem">
                This item has been returned. Its original photo is no longer shown publicly.
              </template>
              <template v-else>
                No photo was uploaded. This default illustration represents the item category and
                is not the actual item.
              </template>
            </figcaption>
          </figure>
          <p class="eyebrow">{{ item.categoryName }}</p>
          <h1>{{ item.title }}</h1>
          <p v-if="item.valuable" class="notice notice-info">
            <ShieldCheck :size="18" aria-hidden="true" />
            <span>
              This item was reported as possibly valuable. If you found it, contact the
              university police or the staff in charge to confirm the right safekeeping steps
              before handing it in. The exact rules may vary.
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
              <dd>{{ locationLabel(item.eventLocationDescription, item.eventLocationUnknown) }}</dd>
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
            Only public report details are shown here. Private identifiers and claim evidence are
            never shown on a public report.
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
                Describe a detail that only the owner would know. Your answer stays private and is
                reviewed by staff.
              </p>
              <form class="stack-form" @submit.prevent="submitClaim">
                <label>
                  <span>Private proof of ownership</span>
                  <textarea
                    v-model="privateSubmission"
                    rows="5"
                    maxlength="4000"
                    placeholder="e.g. a scratch, an engraving, the contents inside…"
                  />
                  <small>{{ privateSubmission.length }} / 4000 · at least 20 characters</small>
                </label>
                <div v-if="declaration" class="declaration-box">
                  <p class="eyebrow">{{ declaration.title }} · Version {{ declaration.version }}</p>
                  <p v-for="(paragraph, index) in declaration.paragraphs" :key="index">
                    {{ paragraph }}
                  </p>
                </div>
                <p v-else-if="declarationLoading" class="muted">Loading the claimant declaration…</p>
                <label class="check-row declaration-check">
                  <input v-model="declarationAccepted" type="checkbox" />
                  <span>
                    I have read and accept the claimant declaration. I confirm that the information
                    in this claim is true and accurate.
                  </span>
                </label>
                <label>
                  <span>Typed signature</span>
                  <input
                    v-model="typedSignature"
                    type="text"
                    maxlength="160"
                    autocomplete="off"
                    :placeholder="auth.user?.displayName || 'Your full name'"
                  />
                  <small>
                    Type your full name as it appears on your account ({{ auth.user?.displayName }})
                    to sign the declaration.
                  </small>
                </label>
                <ErrorNotice v-if="claimError" :message="claimError" />
                <button class="button button-primary" type="submit" :disabled="claimLoading">
                  <Handshake :size="17" aria-hidden="true" />
                  {{ claimLoading ? 'Submitting…' : 'Submit private claim' }}
                </button>
              </form>
            </template>
            <template v-else-if="!auth.isAuthenticated">
              <p>Sign in to make a private claim for this item.</p>
              <RouterLink
                class="button button-primary"
                :to="{ name: 'login', query: { next: route.fullPath } }"
              >
                Sign in to claim
              </RouterLink>
            </template>
            <template v-else>
              <p class="muted">
                This item is no longer accepting new claims. If your claim was already approved,
                check your handover details.
              </p>
              <RouterLink class="button button-secondary" :to="{ name: 'my-claims' }">
                View my claims
              </RouterLink>
            </template>
          </section>

          <section v-else class="panel claim-panel">
            <p class="eyebrow">Did you find this?</p>
            <h2>Post a found report</h2>
            <p>
              If this lost report matches something you found, post a found report. The system can
              then suggest a possible match, and staff can keep a record of the handover.
            </p>
            <RouterLink
              class="button button-primary"
              :to="{ name: 'report-create', query: { kind: 'FOUND' } }"
            >
              Report a found item
            </RouterLink>
          </section>

          <section class="panel quiet-panel">
            <p class="eyebrow">How it works</p>
            <ul class="plain-list">
              <li>Staff review every claim. The finder does not decide.</li>
              <li>A possible match is only a suggestion. It never approves a claim.</li>
              <li>An item is marked as collected only after it is handed over in person.</li>
            </ul>
          </section>
        </aside>
      </div>
    </template>
  </div>
</template>
