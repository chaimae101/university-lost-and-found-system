import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import AdminModerationView from '../views/AdminModerationView.vue'
import { api } from '../lib/api'
import type { Page, PublicItem, ReportReviewContext } from '../types/api'

const notice: PublicItem = {
  reportId: 12,
  reportKind: 'FOUND',
  categoryCode: 'BAGS',
  categoryName: 'Bags',
  title: 'Black leather wallet',
  publicDescription: 'Black leather wallet found in the canteen.',
  occurredAt: '2026-12-20T10:00:00',
  eventLocationDescription: null,
  eventLocationUnknown: true,
  publicationStatus: 'SUBMITTED',
  foundItemStatus: 'AWAITING_STORAGE',
  recoveryStatus: null,
  valuable: false,
  images: [
    {
      imageId: 5,
      mediaType: 'image/png',
      sizeBytes: 512,
      altText: 'Wallet photo',
      uploadedAt: '2026-12-20T10:05:00',
      imageOrigin: 'USER_UPLOAD',
    },
  ],
  imageOrigin: 'USER_UPLOAD',
}

const queue: Page<PublicItem> = {
  content: [notice],
  page: 0,
  size: 12,
  totalItems: 1,
  totalPages: 1,
}

function context(overrides: Partial<ReportReviewContext> = {}): ReportReviewContext {
  return {
    report: {
      reportId: 12,
      reportKind: 'FOUND',
      categoryId: 3,
      categoryCode: 'BAGS',
      title: notice.title,
      publicDescription: notice.publicDescription,
      occurredAt: notice.occurredAt,
      eventLocationId: null,
      eventLocationDescription: null,
      eventLocationUnknown: true,
      publicationStatus: 'SUBMITTED',
      privateIdentifiers: 'Small ink mark inside the pocket.',
      recoveryStatus: null,
      foundItemStatus: 'AWAITING_STORAGE',
      storageArrangementCode: 'DESIGNATED_OFFICE',
      storageLocationId: null,
      valuable: false,
      images: notice.images,
      imageOrigin: 'USER_UPLOAD',
      defaultImageKey: null,
    },
    reporter: {
      userId: 7,
      displayName: 'Reporter Name',
      email: 'reporter@example.test',
      universityId: 'S-1',
      affiliationType: 'STUDENT',
      department: 'Business',
      affiliationStatus: 'PENDING',
      accountStatus: 'ACTIVE',
      roles: ['USER'],
    },
    categoryName: 'Bags',
    locationName: null,
    statusHistory: [
      {
        historyId: 1,
        fromStatus: null,
        toStatus: 'SUBMITTED',
        changedBy: 7,
        changedByName: 'Reporter Name',
        reason: 'Report submitted',
        changedAt: '2026-12-20T10:00:00',
      },
    ],
    safekeeping: {
      foundReportId: 12,
      reportTitle: notice.title,
      publicationStatus: 'SUBMITTED',
      foundItemStatus: 'AWAITING_STORAGE',
      currentCustody: null,
      custodyHistory: [],
      availabilityHistory: [],
      activeClaimExists: false,
    },
    claims: [],
    matches: [],
    publishAllowed: false,
    publishChecks: [
      {
        code: 'LOCATION',
        label: 'Location',
        severity: 'BLOCKER',
        passed: true,
        message: 'The location is marked as unknown. Location will not add to match scores.',
      },
      {
        code: 'FOUND_STORAGE_DETAILS',
        label: 'Storage location and custodian',
        severity: 'BLOCKER',
        passed: false,
        message: 'Complete the required storage location or custodian for the current safekeeping arrangement.',
      },
    ],
    blockers: [
      'Complete the required storage location or custodian for the current safekeeping arrangement.',
    ],
    warnings: [],
    ...overrides,
  }
}

function mockApi(reviewContext: ReportReviewContext) {
  return vi.spyOn(api, 'get').mockImplementation(((url: string) => {
    if (url === '/api/v1/admin/reports') return Promise.resolve({ data: queue })
    if (url === '/api/v1/admin/reports/12/review-context') {
      return Promise.resolve({ data: reviewContext })
    }
    return Promise.reject(new Error(`Unexpected GET ${url}`))
  }) as never)
}

function mountView() {
  return mount(AdminModerationView, {
    global: {
      plugins: [createPinia()],
      stubs: {
        AdminTabs: true,
        CustodyPanel: true,
        RouterLink: { template: '<a><slot /></a>' },
      },
    },
  })
}

async function openReview(wrapper: ReturnType<typeof mountView>): Promise<void> {
  const button = wrapper.findAll('button').find((candidate) => candidate.text().includes('Review report'))
  if (!button) throw new Error('Review report button was not rendered')
  await button.trigger('click')
  await flushPromises()
}

afterEach(() => {
  vi.restoreAllMocks()
})

describe('AdminModerationView publishing review', () => {
  it('shows the actual uploaded photo, full context and blocks publishing until issues are fixed', async () => {
    mockApi(context())
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('Location not known')
    await openReview(wrapper)

    const image = wrapper.find('.detail-drawer .review-photo-grid img')
    expect(image.exists()).toBe(true)
    expect(image.attributes('src')).toBe('/api/v1/reports/12/images/5')
    expect(wrapper.text()).toContain('Reporter Name')
    expect(wrapper.text()).toContain('reporter@example.test')
    expect(wrapper.text()).toContain('The location is marked as unknown')
    expect(wrapper.text()).toContain('Complete the required storage location or custodian')
    expect(wrapper.text()).toContain('This report cannot be published until these issues are fixed')

    const publishOption = wrapper.find('.detail-drawer option[value="PUBLISHED"]')
    expect(publishOption.exists()).toBe(true)
    expect((publishOption.element as HTMLOptionElement).disabled).toBe(true)
    const save = wrapper.find('form button[type="submit"]')
    expect(save.attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })

  it('publishes a complete report and refreshes the queue', async () => {
    mockApi(
      context({
        publishAllowed: true,
        publishChecks: [
          {
            code: 'TITLE',
            label: 'Item name',
            severity: 'BLOCKER',
            passed: true,
            message: 'Item name is provided.',
          },
        ],
        blockers: [],
      }),
    )
    const patchSpy = vi.spyOn(api, 'patch').mockResolvedValue({ data: undefined } as never)
    const wrapper = mountView()
    await flushPromises()
    await openReview(wrapper)

    const publishOption = wrapper.find('.detail-drawer option[value="PUBLISHED"]')
    expect((publishOption.element as HTMLOptionElement).disabled).toBe(false)
    await wrapper.find('textarea').setValue('Photos and details checked.')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(patchSpy).toHaveBeenCalledWith('/api/v1/admin/reports/12/moderation', {
      status: 'PUBLISHED',
      reason: 'Photos and details checked.',
    })
    expect(wrapper.find('.detail-drawer').exists()).toBe(false)
    wrapper.unmount()
  })
})
