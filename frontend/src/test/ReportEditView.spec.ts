import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

const nodeEnv = (globalThis as unknown as { process: { env: Record<string, string | undefined> } }).process.env
import { ApiError, api } from '../lib/api'
import { useToastStore } from '../stores/toast'
import ReportEditView from '../views/ReportEditView.vue'
import type { OwnedReport } from '../types/api'

const { routeState } = vi.hoisted(() => ({
  routeState: { params: { id: '55' } },
}))

vi.mock('vue-router', () => ({
  useRoute: () => routeState,
  useRouter: () => ({ push: vi.fn() }),
}))

vi.mock('../stores/reference', () => ({
  useReferenceStore: () => ({
    categories: [{ categoryId: 1, code: 'ELECTRONICS', displayName: 'Electronics' }],
    locations: [],
    storageLocations: [
      { storageLocationId: 4, code: 'LIB', displayName: 'Library cabinet', campusLocationId: 1 },
    ],
    arrangements: [
      {
        arrangementId: 1,
        code: 'DESIGNATED_OFFICE',
        displayName: 'Designated office',
        instructions: 'Hand the item to the designated office.',
        requiresCustodian: true,
        reporterMayBeCustodian: false,
        requiresStorageLocation: true,
      },
    ],
    arrangement: (code: string) =>
      code === 'DESIGNATED_OFFICE'
        ? {
            arrangementId: 1,
            code: 'DESIGNATED_OFFICE',
            displayName: 'Designated office',
            instructions: 'Hand the item to the designated office.',
            requiresCustodian: true,
            reporterMayBeCustodian: false,
            requiresStorageLocation: true,
          }
        : undefined,
    load: vi.fn().mockResolvedValue(undefined),
  }),
}))

const report: OwnedReport = {
  reportId: 55,
  reportKind: 'LOST',
  categoryId: 1,
  categoryCode: 'ELECTRONICS',
  title: 'Black wireless headphones',
  publicDescription: 'Left on a table in the main library.',
  occurredAt: '2026-12-15T12:34:56.113372',
  eventLocationId: null,
  eventLocationDescription: 'Main Library',
  publicationStatus: 'PUBLISHED',
  privateIdentifiers: null,
  recoveryStatus: null,
  foundItemStatus: null,
  storageArrangementCode: null,
  storageLocationId: null,
  valuable: false,
  images: [],
}

const originalTz = nodeEnv.TZ

function mountView(pinia = createPinia()) {
  return mount(ReportEditView, {
    global: {
      plugins: [pinia],
      stubs: {
        RouterLink: { template: '<a><slot /></a>' },
        ReportImageManager: true,
      },
    },
  })
}

describe('ReportEditView date/time handling', () => {
  beforeEach(() => {
    nodeEnv.TZ = 'Europe/Moscow' // UTC+3 in December
  })

  afterEach(() => {
    nodeEnv.TZ = originalTz
  })

  it('shows browser-local time and preserves the exact original UTC instant when unchanged', async () => {
    const getSpy = vi
      .spyOn(api, 'get')
      .mockResolvedValue({ data: report } as never)
    const putSpy = vi
      .spyOn(api, 'put')
      .mockResolvedValue({ data: report } as never)

    const wrapper = mountView()
    await flushPromises()

    const dateInput = wrapper.find('input[type="datetime-local"]')
    expect((dateInput.element as HTMLInputElement).value).toBe('2026-12-15T15:34:56')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(getSpy).toHaveBeenCalledWith('/api/v1/reports/55')
    expect(putSpy).toHaveBeenCalledTimes(1)
    const payload = putSpy.mock.calls[0][1] as Record<string, unknown>
    expect(payload.occurredAt).toBe('2026-12-15T12:34:56.113372')
    expect(payload.title).toBe('Black wireless headphones')
    wrapper.unmount()
  })

  it('converts an edited local time back to UTC', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: report } as never)
    const putSpy = vi
      .spyOn(api, 'put')
      .mockResolvedValue({ data: report } as never)

    const wrapper = mountView()
    await flushPromises()

    await wrapper.find('input[type="datetime-local"]').setValue('2026-12-15T16:00')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    const payload = putSpy.mock.calls[0][1] as Record<string, unknown>
    expect(payload.occurredAt).toBe('2026-12-15T13:00:00')
    wrapper.unmount()
  })

  it('warns that editing a published report sends it back to moderation', async () => {
    const pinia = createPinia()
    vi.spyOn(api, 'get').mockResolvedValue({ data: report } as never)
    vi.spyOn(api, 'put').mockResolvedValue({
      data: { ...report, publicationStatus: 'IN_REVIEW' },
    } as never)

    const wrapper = mountView(pinia)
    await flushPromises()

    expect(wrapper.text()).toContain('Changing its public details or photos sends it back to moderation')
    const manager = wrapper.findComponent({ name: 'ReportImageManager' })
    expect(manager.props('publicationStatus')).toBe('PUBLISHED')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    const toasts = useToastStore(pinia).messages.map((toast) => toast.message)
    expect(toasts).toContain('Report updated and sent back to moderation for review.')
    expect(wrapper.text()).not.toContain('This report is published.')
    wrapper.unmount()
  })

  it('prefills the current storage location when editing a found report', async () => {
    const foundReport: OwnedReport = {
      ...report,
      reportKind: 'FOUND',
      recoveryStatus: null,
      foundItemStatus: 'AWAITING_STORAGE',
      storageArrangementCode: 'DESIGNATED_OFFICE',
      storageLocationId: 4,
    }
    vi.spyOn(api, 'get').mockResolvedValue({ data: foundReport } as never)
    const putSpy = vi.spyOn(api, 'put').mockResolvedValue({ data: foundReport } as never)

    const wrapper = mountView()
    await flushPromises()

    const storageSelect = wrapper
      .findAll('label')
      .find((label) => label.text().includes('Storage location'))
      ?.find('select')
    expect(storageSelect).toBeTruthy()
    expect((storageSelect!.element as HTMLSelectElement).value).toBe('4')

    await wrapper.find('form').trigger('submit')
    await flushPromises()

    const payload = putSpy.mock.calls[0][1] as Record<string, unknown>
    expect(payload.storageArrangementCode).toBe('DESIGNATED_OFFICE')
    expect(payload.storageLocationId).toBe(4)
    wrapper.unmount()
  })

  it('shows a visible error state when the report cannot be loaded', async () => {
    vi.spyOn(api, 'get').mockRejectedValue(
      new ApiError(404, 'NOT_FOUND', 'Report not found.'),
    )

    const wrapper = mountView()
    await flushPromises()

    const alert = wrapper.find('[role="alert"]')
    expect(alert.exists()).toBe(true)
    expect(alert.text()).toContain('Report not found.')
    wrapper.unmount()
  })
})
