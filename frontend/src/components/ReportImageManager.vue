<script setup lang="ts">
import { computed, ref } from 'vue'
import { ImagePlus, RefreshCw, Trash2 } from '@lucide/vue'
import { api, errorMessage } from '../lib/api'
import { imageOriginAfterChange, ownerImageUrl, uploadedImages } from '../lib/images'
import { itemPhoto, photoForKey } from '../lib/photos'
import { useToastStore } from '../stores/toast'
import type { ReportImage, ReportImageOrigin } from '../types/api'

const props = defineProps<{
  reportId: number
  images: ReportImage[]
  editable: boolean
  title?: string
  categoryCode?: string | null
  defaultImageKey?: string | null
  imageOrigin?: ReportImageOrigin | null
  publicationStatus?: string | null
}>()

const emit = defineEmits<{
  (event: 'updated', images: ReportImage[], origin: ReportImageOrigin): void
}>()
const toasts = useToastStore()
const input = ref<HTMLInputElement | null>(null)
const replaceInput = ref<HTMLInputElement | null>(null)
const replaceTarget = ref<number | null>(null)
const uploading = ref(false)
const replacing = ref<number | null>(null)
const deleting = ref<number | null>(null)
const error = ref('')

const uploads = computed(() => uploadedImages(props.images))
const showDefault = computed(
  () => uploads.value.length === 0 && props.imageOrigin !== 'NONE',
)
const defaultPhoto = computed(
  () => photoForKey(props.defaultImageKey) ?? itemPhoto({ title: props.title ?? '', categoryCode: props.categoryCode }),
)

function validateFile(file: File): void {
  if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
    throw new Error('Please use PNG, JPEG, or WebP images only.')
  }
  if (file.size > 5 * 1024 * 1024) {
    throw new Error('Each photo must be 5 MiB (about 5 MB) or smaller.')
  }
}

function emitUpdated(images: ReportImage[]): void {
  emit('updated', images, imageOriginAfterChange(images, props.defaultImageKey))
}

function moderationSuffix(): string {
  return props.publicationStatus === 'PUBLISHED' ? ' Sent back to moderation for review.' : ''
}

async function upload(event: Event): Promise<void> {
  const element = event.target as HTMLInputElement
  const files = Array.from(element.files ?? [])
  if (!files.length) return
  if (uploads.value.length + files.length > 5) {
    error.value = 'A report can have up to 5 photos.'
    element.value = ''
    return
  }
  uploading.value = true
  error.value = ''
  const updated = [...uploads.value]
  const failures: string[] = []
  let uploaded = 0
  try {
    for (const file of files) {
      try {
        validateFile(file)
        const form = new FormData()
        form.append('file', file)
        const { data } = await api.post<ReportImage>(
          `/api/v1/reports/${props.reportId}/images`,
          form,
          { headers: { 'Content-Type': 'multipart/form-data' } },
        )
        updated.push(data)
        uploaded += 1
        // Emit after every success so earlier photos stay in the UI even when
        // a later file in the same batch fails.
        emitUpdated([...updated])
      } catch (caught) {
        failures.push(`${file.name}: ${errorMessage(caught)}`)
      }
    }
    if (uploaded > 0) {
      toasts.push(
        `${uploaded} photo${uploaded === 1 ? '' : 's'} uploaded.${moderationSuffix()}`,
        'success',
      )
    }
    if (failures.length) {
      error.value = `Could not upload ${failures.length === 1 ? '1 photo' : `${failures.length} photos`} — ${failures.join('; ')}`
      toasts.push(error.value, 'error')
    }
  } finally {
    uploading.value = false
    element.value = ''
  }
}

function chooseReplacement(imageId: number): void {
  if (replacing.value !== null || uploading.value) return
  replaceTarget.value = imageId
  replaceInput.value?.click()
}

async function replaceSelected(event: Event): Promise<void> {
  const element = event.target as HTMLInputElement
  const file = element.files?.[0]
  const imageId = replaceTarget.value
  element.value = ''
  replaceTarget.value = null
  if (!file || imageId === null) return
  replacing.value = imageId
  error.value = ''
  try {
    validateFile(file)
    const form = new FormData()
    form.append('file', file)
    const { data } = await api.put<ReportImage>(
      `/api/v1/reports/${props.reportId}/images/${imageId}`,
      form,
      { headers: { 'Content-Type': 'multipart/form-data' } },
    )
    emitUpdated(uploads.value.map((image) => (image.imageId === imageId ? data : image)))
    toasts.push(`Photo replaced.${moderationSuffix()}`, 'success')
  } catch (caught) {
    error.value = errorMessage(caught)
    toasts.push(error.value, 'error')
  } finally {
    replacing.value = null
  }
}

async function remove(imageId: number): Promise<void> {
  if (!window.confirm('Remove this photo from the report?')) return
  deleting.value = imageId
  error.value = ''
  try {
    await api.delete(`/api/v1/reports/${props.reportId}/images/${imageId}`)
    emitUpdated(uploads.value.filter((image) => image.imageId !== imageId))
    toasts.push(`Photo removed.${moderationSuffix()}`, 'success')
  } catch (caught) {
    error.value = errorMessage(caught)
    toasts.push(error.value, 'error')
  } finally {
    deleting.value = null
  }
}
</script>

<template>
  <div class="report-image-manager">
    <div v-if="uploads.length" class="report-image-grid">
      <figure v-for="image in uploads" :key="image.imageId" class="report-image-tile">
        <img
          :src="ownerImageUrl(reportId, image.imageId)"
          :alt="image.altText || 'Uploaded item photo'"
          loading="lazy"
        />
        <span class="report-image-origin">Your photo</span>
        <div v-if="editable" class="report-image-actions">
          <button
            class="report-image-replace"
            type="button"
            :disabled="replacing !== null || uploading"
            :aria-label="replacing === image.imageId ? 'Replacing photo' : 'Replace photo'"
            title="Replace photo"
            @click="chooseReplacement(image.imageId)"
          >
            <RefreshCw :size="14" aria-hidden="true" />
          </button>
          <button
            class="report-image-remove"
            type="button"
            :disabled="deleting === image.imageId || replacing !== null"
            aria-label="Remove photo"
            title="Remove photo"
            @click="remove(image.imageId)"
          >
            <Trash2 :size="15" aria-hidden="true" />
          </button>
        </div>
      </figure>
    </div>
    <p v-if="uploads.length" class="photo-origin-note">
      These photos were uploaded by the reporter and are used for photo matching.
    </p>
    <figure v-else-if="showDefault" class="report-image-default">
      <img :src="defaultPhoto" alt="" aria-hidden="true" loading="lazy" />
      <figcaption>
        <span class="report-image-origin">Default illustration</span>
        <span>
          No photo was uploaded. This is a default illustration for the item category, not the
          actual item, and it is not used for matching.
        </span>
      </figcaption>
    </figure>
    <p v-else class="muted">No photo uploaded. This report has no display image.</p>
    <input
      ref="input"
      class="sr-only"
      type="file"
      accept="image/png,image/jpeg,image/webp"
      multiple
      @change="upload"
    />
    <input
      ref="replaceInput"
      class="sr-only"
      type="file"
      accept="image/png,image/jpeg,image/webp"
      @change="replaceSelected"
    />
    <div v-if="editable" class="button-row">
      <button
        class="button button-secondary button-compact"
        type="button"
        :disabled="uploading || replacing !== null || uploads.length >= 5"
        @click="input?.click()"
      >
        <ImagePlus :size="16" aria-hidden="true" />
        {{ uploading ? 'Uploading...' : uploads.length ? 'Add photos' : 'Upload a photo' }}
      </button>
      <span class="muted image-hint">
        PNG, JPEG, or WebP, up to 5 MiB each and up to 5 photos. Use the replace button on a
        photo to swap it.
      </span>
    </div>
    <p v-if="error" class="form-error">{{ error }}</p>
  </div>
</template>
