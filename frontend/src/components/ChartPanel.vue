<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import Chart from 'chart.js/auto'
import type { ChartData, ChartOptions, ChartType } from 'chart.js'

const props = withDefaults(
  defineProps<{
    type: ChartType
    data: ChartData
    options?: ChartOptions
    label: string
    emptyMessage?: string
  }>(),
  { emptyMessage: 'No data to display yet.' },
)

const canvas = ref<HTMLCanvasElement | null>(null)
let chart: Chart | null = null

const rows = computed(() => {
  const labels = props.data.labels ?? []
  const datasets = props.data.datasets ?? []
  return labels.map((label, index) => ({
    label: label == null ? '' : String(label),
    values: datasets.map((dataset) => {
      const value = (dataset.data as Array<unknown>)[index]
      return value == null ? '0' : String(value)
    }),
  }))
})

const datasetLabels = computed(() =>
  (props.data.datasets ?? []).map((dataset) => dataset.label ?? 'Value'),
)

// Charts with no labels or only zero/null values show a readable empty state
// instead of an empty grid.
const hasData = computed(() => {
  const datasets = props.data.datasets ?? []
  if (!rows.value.length || !datasets.length) return false
  return datasets.some((dataset) =>
    (dataset.data as Array<unknown>).some((value) => {
      if (value == null) return false
      if (typeof value === 'number') return value !== 0
      if (typeof value === 'object') return true
      return String(value) !== ''
    }),
  )
})

function render(): void {
  chart?.destroy()
  chart = null
  if (!canvas.value || !hasData.value) return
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

watch(() => props.data, render, { deep: true, flush: 'post' })
watch(() => props.type, render, { flush: 'post' })
watch(hasData, render, { flush: 'post' })

onMounted(render)
onBeforeUnmount(() => chart?.destroy())
</script>

<template>
  <div class="chart-panel-body">
    <p v-if="!hasData" class="chart-empty">{{ emptyMessage }}</p>
    <template v-else>
      <div class="chart-canvas" role="img" :aria-label="label">
        <canvas ref="canvas" />
      </div>
      <details class="chart-data">
        <summary>View data table</summary>
        <div class="chart-data-scroll">
          <table class="chart-data-table">
            <thead>
              <tr>
                <th scope="col">Label</th>
                <th v-for="name in datasetLabels" :key="name" scope="col">{{ name }}</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="row in rows" :key="row.label">
                <th scope="row">{{ row.label }}</th>
                <td v-for="(value, index) in row.values" :key="index">{{ value }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </details>
    </template>
  </div>
</template>
