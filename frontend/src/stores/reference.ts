import { ref } from 'vue'
import { defineStore } from 'pinia'
import type {
  CategoryOption,
  LocationOption,
  StorageArrangementOption,
  StorageLocationOption,
} from '../types/api'
import { api } from '../lib/api'

export const useReferenceStore = defineStore('reference', () => {
  const categories = ref<CategoryOption[]>([])
  const locations = ref<LocationOption[]>([])
  const arrangements = ref<StorageArrangementOption[]>([])
  const storageLocations = ref<StorageLocationOption[]>([])
  const loading = ref(false)
  const loaded = ref(false)
  let loadPromise: Promise<void> | null = null

  function categoryName(categoryId: number | null | undefined): string {
    if (!categoryId) return 'Uncategorised'
    return (
      categories.value.find((category) => category.categoryId === categoryId)
        ?.displayName ?? 'Uncategorised'
    )
  }

  function locationName(locationId: number | null | undefined): string {
    if (!locationId) return ''
    return (
      locations.value.find((location) => location.locationId === locationId)
        ?.displayName ?? ''
    )
  }

  function arrangement(code: string | null | undefined): StorageArrangementOption | undefined {
    if (!code) return undefined
    return arrangements.value.find((option) => option.code === code)
  }

  async function load(force = false): Promise<void> {
    if (loaded.value && !force) return
    if (loadPromise) return loadPromise
    loading.value = true
    loadPromise = Promise.all([
      api.get<CategoryOption[]>('/api/v1/categories'),
      api.get<LocationOption[]>('/api/v1/locations'),
      api.get<StorageArrangementOption[]>('/api/v1/storage-arrangements'),
      api.get<StorageLocationOption[]>('/api/v1/storage-locations'),
    ])
      .then(([categoryResponse, locationResponse, arrangementResponse, storageResponse]) => {
        categories.value = categoryResponse.data
        locations.value = locationResponse.data
        arrangements.value = arrangementResponse.data
        storageLocations.value = storageResponse.data
        loaded.value = true
      })
      .finally(() => {
        loading.value = false
        loadPromise = null
      })
    return loadPromise
  }

  return {
    categories,
    locations,
    arrangements,
    storageLocations,
    loading,
    loaded,
    load,
    categoryName,
    locationName,
    arrangement,
  }
})
