<script setup lang="ts">
import { CircleCheck, CircleAlert, Info, X } from '@lucide/vue'
import { useToastStore } from '../stores/toast'

const toasts = useToastStore()
</script>

<template>
  <div class="toast-host" aria-live="polite" aria-atomic="false">
    <TransitionGroup name="toast">
      <div
        v-for="toast in toasts.messages"
        :key="toast.id"
        class="toast"
        :class="`toast-${toast.tone}`"
        role="status"
      >
        <CircleCheck v-if="toast.tone === 'success'" :size="18" aria-hidden="true" />
        <CircleAlert v-else-if="toast.tone === 'error'" :size="18" aria-hidden="true" />
        <Info v-else :size="18" aria-hidden="true" />
        <span>{{ toast.message }}</span>
        <button type="button" aria-label="Dismiss message" @click="toasts.dismiss(toast.id)">
          <X :size="15" aria-hidden="true" />
        </button>
      </div>
    </TransitionGroup>
  </div>
</template>
