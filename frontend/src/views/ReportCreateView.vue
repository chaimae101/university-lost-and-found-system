<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CheckCircle2, FilePlus2, ShieldCheck } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import { api, errorMessage } from '../lib/api'
import { localInputToUtc } from '../lib/format'
import { useReferenceStore } from '../stores/reference'
import type { OwnedReport } from '../types/api'

const route = useRoute()
const router = useRouter()
const reference = useReferenceStore()

const kind = ref<'LOST' | 'FOUND'>(
  route.query.kind === 'FOUND' ? 'FOUND' : 'LOST',
)
const loadingReference = ref(true)
const submitting = ref(false)
const error = ref('')
const created = ref<OwnedReport | null>(null)

function localNow(): string {
  return new Date(Date.now() - new Date().getTimezoneOffset() * 60_000)
    .toISOString()
    .slice(0, 16)
}

const form = reactive({
  title: '',
  publicDescription: '',
  categoryId: '',
  eventLocationId: '',
  eventLocationDescription: '',
  occurredAt: localNow(),
  privateIdentifiers: '',
  storageArrangementCode: '',
  storageLocationId: '',
})

const selectedArrangement = computed(() => reference.arrangement(form.storageArrangementCode))
const storageRequired = computed(() => selectedArrangement.value?.requiresStorageLocation ?? false)
const canSubmit = computed(
  () =>
    form.title.trim().length > 0 &&
    form.publicDescription.trim().length > 0 &&
    Boolean(form.categoryId) &&
    form.eventLocationDescription.trim().length > 0 &&
    Boolean(form.occurredAt) &&
    (kind.value === 'LOST' ||
      (Boolean(form.storageArrangementCode) &&
        (!storageRequired.value || Boolean(form.storageLocationId)))),
)

function selectLocation(): void {
  const location = reference.locations.find(
    (entry) => String(entry.locationId) === form.eventLocationId,
  )
  if (location) form.eventLocationDescription = location.displayName
}

function setKind(next: 'LOST' | 'FOUND'): void {
  kind.value = next
  created.value = null
  error.value = ''
  void router.replace({ query: { kind: next } })
}

async function submit(): Promise<void> {
  error.value = ''
  if (!canSubmit.value) {
    error.value = 'Complete all required fields before submitting the notice.'
    return
  }
  submitting.value = true
  try {
    const common = {
      title: form.title.trim(),
      publicDescription: form.publicDescription.trim(),
      categoryId: Number(form.categoryId),
      eventLocationId: form.eventLocationId ? Number(form.eventLocationId) : null,
      eventLocationDescription: form.eventLocationDescription.trim(),
      occurredAt: localInputToUtc(form.occurredAt),
      privateIdentifiers: form.privateIdentifiers.trim() || null,
    }
    const payload =
      kind.value === 'LOST'
        ? common
        : {
            ...common,
            storageArrangementCode: form.storageArrangementCode,
            storageLocationId: form.storageLocationId
              ? Number(form.storageLocationId)
              : null,
          }
    const { data } = await api.post<OwnedReport>(
      kind.value === 'LOST' ? '/api/v1/reports/lost' : '/api/v1/reports/found',
      payload,
    )
    created.value = data
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    submitting.value = false
  }
}

watch(
  () => form.storageArrangementCode,
  () => {
    if (!storageRequired.value) form.storageLocationId = ''
  },
)

onMounted(async () => {
  try {
    await reference.load()
    if (reference.arrangements.length) {
      form.storageArrangementCode =
        reference.arrangements.find((arrangement) => arrangement.code === 'FINDER_HELD')
          ?.code ?? reference.arrangements[0].code
    }
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loadingReference.value = false
  }
})
</script>

<template>
  <div class="report-view">
    <header class="report-header">
      <p class="eyebrow">Add a notice to the public ledger</p>
      <h1>{{ kind === 'LOST' ? 'Report a lost item' : 'Report a found item' }}</h1>
      <p class="page-header-description">
        Share only the facts the campus needs to identify and match the item. Private identifiers
        stay behind the desk and are never shown publicly.
      </p>
    </header>

    <div class="kind-switch large" role="group" aria-label="Notice type">
      <button
        type="button"
        :class="{ active: kind === 'LOST' }"
        :aria-pressed="kind === 'LOST'"
        @click="setKind('LOST')"
      >
        I lost something
      </button>
      <button
        type="button"
        :class="{ active: kind === 'FOUND' }"
        :aria-pressed="kind === 'FOUND'"
        @click="setKind('FOUND')"
      >
        I found something
      </button>
    </div>

    <section v-if="created" class="panel success-panel">
      <CheckCircle2 :size="34" aria-hidden="true" />
      <p class="eyebrow">Notice submitted</p>
      <h2>Your {{ kind === 'LOST' ? 'lost' : 'found' }} notice is in the queue</h2>
      <p>
        Notice no. <strong>{{ created.reportId }}</strong> is currently
        <strong>{{ created.publicationStatus.toLowerCase().replace('_', ' ') }}</strong>. The desk
        will review it before it appears on the public ledger.
      </p>
      <div class="button-row">
        <RouterLink class="button button-primary" :to="{ name: 'my-reports' }">
          Open my reports
        </RouterLink>
        <RouterLink class="button button-secondary" :to="{ name: 'home' }">
          Back to the ledger
        </RouterLink>
      </div>
    </section>

    <LoadingBlock v-else-if="loadingReference" />
    <form v-else class="notice-form" @submit.prevent="submit">
      <div class="notice-form-main">
        <section class="form-section">
          <div class="form-section-heading">
            <span>01</span>
            <div>
              <h2>The public facts</h2>
              <p>These details are visible to everyone browsing the desk.</p>
            </div>
          </div>
          <label>
            <span>Notice title <b aria-hidden="true">*</b></span>
            <input
              v-model="form.title"
              type="text"
              maxlength="160"
              placeholder="e.g. Blue leather wallet with silver clasp"
              required
            />
          </label>
          <label>
            <span>Public description <b aria-hidden="true">*</b></span>
            <textarea
              v-model="form.publicDescription"
              rows="5"
              maxlength="5000"
              placeholder="Colour, material, general condition, and any public detail that helps identify the item…"
              required
            />
            <small>{{ form.publicDescription.length }} / 5000</small>
          </label>
          <div class="form-grid two">
            <label>
              <span>Category <b aria-hidden="true">*</b></span>
              <select v-model="form.categoryId" required>
                <option value="" disabled>Select a category</option>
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
              <span>Date &amp; time <b aria-hidden="true">*</b></span>
              <input v-model="form.occurredAt" type="datetime-local" required />
            </label>
          </div>
          <div class="form-grid two">
            <label>
              <span>Campus location</span>
              <select v-model="form.eventLocationId" @change="selectLocation">
                <option value="">Not listed / other</option>
                <option
                  v-for="location in reference.locations"
                  :key="location.locationId"
                  :value="String(location.locationId)"
                >
                  {{ location.displayName }}
                </option>
              </select>
            </label>
            <label>
              <span>Location description <b aria-hidden="true">*</b></span>
              <input
                v-model="form.eventLocationDescription"
                type="text"
                maxlength="200"
                placeholder="e.g. North Library, second floor"
                required
              />
            </label>
          </div>
        </section>

        <section v-if="kind === 'FOUND'" class="form-section">
          <div class="form-section-heading">
            <span>02</span>
            <div>
              <h2>Where the item is now</h2>
              <p>Tell the desk how the found item is being kept.</p>
            </div>
          </div>
          <label>
            <span>Storage arrangement <b aria-hidden="true">*</b></span>
            <select v-model="form.storageArrangementCode" required>
              <option
                v-for="arrangement in reference.arrangements"
                :key="arrangement.arrangementId"
                :value="arrangement.code"
              >
                {{ arrangement.displayName }}
              </option>
            </select>
            <small v-if="selectedArrangement">{{ selectedArrangement.instructions }}</small>
          </label>
          <label v-if="storageRequired">
            <span>Storage location <b aria-hidden="true">*</b></span>
            <select v-model="form.storageLocationId" required>
              <option value="" disabled>Select a storage location</option>
              <option
                v-for="location in reference.storageLocations"
                :key="location.storageLocationId"
                :value="String(location.storageLocationId)"
              >
                {{ location.displayName }}
              </option>
            </select>
          </label>
        </section>

        <section class="form-section">
          <div class="form-section-heading">
            <span>{{ kind === 'FOUND' ? '03' : '02' }}</span>
            <div>
              <h2>Private identifiers</h2>
              <p>Optional. Only authorised reviewers can see this field.</p>
            </div>
          </div>
          <label>
            <span>Private identifying details</span>
            <textarea
              v-model="form.privateIdentifiers"
              rows="4"
              maxlength="4000"
              placeholder="e.g. an engraving, a hidden sticker, the contents inside…"
            />
            <small>Never put private identifiers in the public description.</small>
          </label>
        </section>
      </div>

      <aside class="notice-form-side">
        <section class="panel quiet-panel sticky-panel">
          <p class="eyebrow">Before you submit</p>
          <ul class="plain-list">
            <li>Public notices never include private identifiers or evidence.</li>
            <li>Found items need a custody arrangement the desk can verify.</li>
            <li>The desk reviews notices before they appear publicly.</li>
            <li>You can withdraw or update your notice from My reports.</li>
          </ul>
          <ErrorNotice v-if="error" :message="error" />
          <button class="button button-primary button-wide" type="submit" :disabled="submitting">
            <FilePlus2 :size="17" aria-hidden="true" />
            {{ submitting ? 'Submitting notice…' : 'Submit notice for review' }}
          </button>
          <p class="privacy-stamp">
            <ShieldCheck :size="15" aria-hidden="true" />
            Private details stay behind the desk.
          </p>
        </section>
      </aside>
    </form>
  </div>
</template>
