import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import CustodyPanel from '../components/CustodyPanel.vue'
import { api } from '../lib/api'
import type { CustodyEvent, SafekeepingDetails } from '../types/api'

const arrangements = [
  {
    arrangementId: 1,
    code: 'FINDER_HELD',
    displayName: 'Finder-held (temporary)',
    instructions: 'The finder keeps the item temporarily.',
    requiresCustodian: true,
    reporterMayBeCustodian: true,
    requiresStorageLocation: false,
  },
  {
    arrangementId: 3,
    code: 'DESIGNATED_OFFICE',
    displayName: 'Designated office or authorized storage',
    instructions: 'The item is held at a configured office.',
    requiresCustodian: true,
    reporterMayBeCustodian: false,
    requiresStorageLocation: true,
  },
]

const storageLocations = [
  {
    storageLocationId: 42,
    code: 'PROPERTY',
    displayName: 'Campus property desk storage',
    campusLocationId: null,
  },
]

function event(overrides: Partial<CustodyEvent> = {}): CustodyEvent {
  return {
    custodyEventId: 1,
    eventType: 'REPORTED',
    arrangementCode: 'FINDER_HELD',
    arrangementName: 'Finder-held (temporary)',
    storageLocationId: null,
    storageLocationCode: null,
    storageLocationName: null,
    custodianUserId: 10,
    custodianDisplayName: 'Finder Name',
    recordedBy: 10,
    notes: 'Finder keeps the item temporarily.',
    occurredAt: '2026-12-20T09:00:00',
    recordedAt: '2026-12-20T09:00:00',
    arrangementId: 1,
    previousArrangementId: null,
    previousArrangementCode: null,
    previousArrangementName: null,
    previousStorageLocationId: null,
    previousStorageLocationCode: null,
    previousStorageLocationName: null,
    previousCustodianUserId: null,
    previousCustodianDisplayName: null,
    recordedByName: 'Finder Name',
    ...overrides,
  }
}

function details(overrides: Partial<SafekeepingDetails> = {}): SafekeepingDetails {
  const current = overrides.currentCustody ?? event()
  return {
    foundReportId: 55,
    reportTitle: 'Black umbrella',
    publicationStatus: 'PUBLISHED',
    foundItemStatus: 'AVAILABLE',
    currentCustody: current,
    custodyHistory: [current],
    availabilityHistory: [
      {
        historyId: 1,
        fromState: null,
        toState: 'AWAITING_STORAGE',
        changedBy: 10,
        reason: 'Found report submitted',
        changedAt: '2026-12-20T09:00:00',
      },
    ],
    activeClaimExists: false,
    ...overrides,
  }
}

function mountPanel(reportId = 55) {
  return mount(CustodyPanel, {
    props: { reportId },
    global: { plugins: [createPinia()] },
  })
}

afterEach(() => {
  vi.restoreAllMocks()
})

describe('CustodyPanel', () => {
  it('shows current custody, previous-to-new history and explains a reserved item', async () => {
    const current = event({
      custodyEventId: 2,
      eventType: 'DEPOSITED',
      arrangementCode: 'DESIGNATED_OFFICE',
      arrangementName: 'Designated office or authorized storage',
      storageLocationId: 42,
      storageLocationName: 'Campus property desk storage',
      custodianUserId: 7,
      custodianDisplayName: 'Staff Member',
      recordedBy: 7,
      recordedByName: 'Staff Member',
      arrangementId: 3,
      previousArrangementId: 1,
      previousArrangementCode: 'FINDER_HELD',
      previousArrangementName: 'Finder-held (temporary)',
      previousCustodianUserId: 10,
      previousCustodianDisplayName: 'Finder Name',
      notes: 'Moved from the finder to the campus office.',
      occurredAt: '2026-12-21T10:00:00',
    })
    const first = event()
    const data = details({
      foundItemStatus: 'RESERVED_FOR_COLLECTION',
      currentCustody: current,
      custodyHistory: [first, current],
      activeClaimExists: true,
    })
    vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/admin/found-reports/55/safekeeping') {
        return Promise.resolve({ data })
      }
      if (url === '/api/v1/categories' || url === '/api/v1/locations') {
        return Promise.resolve({ data: [] })
      }
      if (url === '/api/v1/storage-arrangements') return Promise.resolve({ data: arrangements })
      if (url === '/api/v1/storage-locations') return Promise.resolve({ data: storageLocations })
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    }) as never)

    const wrapper = mountPanel()
    await flushPromises()

    const text = wrapper.text()
    expect(text).toContain('Campus property desk storage')
    expect(text).toContain('Staff Member')
    expect(text).toContain('Recorded by Staff Member')
    expect(text).toContain('Finder-held (temporary)')
    expect(text).toContain('Previous: Finder-held (temporary)')
    expect(text).toContain('New: Designated office or authorized storage')
    expect(text).toContain('Moved from the finder to the campus office.')
    expect(text).toContain('Reserved for handover is set automatically when a claim is approved')
    expect(text).toContain('Availability is separate from physical custody')
    expect(wrapper.find('option[value="DEPOSITED"]').exists()).toBe(false)
    expect(wrapper.find('option[value="TRANSFERRED"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Update availability')
    wrapper.unmount()
  })

  it('explains why availability cannot be suspended while a claim is active', async () => {
    vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/admin/found-reports/55/safekeeping') {
        return Promise.resolve({ data: details({ activeClaimExists: true }) })
      }
      if (url === '/api/v1/categories' || url === '/api/v1/locations') {
        return Promise.resolve({ data: [] })
      }
      if (url === '/api/v1/storage-arrangements') return Promise.resolve({ data: arrangements })
      if (url === '/api/v1/storage-locations') return Promise.resolve({ data: storageLocations })
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    }) as never)

    const wrapper = mountPanel()
    await flushPromises()

    expect(wrapper.text()).toContain('This item has an active claim, so its availability cannot be suspended')
    expect(wrapper.text()).toContain('moving the item is still possible by recording a custody event')
    expect(wrapper.text()).not.toContain('Update availability')
    wrapper.unmount()
  })

  it('requires a deposit for an item awaiting storage and explains the automatic transition', async () => {
    const reported = event()
    const data = details({
      foundItemStatus: 'AWAITING_STORAGE',
      currentCustody: reported,
      custodyHistory: [reported],
      activeClaimExists: false,
    })
    vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/admin/found-reports/55/safekeeping') {
        return Promise.resolve({ data })
      }
      if (url === '/api/v1/categories' || url === '/api/v1/locations') {
        return Promise.resolve({ data: [] })
      }
      if (url === '/api/v1/storage-arrangements') return Promise.resolve({ data: arrangements })
      if (url === '/api/v1/storage-locations') return Promise.resolve({ data: storageLocations })
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    }) as never)

    const wrapper = mountPanel()
    await flushPromises()

    const options = wrapper.findAll('select').at(0)?.findAll('option') ?? []
    expect(options.map((option) => option.attributes('value'))).toEqual(['DEPOSITED'])
    expect(wrapper.text()).toContain('the item becomes Available automatically')
    expect(wrapper.text()).toContain('marks it as Available automatically')
    wrapper.unmount()
  })

  it('records a transfer event with the new location and emits updated details', async () => {
    const initial = details({ activeClaimExists: true })
    const moved = event({
      custodyEventId: 2,
      eventType: 'TRANSFERRED',
      arrangementCode: 'DESIGNATED_OFFICE',
      arrangementName: 'Designated office or authorized storage',
      storageLocationId: 42,
      storageLocationName: 'Campus property desk storage',
      custodianUserId: 7,
      custodianDisplayName: 'Staff Member',
      recordedBy: 7,
      recordedByName: 'Staff Member',
      arrangementId: 3,
      previousArrangementId: 1,
      previousArrangementName: 'Finder-held (temporary)',
      previousCustodianUserId: 10,
      previousCustodianDisplayName: 'Finder Name',
      notes: 'Moved to the office.',
      occurredAt: '2026-12-21T11:00:00',
    })
    const updated = details({
      currentCustody: moved,
      custodyHistory: [initial.currentCustody as CustodyEvent, moved],
      activeClaimExists: true,
    })
    const getSpy = vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/admin/found-reports/55/safekeeping') {
        return Promise.resolve({ data: getSpy.mock.calls.filter(([u]) => u === url).length > 1 ? updated : initial })
      }
      if (url === '/api/v1/categories' || url === '/api/v1/locations') {
        return Promise.resolve({ data: [] })
      }
      if (url === '/api/v1/storage-arrangements') return Promise.resolve({ data: arrangements })
      if (url === '/api/v1/storage-locations') return Promise.resolve({ data: storageLocations })
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    }) as never)
    const postSpy = vi.spyOn(api, 'post').mockResolvedValue({ data: updated } as never)

    const wrapper = mountPanel()
    await flushPromises()

    const selects = wrapper.findAll('select')
    await selects[0].setValue('TRANSFERRED')
    await selects[1].setValue('DESIGNATED_OFFICE')
    await selects[2].setValue('42')
    const custodianInput = wrapper.find('input[type="number"]')
    await custodianInput.setValue('7')
    await wrapper.find('textarea').setValue('Moved to the office.')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(postSpy).toHaveBeenCalledTimes(1)
    const [url, payload] = postSpy.mock.calls[0] as [string, Record<string, unknown>]
    expect(url).toBe('/api/v1/admin/found-reports/55/safekeeping/events')
    expect(payload).toMatchObject({
      eventType: 'TRANSFERRED',
      arrangementCode: 'DESIGNATED_OFFICE',
      storageLocationId: 42,
      custodianUserId: 7,
      notes: 'Moved to the office.',
    })
    expect(typeof payload.occurredAt).toBe('string')
    expect(JSON.stringify(wrapper.emitted('updated')?.at(-1)?.[0])).toContain('Campus property desk storage')
    expect(wrapper.text()).toContain('Moved to the office.')
    wrapper.unmount()
  })
})
