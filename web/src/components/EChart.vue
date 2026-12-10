<template>
  <div ref="el" class="echart" :style="{ height }"></div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import * as echarts from 'echarts/core'
import { BarChart, CustomChart, HeatmapChart, LineChart, PieChart } from 'echarts/charts'
import {
  AriaComponent,
  CalendarComponent,
  GridComponent,
  TooltipComponent,
  VisualMapComponent,
} from 'echarts/components'
import { SVGRenderer } from 'echarts/renderers'
import type { ECharts, EChartsOption } from 'echarts'

echarts.use([
  BarChart,
  CustomChart,
  HeatmapChart,
  LineChart,
  PieChart,
  AriaComponent,
  CalendarComponent,
  GridComponent,
  TooltipComponent,
  VisualMapComponent,
  SVGRenderer,
])

type HoverParams = { name?: string; dataIndex?: number }

const props = withDefaults(defineProps<{ option: EChartsOption; height?: string }>(), {
  height: '230px',
})

const emit = defineEmits<{
  (e: 'chart-mouseover', params: HoverParams): void
  (e: 'chart-mouseout', params: HoverParams): void
}>()

const el = ref<HTMLDivElement | null>(null)
const chart = shallowRef<ECharts | null>(null)
let observer: ResizeObserver | null = null

onMounted(() => {
  if (!el.value) return
  chart.value = echarts.init(el.value, null, { renderer: 'svg' })
  chart.value.setOption(props.option)
  chart.value.on('mouseover', (params) => emit('chart-mouseover', params as HoverParams))
  chart.value.on('mouseout', (params) => emit('chart-mouseout', params as HoverParams))
  observer = new ResizeObserver(() => chart.value?.resize())
  observer.observe(el.value)
})

watch(
  () => props.option,
  (option) => chart.value?.setOption(option),
  { deep: true },
)

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
  chart.value?.dispose()
  chart.value = null
})
</script>

<style scoped>
.echart {
  width: 100%;
}
</style>