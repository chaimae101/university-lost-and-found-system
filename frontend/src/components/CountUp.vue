<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'

const props = defineProps<{
  value: number
  suffix?: string
  duration?: number
}>()

const display = ref(0)
const root = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | undefined
let frame = 0

const reducedMotion = () =>
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches

function animate(): void {
  cancelAnimationFrame(frame)
  if (reducedMotion()) {
    display.value = props.value
    return
  }
  const start = performance.now()
  const from = display.value
  const duration = props.duration ?? 900
  const tick = (now: number) => {
    const progress = Math.min(1, (now - start) / duration)
    const eased = 1 - Math.pow(1 - progress, 3)
    display.value = Math.round(from + (props.value - from) * eased)
    if (progress < 1) frame = requestAnimationFrame(tick)
  }
  frame = requestAnimationFrame(tick)
}

onMounted(() => {
  if (!root.value) return
  if (reducedMotion() || !('IntersectionObserver' in window)) {
    display.value = props.value
    return
  }
  observer = new IntersectionObserver(
    (entries) => {
      if (entries.some((entry) => entry.isIntersecting)) {
        animate()
        observer?.disconnect()
      }
    },
    { threshold: 0.35 },
  )
  observer.observe(root.value)
  window.setTimeout(() => {
    if (display.value === 0 && props.value > 0) animate()
  }, 2200)
})

watch(() => props.value, animate, { immediate: true })

defineExpose({ display })
</script>

<template>
  <span ref="root" class="count-up">
    {{ display }}<span v-if="suffix" class="count-up-suffix">{{ suffix }}</span>
  </span>
</template>
