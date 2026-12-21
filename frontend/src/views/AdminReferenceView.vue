<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { MapPinned, Plus, RefreshCw, Save, Tags } from '@lucide/vue'
import AdminTabs from '../components/AdminTabs.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import StatusBadge from '../components/StatusBadge.vue'
import { api, errorMessage } from '../lib/api'
import { useReferenceStore } from '../stores/reference'
import { useToastStore } from '../stores/toast'
import type {
  CampusLocationAdmin,
  CategoryAdmin,
  StorageLocationAdmin,
} from '../types/api'

const reference = useReferenceStore()
const toasts = useToastStore()
const categories = ref<CategoryAdmin[]>([])
const locations = ref<CampusLocationAdmin[]>([])
const storageLocations = ref<StorageLocationAdmin[]>([])
const loading = ref(true)
const error = ref('')
const saving = ref(false)

const categoryForm = reactive({ code: '', displayName: '' })
const locationForm = reactive({
  code: '',
  displayName: '',
  buildingName: '',
  verificationStatus: 'UNVERIFIED',
  notes: '',
})
const storageForm = reactive({ code: '', displayName: '', campusLocationId: '' })
const selectedLocation = ref<CampusLocationAdmin | null>(null)
const editLocation = reactive({
  code: '',
  displayName: '',
  buildingName: '',
  verificationStatus: 'UNVERIFIED',
  notes: '',
  active: true,
})

async function loadAll(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const [categoryResponse, locationResponse, storageResponse] = await Promise.all([
      api.get<CategoryAdmin[]>('/api/v1/admin/categories'),
      api.get<CampusLocationAdmin[]>('/api/v1/admin/locations'),
      api.get<StorageLocationAdmin[]>('/api/v1/admin/storage-locations'),
    ])
    categories.value = categoryResponse.data
    locations.value = locationResponse.data
    storageLocations.value = storageResponse.data
    await reference.load(true).catch(() => undefined)
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function addCategory(): Promise<void> {
  if (!categoryForm.code.trim() || !categoryForm.displayName.trim()) return
  saving.value = true
  try {
    await api.post('/api/v1/admin/categories', {
      code: categoryForm.code.trim(),
      displayName: categoryForm.displayName.trim(),
      active: true,
    })
    categoryForm.code = ''
    categoryForm.displayName = ''
    toasts.push('Category added.', 'success')
    await loadAll()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    saving.value = false
  }
}

async function toggleCategory(category: CategoryAdmin): Promise<void> {
  try {
    await api.put(`/api/v1/admin/categories/${category.categoryId}`, {
      code: category.code,
      displayName: category.displayName,
      active: !category.active,
    })
    await loadAll()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function addLocation(): Promise<void> {
  if (!locationForm.code.trim() || !locationForm.displayName.trim()) return
  saving.value = true
  try {
    await api.post('/api/v1/admin/locations', {
      ...locationForm,
      buildingName: locationForm.buildingName.trim() || null,
      notes: locationForm.notes.trim() || null,
      active: true,
    })
    locationForm.code = ''
    locationForm.displayName = ''
    locationForm.buildingName = ''
    locationForm.notes = ''
    toasts.push('Campus location added.', 'success')
    await loadAll()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    saving.value = false
  }
}

function selectLocation(location: CampusLocationAdmin): void {
  selectedLocation.value = location
  editLocation.code = location.code
  editLocation.displayName = location.displayName
  editLocation.buildingName = location.buildingName ?? ''
  editLocation.verificationStatus = location.verificationStatus
  editLocation.notes = location.notes ?? ''
  editLocation.active = location.active
}

async function saveLocation(): Promise<void> {
  if (!selectedLocation.value) return
  saving.value = true
  try {
    await api.put(`/api/v1/admin/locations/${selectedLocation.value.locationId}`, {
      ...editLocation,
      buildingName: editLocation.buildingName.trim() || null,
      notes: editLocation.notes.trim() || null,
    })
    toasts.push('Location updated.', 'success')
    selectedLocation.value = null
    await loadAll()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    saving.value = false
  }
}

async function addStorageLocation(): Promise<void> {
  if (!storageForm.code.trim() || !storageForm.displayName.trim()) return
  saving.value = true
  try {
    await api.post('/api/v1/admin/storage-locations', {
      code: storageForm.code.trim(),
      displayName: storageForm.displayName.trim(),
      campusLocationId: storageForm.campusLocationId ? Number(storageForm.campusLocationId) : null,
      active: true,
    })
    storageForm.code = ''
    storageForm.displayName = ''
    storageForm.campusLocationId = ''
    toasts.push('Storage location added.', 'success')
    await loadAll()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  } finally {
    saving.value = false
  }
}

async function toggleStorageLocation(location: StorageLocationAdmin): Promise<void> {
  try {
    await api.put(`/api/v1/admin/storage-locations/${location.storageLocationId}`, {
      code: location.code,
      displayName: location.displayName,
      campusLocationId: location.campusLocationId,
      active: !location.active,
    })
    await loadAll()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

onMounted(loadAll)
</script>

<template>
  <div class="admin-view">
    <PageHeader
      eyebrow="Admin workspace"
      title="Locations and reference data"
      description="Manage categories, campus locations, and storage locations. Demonstration locations are marked unverified until an admin confirms the official campus name."
    >
      <template #actions>
        <button class="button button-ghost button-compact" type="button" @click="loadAll">
          <RefreshCw :size="16" aria-hidden="true" /> Refresh
        </button>
      </template>
    </PageHeader>
    <AdminTabs />
    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />

    <template v-else>
      <section class="panel reference-section">
        <div class="chart-panel-heading">
          <div><p class="eyebrow">Reports</p><h2>Categories</h2></div>
          <Tags :size="22" aria-hidden="true" />
        </div>
        <form class="form-grid four reference-add-form" @submit.prevent="addCategory">
          <label><span>Code</span><input v-model="categoryForm.code" type="text" placeholder="e.g. SPORTS" required /></label>
          <label><span>Display name</span><input v-model="categoryForm.displayName" type="text" required /></label>
          <div class="form-grid-footer">
            <button class="button button-primary button-compact" type="submit" :disabled="saving">
              <Plus :size="15" aria-hidden="true" /> Add category
            </button>
          </div>
        </form>
        <div class="data-table-wrap">
          <table class="data-table">
            <thead><tr><th>Code</th><th>Name</th><th>Status</th><th></th></tr></thead>
            <tbody>
              <tr v-for="category in categories" :key="category.categoryId">
                <td class="mono-cell">{{ category.code }}</td>
                <td>{{ category.displayName }}</td>
                <td><StatusBadge :status="category.active ? 'ACTIVE' : 'INACTIVE'" /></td>
                <td class="table-action"><button class="button button-ghost button-compact" type="button" @click="toggleCategory(category)">{{ category.active ? 'Deactivate' : 'Activate' }}</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section class="panel reference-section">
        <div class="chart-panel-heading">
          <div><p class="eyebrow">Campus</p><h2>Locations</h2></div>
          <MapPinned :size="22" aria-hidden="true" />
        </div>
        <form class="form-grid five reference-add-form" @submit.prevent="addLocation">
          <label><span>Code</span><input v-model="locationForm.code" type="text" placeholder="e.g. DEMO_GYM" required /></label>
          <label><span>Display name</span><input v-model="locationForm.displayName" type="text" required /></label>
          <label><span>Building</span><input v-model="locationForm.buildingName" type="text" /></label>
          <label><span>Verification</span><select v-model="locationForm.verificationStatus"><option value="UNVERIFIED">Unverified</option><option value="PENDING">Needs review</option><option value="VERIFIED">Verified</option></select></label>
          <label><span>Notes</span><input v-model="locationForm.notes" type="text" maxlength="500" /></label>
          <div class="form-grid-footer">
            <button class="button button-primary button-compact" type="submit" :disabled="saving"><Plus :size="15" aria-hidden="true" /> Add location</button>
          </div>
        </form>
        <div class="data-table-wrap">
          <table class="data-table">
            <thead><tr><th>Code</th><th>Name</th><th>Verification</th><th>Status</th><th></th></tr></thead>
            <tbody>
              <tr v-for="location in locations" :key="location.locationId">
                <td class="mono-cell">{{ location.code }}</td>
                <td>{{ location.displayName }}<br /><span class="muted">{{ location.buildingName }}</span></td>
                <td><StatusBadge :status="location.verificationStatus" /></td>
                <td><StatusBadge :status="location.active ? 'ACTIVE' : 'INACTIVE'" /></td>
                <td class="table-action"><button class="button button-ghost button-compact" type="button" @click="selectLocation(location)">Edit</button></td>
              </tr>
            </tbody>
          </table>
        </div>
        <form v-if="selectedLocation" class="form-grid five reference-add-form nested-form" @submit.prevent="saveLocation">
          <label><span>Code</span><input v-model="editLocation.code" type="text" required /></label>
          <label><span>Name</span><input v-model="editLocation.displayName" type="text" required /></label>
          <label><span>Verification</span><select v-model="editLocation.verificationStatus"><option value="UNVERIFIED">Unverified</option><option value="PENDING">Needs review</option><option value="VERIFIED">Verified</option></select></label>
          <label><span>Active</span><select v-model="editLocation.active"><option :value="true">Active</option><option :value="false">Inactive</option></select></label>
          <label><span>Notes</span><input v-model="editLocation.notes" type="text" maxlength="500" /></label>
          <div class="form-grid-footer">
            <button class="button button-primary button-compact" type="submit" :disabled="saving"><Save :size="15" aria-hidden="true" /> Save location</button>
            <button class="button button-secondary button-compact" type="button" @click="selectedLocation = null">Cancel</button>
          </div>
        </form>
      </section>

      <section class="panel reference-section">
        <div class="chart-panel-heading">
          <div><p class="eyebrow">Custody</p><h2>Storage locations</h2></div>
        </div>
        <form class="form-grid four reference-add-form" @submit.prevent="addStorageLocation">
          <label><span>Code</span><input v-model="storageForm.code" type="text" required /></label>
          <label><span>Display name</span><input v-model="storageForm.displayName" type="text" required /></label>
          <label><span>Campus location</span><select v-model="storageForm.campusLocationId"><option value="">None</option><option v-for="location in locations" :key="location.locationId" :value="String(location.locationId)">{{ location.displayName }}</option></select></label>
          <div class="form-grid-footer"><button class="button button-primary button-compact" type="submit" :disabled="saving"><Plus :size="15" aria-hidden="true" /> Add storage location</button></div>
        </form>
        <div class="data-table-wrap">
          <table class="data-table">
            <thead><tr><th>Code</th><th>Name</th><th>Status</th><th></th></tr></thead>
            <tbody>
              <tr v-for="location in storageLocations" :key="location.storageLocationId">
                <td class="mono-cell">{{ location.code }}</td>
                <td>{{ location.displayName }}</td>
                <td><StatusBadge :status="location.active ? 'ACTIVE' : 'INACTIVE'" /></td>
                <td class="table-action"><button class="button button-ghost button-compact" type="button" @click="toggleStorageLocation(location)">{{ location.active ? 'Deactivate' : 'Activate' }}</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </template>
  </div>
</template>
