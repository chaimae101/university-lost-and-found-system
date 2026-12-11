<script setup lang="ts">
import { Search } from '@lucide/vue'

defineProps<{
  title: string
  message: string
}>()
</script>

<template>
  <div class="state-block state-empty">
    <span class="state-icon" aria-hidden="true"><Search :size="26" /></span>
    <h3>{{ title }}</h3>
    <p>{{ message }}</p>
    <slot />
  </div>
</template>
