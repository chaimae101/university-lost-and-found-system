<script setup lang="ts">
import { ChevronLeft, ChevronRight } from '@lucide/vue'

defineProps<{
  page: number
  totalPages: number
  totalItems: number
}>()

const emit = defineEmits<{ (event: 'change', page: number): void }>()
</script>

<template>
  <nav v-if="totalPages > 1" class="pagination" aria-label="Pagination">
    <button
      class="button button-ghost button-compact"
      type="button"
      :disabled="page <= 0"
      @click="emit('change', page - 1)"
    >
      <ChevronLeft :size="16" aria-hidden="true" />
      Previous
    </button>
    <span class="pagination-summary">
      Page {{ page + 1 }} of {{ totalPages }}
      <span class="pagination-total">· {{ totalItems }} records</span>
    </span>
    <button
      class="button button-ghost button-compact"
      type="button"
      :disabled="page + 1 >= totalPages"
      @click="emit('change', page + 1)"
    >
      Next
      <ChevronRight :size="16" aria-hidden="true" />
    </button>
  </nav>
</template>
