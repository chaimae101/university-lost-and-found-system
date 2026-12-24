import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import ItemDetailView from '../views/ItemDetailView.vue'
import { api } from '../lib/api'
import { useAuthStore } from '../stores/auth'
import type { AuthUser, ClaimDeclarationTemplate, PublicItem } from '../types/api'

vi.mock('vue-router', () => ({
  useRoute: () => ({ params: { id: '5' }, fullPath: '/items/5' }),
}))

const item: PublicItem = {
  reportId: 5,
  reportKind: 'FOUND',
  categoryCode: 'ELECTRONICS',
  categoryName: 'Electronics',
  title: 'Black wireless headphones',
  publicDescription: 'Black over-ear headphones found in the library.',
  occurredAt: '2026-12-15T12:00:00',
  eventLocationDescription: 'Main Library',
  eventLocationUnknown: false,
  publicationStatus: 'PUBLISHED',
  foundItemStatus: 'AVAILABLE',
  recoveryStatus: null,
  valuable: false,
  images: [],
  imageOrigin: 'NONE',
}

const declaration: ClaimDeclarationTemplate = {
  version: '2026-12-v1',
  title: 'Claimant declaration',
  paragraphs: [
    'I declare that the item described in this found-item report belongs to me.',
    'I understand that I am responsible for the accuracy of the ownership details.',
  ],
  text: 'I declare that the item described in this found-item report belongs to me.\n\nI understand that I am responsible for the accuracy of the ownership details.',
}

const user: AuthUser = {
  userId: 21,
  email: 'chaima@example.test',
  displayName: 'Chaima Abouhas',
  universityId: null,
  affiliationType: 'STUDENT',
  department: null,
  affiliationStatus: 'UNVERIFIED',
  verificationNote: null,
  verifiedBy: null,
  verifiedAt: null,
  accountStatus: 'ACTIVE',
  roles: ['USER'],
}

function mockGets() {
  return vi.spyOn(api, 'get').mockImplementation(((url: string) => {
    if (url === '/api/v1/items/5') return Promise.resolve({ data: item })
    if (url === '/api/v1/claims/declaration') return Promise.resolve({ data: declaration })
    return Promise.reject(new Error(`Unexpected GET ${url}`))
  }) as never)
}

function mountView() {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore()
  auth.user = { ...user }
  return mount(ItemDetailView, {
    global: {
      plugins: [pinia],
      stubs: { RouterLink: { template: '<a><slot /></a>' } },
    },
  })
}

afterEach(() => {
  vi.restoreAllMocks()
})

describe('ItemDetailView claim declaration', () => {
  it('shows the declaration and blocks a claim until it is accepted and signed', async () => {
    mockGets()
    const postSpy = vi.spyOn(api, 'post')
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.text()).toContain('Claimant declaration')
    expect(wrapper.text()).toContain('I declare that the item described in this found-item report belongs to me.')
    const textarea = wrapper.findAll('textarea').at(-1)
    await textarea?.setValue('The headphones have a small scratch on the left ear cup.')

    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(postSpy).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Accept the claimant declaration before submitting your claim.')

    await wrapper.find('.declaration-check input').setValue(true)
    const signatureInput = wrapper.findAll('input[type="text"]').at(-1)
    await signatureInput?.setValue('Someone Else')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(postSpy).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('Type your full name exactly as it appears on your account')

    await signatureInput?.setValue('  chaima   abouhas ')
    vi.spyOn(api, 'post').mockResolvedValueOnce({
      data: {
        claimId: 9,
        foundReportId: 5,
        reportTitle: item.title,
        claimantId: 21,
        claimantDisplayName: 'Chaima Abouhas',
        status: 'PENDING',
        privateSubmission: 'The headphones have a small scratch on the left ear cup.',
        createdAt: '2026-12-22T10:00:00',
        updatedAt: '2026-12-22T10:00:00',
        statusHistory: [],
        claimantResponses: [],
        evidence: [],
        declaration: null,
      },
    } as never)
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    const [url, payload] = vi.mocked(api.post).mock.calls.at(-1) as [string, Record<string, unknown>]
    expect(url).toBe('/api/v1/claims')
    expect(payload).toMatchObject({
      foundReportId: 5,
      declarationAccepted: true,
      typedSignature: 'chaima abouhas',
    })
    expect(wrapper.text()).toContain('Claim #9')
    wrapper.unmount()
  })

  it('shows a clean returned-item caption instead of claiming no photo existed', async () => {
    vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/items/5') {
        return Promise.resolve({
          data: {
            ...item,
            foundItemStatus: 'RETURNED',
            images: [],
            imageOrigin: 'DEFAULT',
            defaultImageKey: 'wallet',
          },
        })
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    }) as never)
    const pinia = createPinia()
    setActivePinia(pinia)
    const wrapper = mount(ItemDetailView, {
      global: {
        plugins: [pinia],
        stubs: { RouterLink: { template: '<a><slot /></a>' } },
      },
    })
    await flushPromises()
    expect(wrapper.text()).toContain('This item has been returned. Its original photo is no longer shown publicly.')
    expect(wrapper.text()).not.toContain('No photo was uploaded.')
    wrapper.unmount()
  })

  it('shows an unknown location clearly on the public report', async () => {
    vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/items/5') {
        return Promise.resolve({
          data: {
            ...item,
            eventLocationDescription: null,
            eventLocationUnknown: true,
          },
        })
      }
      return Promise.reject(new Error(`Unexpected GET ${url}`))
    }) as never)
    const pinia = createPinia()
    setActivePinia(pinia)
    const {} = useAuthStore()
    const wrapper = mount(ItemDetailView, {
      global: {
        plugins: [pinia],
        stubs: { RouterLink: { template: '<a><slot /></a>' } },
      },
    })
    await flushPromises()
    expect(wrapper.text()).toContain('Location not known')
    wrapper.unmount()
  })
})
