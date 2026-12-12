<script setup lang="ts">
import { computed } from 'vue'
import { humanize } from '../lib/format'

const props = defineProps<{
  status: string | null | undefined
  subtle?: boolean
}>()

const tone = computed(() => {
  const status = (props.status ?? '').toUpperCase()
  if (
    [
      'PUBLISHED',
      'APPROVED',
      'CONFIRMED',
      'COMPLETED',
      'STRONG',
      'AVAILABLE',
      'ACTIVE',
      'VERIFIED',
      'RETURNED',
      'RECOVERED',
    ].includes(status)
  ) {
    return 'positive'
  }
  if (
    ['REJECTED', 'CANCELLED', 'DISMISSED', 'EXPIRED', 'ARCHIVED', 'REVOKED', 'SUSPENDED', 'CLOSED'].includes(
      status,
    )
  ) {
    return 'negative'
  }
  if (status === 'POTENTIAL') return 'neutral'
  return 'pending'
})
</script>

<template>
  <span v-if="status" class="status-badge" :class="[`status-${tone}`, { subtle }]">
    <span class="status-dot" aria-hidden="true" />
    {{ humanize(status) }}
  </span>
</template>
