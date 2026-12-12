<script setup lang="ts">
import { ref } from 'vue'
import { ImagePlus, Trash2 } from '@lucide/vue'
import { api, errorMessage } from '../lib/api'
import { ownerImageUrl } from '../lib/images'
import { useToastStore } from '../stores/toast'
import type { ReportImage } from '../types/api'

const props = defineProps<{
  reportId: number
  images: ReportImage[]
  editable: boolean
}>()

const emit = defineEmits<{ (event: 'updated', images: ReportImage[]): void }>()
const toasts = useToastStore()
const input = ref<HTMLInputElement | null>(null)
const uploading = ref(false)
const deleting = ref<number | null>(null)
const error = ref('')

async function upload(event: Event): Promise<void> {
  const element = event.target as HTMLInputElement
  const files = Array.from(element.files ?? [])
  if (!files.length) return
  if (props.images.length + files.length > 5) {
    error.value = 'A report can have at most five images.'
    element.value = ''
    return
  }
  uploading.value = true
  error.value = ''
  try {
    const updated = [...props.images]
    for (const file of files) {
      if (!['image/png', 'image/jpeg', 'image/webp'].includes(file.type)) {
        throw new Error('Only PNG, JPEG, or WebP images are accepted.')
      }
      if (file.size > 5 * 1024 * 1024) {
        throw new Error('Each image must be 5 MiB or smaller.')
      }
      const form = new FormData()
      form.append('file', file)
      const { data } = await api.post<ReportImage>(
        `/api/v1/reports/${props.reportId}/images`,
        form,
        { headers: { 'Content-Type': 'multipart/form-data' } },
      )
      updated.push(data)
    }
    emit('updated', updated)
    toasts.push(`${files.length} image${files.length === 1 ? '' : 's'} uploaded.`, 'success')
  } catch (caught) {
    error.value = errorMessage(caught)
    toasts.push(error.value, 'error')
  } finally {
    uploading.value = false
    element.value = ''
  }
}

async function remove(imageId: number): Promise<void> {
  if (!window.confirm('Remove this image from the report?')) return
  deleting.value = imageId
  error.value = ''
  try {
    await api.delete(`/api/v1/reports/${props.reportId}/images/${imageId}`)
    emit('updated', props.images.filter((image) => image.imageId !== imageId))
    toasts.push('Image removed.', 'success')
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
    <div v-if="images.length" class="report-image-grid">
      <figure v-for="image in images" :key="image.imageId" class="report-image-tile">
        <img
          :src="ownerImageUrl(reportId, image.imageId)"
          :alt="image.altText || 'Uploaded item image'"
          loading="lazy"
        />
        <button
          v-if="editable"
          class="report-image-remove"
          type="button"
          :disabled="deleting === image.imageId"
          aria-label="Remove image"
          @click="remove(image.imageId)"
        >
          <Trash2 :size="15" aria-hidden="true" />
        </button>
      </figure>
    </div>
    <p v-else class="muted">No photos attached yet.</p>
    <input
      ref="input"
      class="sr-only"
      type="file"
      accept="image/png,image/jpeg,image/webp"
      multiple
      @change="upload"
    />
    <div v-if="editable" class="button-row">
      <button
        class="button button-secondary button-compact"
        type="button"
        :disabled="uploading || images.length >= 5"
        @click="input?.click()"
      >
        <ImagePlus :size="16" aria-hidden="true" />
        {{ uploading ? 'Uploading…' : 'Add photos' }}
      </button>
      <span class="muted image-hint">PNG, JPEG, or WebP · max 5 MiB · up to 5 images</span>
    </div>
    <p v-if="error" class="form-error">{{ error }}</p>
  </div>
</template>
