<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CheckCircle2, FilePlus2, ImagePlus, ShieldCheck, X } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import { api, errorMessage } from '../lib/api'
import { localInputToUtc } from '../lib/format'
import { useReferenceStore } from '../stores/reference'
import type { OwnedReport } from '../types/api'
import libraryShelves from '../assets/photos/library-shelves.webp'

const route = useRoute()
const router = useRouter()
const reference = useReferenceStore()

const kind = ref<'LOST' | 'FOUND'>(
  route.query.kind === 'FOUND' ? 'FOUND' : 'LOST',
)
const loadingReference = ref(true)
const submitting = ref(false)
const error = ref('')
const imageError = ref('')
const imageWarning = ref('')
const created = ref<OwnedReport | null>(null)
const photoInput = ref<HTMLInputElement | null>(null)
const photos = ref<{ file: File; preview: string }[]>([])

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
  eventLocationUnknown: false,
  occurredAt: localNow(),
  privateIdentifiers: '',
  storageArrangementCode: '',
  storageLocationId: '',
  valuable: false,
})

const selectedArrangement = computed(() => reference.arrangement(form.storageArrangementCode))
const storageRequired = computed(() => selectedArrangement.value?.requiresStorageLocation ?? false)
const canSubmit = computed(
  () =>
    form.title.trim().length > 0 &&
    form.publicDescription.trim().length > 0 &&
    Boolean(form.categoryId) &&
    (form.eventLocationUnknown || form.eventLocationDescription.trim().length > 0) &&
    Boolean(form.occurredAt) &&
    (kind.value === 'LOST' ||
      (Boolean(form.storageArrangementCode) &&
        (!storageRequired.value || Boolean(form.storageLocationId)))),
)

function selectLocation(): void {
  if (form.eventLocationUnknown) return
  const location = reference.locations.find(
    (entry) => String(entry.locationId) === form.eventLocationId,
  )
  if (location) form.eventLocationDescription = location.displayName
}

function setKind(next: 'LOST' | 'FOUND'): void {
  kind.value = next
  created.value = null
  error.value = ''
  imageWarning.value = ''
  void router.replace({ query: { kind: next } })
}

function addPhotos(event: Event): void {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? [])
  imageError.value = ''
  if (photos.value.length + files.length > 5) {
    imageError.value = 'You can add up to 5 photos.'
    input.value = ''
    return
  }
  for (const file of files) {
    if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
      imageError.value = 'Please use PNG, JPEG, or WebP images only.'
      continue
    }
    if (file.size > 5 * 1024 * 1024) {
      imageError.value = 'Each photo must be 5 MiB (about 5 MB) or smaller.'
      continue
    }
    photos.value.push({ file, preview: URL.createObjectURL(file) })
  }
  input.value = ''
}

function removePhoto(index: number): void {
  const photo = photos.value[index]
  if (photo) URL.revokeObjectURL(photo.preview)
  photos.value.splice(index, 1)
}

async function uploadPhotos(reportId: number): Promise<void> {
  if (!photos.value.length) return
  const failed: string[] = []
  for (const photo of photos.value) {
    const formData = new FormData()
    formData.append('file', photo.file)
    try {
      await api.post(`/api/v1/reports/${reportId}/images`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      })
    } catch (caught) {
      failed.push(errorMessage(caught))
    }
  }
  photos.value.forEach((photo) => URL.revokeObjectURL(photo.preview))
  photos.value = []
  if (failed.length) {
    imageWarning.value =
      `Your report was saved, but ${failed.length} photo(s) could not be uploaded: ${failed[0]}`
  }
}

async function submit(): Promise<void> {
  error.value = ''
  if (!canSubmit.value) {
    error.value = 'Please fill in all required fields before submitting your report.'
    return
  }
  submitting.value = true
  try {
    const common = {
      title: form.title.trim(),
      publicDescription: form.publicDescription.trim(),
      categoryId: Number(form.categoryId),
      eventLocationId:
        form.eventLocationUnknown || !form.eventLocationId ? null : Number(form.eventLocationId),
      eventLocationDescription: form.eventLocationUnknown
        ? null
        : form.eventLocationDescription.trim(),
      eventLocationUnknown: form.eventLocationUnknown,
      occurredAt: localInputToUtc(form.occurredAt),
      privateIdentifiers: form.privateIdentifiers.trim() || null,
      valuable: kind.value === 'FOUND' ? form.valuable : null,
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
    await uploadPhotos(data.reportId)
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

watch(
  () => form.eventLocationUnknown,
  (unknown) => {
    if (unknown) {
      form.eventLocationId = ''
      form.eventLocationDescription = ''
    }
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
      <p class="eyebrow">Post a report on the public board</p>
      <h1>{{ kind === 'LOST' ? 'Report a lost item' : 'Report a found item' }}</h1>
      <p class="page-header-description">
        Share only the details the campus needs to identify and match the item. Private details
        are only seen by staff and are never shown publicly.
      </p>
    </header>

    <div class="kind-switch large" role="group" aria-label="Report type">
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

    <div class="form-progress" aria-label="Report progress">
      <span class="active"><b>01</b> Public details</span>
      <span><b>02</b> Photos &amp; storage</span>
      <span><b>03</b> Private details &amp; review</span>
    </div>

    <section v-if="created" class="panel success-panel">
      <CheckCircle2 :size="34" aria-hidden="true" />
      <p class="eyebrow">Report submitted</p>
      <h2>Your {{ kind === 'LOST' ? 'lost' : 'found' }} report has been sent for review</h2>
      <p>
        Report no. <strong>{{ created.reportId }}</strong> is currently
        <strong>{{ created.publicationStatus.toLowerCase().replace('_', ' ') }}</strong>. Staff
        will review it before it appears on the public board.
      </p>
      <p v-if="imageWarning" class="notice notice-error">{{ imageWarning }}</p>
      <div class="button-row">
        <RouterLink class="button button-primary" :to="{ name: 'my-reports' }">
          Open my reports
        </RouterLink>
        <RouterLink class="button button-secondary" :to="{ name: 'home' }">
          Back to home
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
              <h2>Public details</h2>
              <p>Anyone can see these details on the public board.</p>
            </div>
          </div>
          <label>
            <span>Report title <b aria-hidden="true">*</b></span>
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
              placeholder="Color, material, condition, and any other public detail that helps identify the item…"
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
          <label class="check-row">
            <input v-model="form.eventLocationUnknown" type="checkbox" />
            <span>
              I don't know the location
              <small>
                Select this if you do not remember where the item was lost or found. No location
                match points will be given for this report.
              </small>
            </span>
          </label>
          <div class="form-grid two">
            <label>
              <span>Campus location</span>
              <select v-model="form.eventLocationId" :disabled="form.eventLocationUnknown" @change="selectLocation">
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
              <span>Location description <b v-if="!form.eventLocationUnknown" aria-hidden="true">*</b></span>
              <input
                v-model="form.eventLocationDescription"
                type="text"
                maxlength="200"
                :placeholder="form.eventLocationUnknown ? 'Location not known' : 'e.g. North Library, second floor'"
                :disabled="form.eventLocationUnknown"
                :required="!form.eventLocationUnknown"
              />
            </label>
          </div>
        </section>

        <section class="form-section">
          <div class="form-section-heading">
            <span>02</span>
            <div>
              <h2>Photos <span class="optional-label">optional</span></h2>
              <p>
                A clear photo helps people identify the item. Photos are recommended for found
                items, but they are optional. Skip the photo if it is unsafe or hard to take.
              </p>
            </div>
          </div>
          <input
            ref="photoInput"
            class="sr-only"
            type="file"
            accept="image/png,image/jpeg,image/webp"
            multiple
            @change="addPhotos"
          />
          <div v-if="photos.length" class="image-preview-grid">
            <figure v-for="(photo, index) in photos" :key="photo.preview">
              <img :src="photo.preview" alt="Preview of the selected photo" />
              <button type="button" aria-label="Remove photo" @click="removePhoto(index)">
                <X :size="15" aria-hidden="true" />
              </button>
            </figure>
          </div>
          <div class="photo-dropzone">
            <div>
              <strong>Help people spot the item.</strong>
              <p class="muted">A clear photo taken in good light makes it easier to match and identify the item.</p>
            </div>
            <button
              class="button button-secondary button-compact"
              type="button"
              :disabled="photos.length >= 5"
              @click="photoInput?.click()"
            >
              <ImagePlus :size="16" aria-hidden="true" /> Choose photos
            </button>
            <span class="muted image-hint">PNG, JPEG, or WebP · 5 MiB each · up to 5 photos</span>
          </div>
          <ErrorNotice v-if="imageError" :message="imageError" />
        </section>

        <section v-if="kind === 'FOUND'" class="form-section">
          <div class="form-section-heading">
            <span>03</span>
            <div>
              <h2>Where the item is now</h2>
              <p>Tell us how the found item is being stored.</p>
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
          <label class="check-row">
            <input v-model="form.valuable" type="checkbox" />
            <span>
              This item may be valuable or need special care.
              <small>
                If it is valuable, contact the university police or the staff in charge before
                handing it in, and confirm the right procedure. Rules can vary, and this site does
                not register the item with the police.
              </small>
            </span>
          </label>
        </section>

        <section class="form-section">
          <div class="form-section-heading">
            <span>{{ kind === 'FOUND' ? '04' : '03' }}</span>
            <div>
              <h2>Private identifiers</h2>
              <p>Optional. Only authorized reviewers can see this.</p>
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
          <img class="form-aside-photo" :src="libraryShelves" alt="Library shelves" loading="lazy" />
          <p class="eyebrow">Before you submit</p>
          <ul class="plain-list">
            <li>Public reports never show private identifiers or evidence.</li>
            <li>For found items, staff need to be able to check where the item is kept.</li>
            <li>Staff review every report before it goes on the public board.</li>
            <li>You can edit or withdraw your report from My reports.</li>
          </ul>
          <ErrorNotice v-if="error" :message="error" />
          <button class="button button-primary button-wide" type="submit" :disabled="submitting">
            <FilePlus2 :size="17" aria-hidden="true" />
            {{ submitting ? 'Submitting report…' : 'Submit report for review' }}
          </button>
          <p class="privacy-stamp">
            <ShieldCheck :size="15" aria-hidden="true" />
            Private details stay private.
          </p>
        </section>
      </aside>
    </form>
  </div>
</template>
