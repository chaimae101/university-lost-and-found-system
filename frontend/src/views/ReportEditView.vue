<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Save, ShieldCheck } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import ReportImageManager from '../components/ReportImageManager.vue'
import { api, errorMessage } from '../lib/api'
import { localInputToUtc, utcToLocalInput } from '../lib/format'
import { useReferenceStore } from '../stores/reference'
import { useToastStore } from '../stores/toast'
import type { OwnedReport, ReportImage, ReportImageOrigin } from '../types/api'

const route = useRoute()
const router = useRouter()
const reference = useReferenceStore()
const toasts = useToastStore()
const report = ref<OwnedReport | null>(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
// Keep the exact value returned by the API so saving without touching the
// date/time field preserves the original instant, including sub-second digits.
const originalOccurredAt = ref<string | null>(null)
const originalOccurredAtInput = ref('')
const form = reactive({
  title: '',
  publicDescription: '',
  categoryId: '',
  eventLocationId: '',
  eventLocationDescription: '',
  eventLocationUnknown: false,
  occurredAt: '',
  privateIdentifiers: '',
  storageArrangementCode: '',
  storageLocationId: '',
  valuable: false,
})
const selectedArrangement = computed(() => reference.arrangement(form.storageArrangementCode))
const storageRequired = computed(() => selectedArrangement.value?.requiresStorageLocation ?? false)
const editable = computed(
  () =>
    report.value !== null &&
    ['SUBMITTED', 'IN_REVIEW', 'PUBLISHED'].includes(report.value.publicationStatus),
)

function fill(data: OwnedReport): void {
  report.value = data
  form.title = data.title
  form.publicDescription = data.publicDescription
  form.categoryId = String(data.categoryId)
  form.eventLocationId = data.eventLocationId ? String(data.eventLocationId) : ''
  form.eventLocationDescription = data.eventLocationDescription ?? ''
  form.eventLocationUnknown = data.eventLocationUnknown ?? false
  form.occurredAt = utcToLocalInput(data.occurredAt)
  originalOccurredAt.value = data.occurredAt ?? null
  originalOccurredAtInput.value = form.occurredAt
  form.privateIdentifiers = data.privateIdentifiers ?? ''
  form.storageArrangementCode = data.storageArrangementCode ?? ''
  form.storageLocationId = data.storageLocationId ? String(data.storageLocationId) : ''
  form.valuable = data.valuable
}

function applyImages(images: ReportImage[], origin?: ReportImageOrigin): void {
  if (!report.value) return
  report.value.images = images
  report.value.imageOrigin =
    origin ?? (images.length ? 'USER_UPLOAD' : report.value.defaultImageKey ? 'DEFAULT' : 'NONE')
  // The server returns any published report to moderation when its photos change.
  if (report.value.publicationStatus === 'PUBLISHED') {
    report.value.publicationStatus = 'IN_REVIEW'
  }
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.get<OwnedReport>(`/api/v1/reports/${route.params.id}`)
    fill(data)
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function save(): Promise<void> {
  if (!report.value) return
  error.value = ''
  if (!form.title.trim() || !form.publicDescription.trim() || !form.categoryId) {
    error.value = 'Please add a title, description, and category.'
    return
  }
  if (!form.eventLocationUnknown && !form.eventLocationDescription.trim()) {
    error.value = 'Add a location description or mark the location as unknown.'
    return
  }
  if (report.value.reportKind === 'FOUND' && storageRequired.value && !form.storageLocationId) {
    error.value = 'Choose a storage location for this arrangement.'
    return
  }
  const wasPublished = report.value.publicationStatus === 'PUBLISHED'
  saving.value = true
  try {
    const { data } = await api.put<OwnedReport>(`/api/v1/reports/${report.value.reportId}`, {
      title: form.title.trim(),
      publicDescription: form.publicDescription.trim(),
      categoryId: Number(form.categoryId),
      eventLocationId:
        form.eventLocationUnknown || !form.eventLocationId ? null : Number(form.eventLocationId),
      eventLocationDescription: form.eventLocationUnknown
        ? null
        : form.eventLocationDescription.trim(),
      eventLocationUnknown: form.eventLocationUnknown,
      occurredAt:
        form.occurredAt === originalOccurredAtInput.value && originalOccurredAt.value
          ? originalOccurredAt.value
          : localInputToUtc(form.occurredAt),
      privateIdentifiers: form.privateIdentifiers.trim() || null,
      storageArrangementCode:
        report.value.reportKind === 'FOUND' ? form.storageArrangementCode : null,
      storageLocationId: form.storageLocationId ? Number(form.storageLocationId) : null,
      valuable: report.value.reportKind === 'FOUND' ? form.valuable : null,
    })
    fill(data)
    if (wasPublished && data.publicationStatus === 'IN_REVIEW') {
      toasts.push('Report updated and sent back to moderation for review.', 'success')
    } else {
      toasts.push('Report updated.', 'success')
    }
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    saving.value = false
  }
}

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
  await reference.load().catch(() => undefined)
  await load()
})
</script>

<template>
  <div class="report-view">
    <RouterLink class="back-link" :to="{ name: 'my-reports' }">
      <ArrowLeft :size="16" aria-hidden="true" /> Back to my reports
    </RouterLink>
    <LoadingBlock v-if="loading" />
    <ErrorNotice v-else-if="error && !report" :message="error" />
    <template v-else-if="report">
      <header class="report-header">
        <p class="eyebrow">Edit report no. {{ report.reportId }}</p>
        <h1>{{ report.title }}</h1>
        <p class="page-header-description">
          You can update the public details and photos while the report can still be edited. If the
          report is already published, changing its public details or photos sends it back to
          moderation until staff approve it again. Once a found item has an active claim or
          handover, these report details are locked. The item's physical custody location can still
          be updated by staff from the safekeeping screen.
        </p>
      </header>

      <div v-if="!editable" class="notice notice-info">
        <ShieldCheck :size="18" aria-hidden="true" />
        This report can't be edited at this stage. You can still view it in My reports.
      </div>

      <div v-if="report.publicationStatus === 'PUBLISHED'" class="notice notice-info">
        <ShieldCheck :size="18" aria-hidden="true" />
        This report is published. Changing its public details or photos sends it back to moderation
        (In review), so it is hidden from public search and matches until staff approve it again.
        Editing only the private identifiers keeps it published.
      </div>

      <div class="notice-form">
        <form class="notice-form-main" @submit.prevent="save">
          <section class="form-section">
            <div class="form-section-heading">
              <span>01</span>
              <div><h2>Public details</h2><p>These details are shown on the public board once the report is published.</p></div>
            </div>
            <label><span>Title</span><input v-model="form.title" type="text" maxlength="160" required /></label>
            <label>
              <span>Public description</span>
              <textarea v-model="form.publicDescription" rows="5" maxlength="5000" required />
            </label>
            <div class="form-grid two">
              <label>
                <span>Category</span>
                <select v-model="form.categoryId" required>
                  <option value="" disabled>Select a category</option>
                  <option v-for="category in reference.categories" :key="category.categoryId" :value="String(category.categoryId)">
                    {{ category.displayName }}
                  </option>
                </select>
              </label>
              <label><span>Date &amp; time</span><input v-model="form.occurredAt" type="datetime-local" step="1" required /></label>
            </div>
            <label class="check-row">
              <input v-model="form.eventLocationUnknown" type="checkbox" />
              <span>
                I don't know the location
                <small>No location match points will be given for this report.</small>
              </span>
            </label>
            <div class="form-grid two">
              <label>
                <span>Campus location</span>
                <select v-model="form.eventLocationId" :disabled="form.eventLocationUnknown">
                  <option value="">Not listed / other</option>
                  <option v-for="location in reference.locations" :key="location.locationId" :value="String(location.locationId)">
                    {{ location.displayName }}
                  </option>
                </select>
              </label>
              <label>
                <span>Location description</span>
                <input
                  v-model="form.eventLocationDescription"
                  type="text"
                  maxlength="200"
                  :disabled="form.eventLocationUnknown"
                  :required="!form.eventLocationUnknown"
                  :placeholder="form.eventLocationUnknown ? 'Location not known' : ''"
                />
              </label>
            </div>
          </section>

          <section v-if="report.reportKind === 'FOUND'" class="form-section">
            <div class="form-section-heading">
              <span>02</span>
              <div><h2>Safekeeping</h2><p>Changes are added to the history. Earlier entries are kept.</p></div>
            </div>
            <label>
              <span>Storage arrangement</span>
              <select v-model="form.storageArrangementCode" required>
                <option v-for="arrangement in reference.arrangements" :key="arrangement.code" :value="arrangement.code">
                  {{ arrangement.displayName }}
                </option>
              </select>
              <small v-if="selectedArrangement">{{ selectedArrangement.instructions }}</small>
            </label>
            <label v-if="storageRequired">
              <span>Storage location</span>
              <select v-model="form.storageLocationId" required>
                <option value="" disabled>Select a storage location</option>
                <option v-for="location in reference.storageLocations" :key="location.storageLocationId" :value="String(location.storageLocationId)">
                  {{ location.displayName }}
                </option>
              </select>
            </label>
            <label class="check-row">
              <input v-model="form.valuable" type="checkbox" />
              <span>This item may be valuable or need special care. Check the procedure with staff; this does not register it with the police.</span>
            </label>
          </section>

          <section class="form-section">
            <div class="form-section-heading">
              <span>03</span>
              <div><h2>Private identifiers</h2><p>These are never shown on public pages.</p></div>
            </div>
            <label>
              <span>Private identifying details</span>
              <textarea v-model="form.privateIdentifiers" rows="4" maxlength="4000" />
            </label>
          </section>

          <ErrorNotice v-if="error" :message="error" />
          <button v-if="editable" class="button button-primary" type="submit" :disabled="saving">
            <Save :size="16" aria-hidden="true" /> {{ saving ? 'Saving…' : 'Save changes' }}
          </button>
        </form>

        <aside class="notice-form-side">
          <section class="panel quiet-panel">
            <p class="eyebrow">Photos</p>
            <h2>Update report photos</h2>
            <ReportImageManager
              :report-id="report.reportId"
              :images="report.images"
              :editable="editable"
              :title="report.title"
              :category-code="report.categoryCode"
              :default-image-key="report.defaultImageKey"
              :image-origin="report.imageOrigin"
              :publication-status="report.publicationStatus"
              @updated="applyImages"
            />
            <p class="privacy-stamp">
              <ShieldCheck :size="15" aria-hidden="true" />
              Photos are stored with the report. Private identifiers and claim evidence are kept separate.
            </p>
          </section>
        </aside>
      </div>
    </template>
  </div>
</template>
