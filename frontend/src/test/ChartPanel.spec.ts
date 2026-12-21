import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ChartPanel from '../components/ChartPanel.vue'

const { chartCtor, destroyMock } = vi.hoisted(() => {
  const destroyMock = vi.fn()
  const chartCtor = vi.fn(function () {
    return { destroy: destroyMock }
  })
  return { chartCtor, destroyMock }
})

vi.mock('chart.js/auto', () => ({ default: chartCtor }))

const populated = {
  labels: ['Lost', 'Found'],
  datasets: [{ label: 'Reports', data: [3, 5] }],
}

const emptyValues = {
  labels: ['Lost', 'Found'],
  datasets: [{ label: 'Reports', data: [0, 0] }],
}

describe('ChartPanel', () => {
  beforeEach(() => {
    chartCtor.mockClear()
    destroyMock.mockClear()
  })

  it('renders an empty state instead of an empty canvas when there are no values', async () => {
    const wrapper = mount(ChartPanel, {
      props: { type: 'bar', data: emptyValues, label: 'Reports by category' },
    })
    await flushPromises()
    expect(wrapper.find('canvas').exists()).toBe(false)
    expect(wrapper.find('.chart-empty').text()).toBe('No data to display yet.')
    expect(chartCtor).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('shows a custom empty message', async () => {
    const wrapper = mount(ChartPanel, {
      props: {
        type: 'bar',
        data: { labels: [], datasets: [] },
        label: 'Activity',
        emptyMessage: 'No activity in this period.',
      },
    })
    await flushPromises()
    expect(wrapper.find('.chart-empty').text()).toBe('No activity in this period.')
    wrapper.unmount()
  })

  it('renders the chart plus a readable data table when values exist', async () => {
    const wrapper = mount(ChartPanel, {
      props: { type: 'bar', data: populated, label: 'Reports by category' },
    })
    await flushPromises()

    expect(chartCtor).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[role="img"]').attributes('aria-label')).toBe('Reports by category')
    expect(wrapper.find('canvas').exists()).toBe(true)

    const details = wrapper.find('details.chart-data')
    expect(details.exists()).toBe(true)
    expect(details.find('summary').text()).toBe('View data table')
    const rows = wrapper.findAll('tbody tr')
    expect(rows).toHaveLength(2)
    expect(rows[0].text()).toContain('Lost')
    expect(rows[0].text()).toContain('3')
    expect(rows[1].text()).toContain('Found')
    expect(rows[1].text()).toContain('5')
    wrapper.unmount()
  })

  it('destroys the chart and shows the empty state when all values become zero', async () => {
    const wrapper = mount(ChartPanel, {
      props: { type: 'bar', data: populated, label: 'Reports by category' },
    })
    await flushPromises()
    expect(chartCtor).toHaveBeenCalledTimes(1)

    await wrapper.setProps({ data: emptyValues })
    await flushPromises()

    expect(destroyMock).toHaveBeenCalled()
    expect(wrapper.find('.chart-empty').exists()).toBe(true)
    expect(wrapper.find('canvas').exists()).toBe(false)
    wrapper.unmount()
  })
})
