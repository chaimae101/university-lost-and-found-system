<script setup lang="ts">
import { CircleAlert } from '@lucide/vue'

defineProps<{ message: string }>()
</script>

<template>
  <div class="notice notice-error" role="alert">
    <CircleAlert :size="18" aria-hidden="true" />
    <span>{{ message }}</span>
  </div>
</template>
