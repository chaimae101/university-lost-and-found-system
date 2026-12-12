<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Save, ShieldCheck } from '@lucide/vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import ReportImageManager from '../components/ReportImageManager.vue'
import { api, errorMessage } from '../lib/api'
import { localInputToUtc, toUtcLocalInput } from '../lib/format'
import { useReferenceStore } from '../stores/reference'
import { useToastStore } from '../stores/toast'
import type { OwnedReport } from '../types/api'

const route = useRoute()
const router = useRouter()
const reference = useReferenceStore()
const toasts = useToastStore()
const report = ref<OwnedReport | null>(null)
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const form = reactive({
  title: '',
  publicDescription: '',
  categoryId: '',
  eventLocationId: '',
  eventLocationDescription: '',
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
  form.eventLocationDescription = data.eventLocationDescription
  form.occurredAt = toUtcLocalInput(data.occurredAt)
  form.privateIdentifiers = data.privateIdentifiers ?? ''
  form.storageArrangementCode = data.storageArrangementCode ?? ''
  form.storageLocationId = ''
  form.valuable = data.valuable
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
    error.value = 'Title, description, and category are required.'
    return
  }
  if (report.value.reportKind === 'FOUND' && storageRequired.value && !form.storageLocationId) {
    error.value = 'Select the storage location for this arrangement.'
    return
  }
  saving.value = true
  try {
    const { data } = await api.put<OwnedReport>(`/api/v1/reports/${report.value.reportId}`, {
      title: form.title.trim(),
      publicDescription: form.publicDescription.trim(),
      categoryId: Number(form.categoryId),
      eventLocationId: form.eventLocationId ? Number(form.eventLocationId) : null,
      eventLocationDescription: form.eventLocationDescription.trim(),
      occurredAt: localInputToUtc(form.occurredAt),
      privateIdentifiers: form.privateIdentifiers.trim() || null,
      storageArrangementCode:
        report.value.reportKind === 'FOUND' ? form.storageArrangementCode : null,
      storageLocationId: form.storageLocationId ? Number(form.storageLocationId) : null,
      valuable: report.value.reportKind === 'FOUND' ? form.valuable : null,
    })
    fill(data)
    toasts.push('Report updated.', 'success')
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    saving.value = false
  }
}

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
        <p class="eyebrow">Edit notice no. {{ report.reportId }}</p>
        <h1>{{ report.title }}</h1>
        <p class="page-header-description">
          Update public facts and photos while the report is eligible. A found item with an active
          claim, reservation, or completed handover cannot be edited.
        </p>
      </header>

      <div v-if="!editable" class="notice notice-info">
        <ShieldCheck :size="18" aria-hidden="true" />
        This report is no longer editable in its current state. You can still view it from My reports.
      </div>

      <div class="notice-form">
        <form class="notice-form-main" @submit.prevent="save">
          <section class="form-section">
            <div class="form-section-heading">
              <span>01</span>
              <div><h2>Public facts</h2><p>These fields are visible on the public ledger once published.</p></div>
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
              <label><span>Date &amp; time</span><input v-model="form.occurredAt" type="datetime-local" required /></label>
            </div>
            <div class="form-grid two">
              <label>
                <span>Campus location</span>
                <select v-model="form.eventLocationId">
                  <option value="">Not listed / other</option>
                  <option v-for="location in reference.locations" :key="location.locationId" :value="String(location.locationId)">
                    {{ location.displayName }}
                  </option>
                </select>
              </label>
              <label><span>Location description</span><input v-model="form.eventLocationDescription" type="text" maxlength="200" required /></label>
            </div>
          </section>

          <section v-if="report.reportKind === 'FOUND'" class="form-section">
            <div class="form-section-heading">
              <span>02</span>
              <div><h2>Safekeeping</h2><p>Changes append custody history; they do not erase earlier events.</p></div>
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
              <span>This is potentially valuable or needs special safekeeping. Confirm the procedure with staff; this does not register it with police.</span>
            </label>
          </section>

          <section class="form-section">
            <div class="form-section-heading">
              <span>03</span>
              <div><h2>Private identifiers</h2><p>Never shown on public pages.</p></div>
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
              @updated="report.images = $event"
            />
            <p class="privacy-stamp">
              <ShieldCheck :size="15" aria-hidden="true" />
              Photos are served from the report record; private identifiers and claim evidence are separate.
            </p>
          </section>
        </aside>
      </div>
    </template>
  </div>
</template>
