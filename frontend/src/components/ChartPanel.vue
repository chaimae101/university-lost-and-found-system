<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Chart from 'chart.js/auto'
import type { ChartData, ChartOptions, ChartType } from 'chart.js'

const props = defineProps<{
  type: ChartType
  data: ChartData
  options?: ChartOptions<any>
  label: string
}>()

const canvas = ref<HTMLCanvasElement | null>(null)
let chart: Chart | null = null

function render(): void {
  if (!canvas.value) return
  chart?.destroy()
  chart = new Chart(canvas.value, {
    type: props.type,
    data: props.data,
    options: {
      responsive: true,
      maintainAspectRatio: false,
      ...props.options,
    },
  })
}

watch(() => props.data, render, { deep: true })
watch(() => props.type, render)

onMounted(render)
onBeforeUnmount(() => chart?.destroy())
</script>

<template>
  <div class="chart-canvas" role="img" :aria-label="label">
    <canvas ref="canvas" />
  </div>
</template>
