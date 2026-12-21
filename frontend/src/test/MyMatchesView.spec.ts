import { nextTick } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError, api } from '../lib/api'
import MyMatchesView from '../views/MyMatchesView.vue'
import type { MatchFactor, Page, UserMatch } from '../types/api'

const { routeState, replaceMock } = vi.hoisted(() => ({
  routeState: { query: {} as Record<string, unknown> },
  replaceMock: vi.fn(),
}))

vi.mock('vue-router', () => ({
  useRoute: () => routeState,
  useRouter: () => ({ replace: replaceMock }),
}))

const factors: MatchFactor[] = [
  {
    factorCode: 'CATEGORY',
    displayName: 'Category',
    contributionPoints: 15,
    explanationCode: 'SAME_CATEGORY',
    explanation: 'Both reports use the same category.',
  },
  {
    factorCode: 'CHARACTERISTICS',
    displayName: 'Characteristics',
    contributionPoints: 10,
    explanationCode: 'SHARED_TRAIT',
    explanation: 'Color and material descriptions overlap.',
  },
  {
    factorCode: 'DATE',
    displayName: 'Date',
    contributionPoints: 5,
    explanationCode: 'CLOSE_DATE',
    explanation: 'The dates are close together.',
  },
  {
    factorCode: 'IMAGE',
    displayName: 'Photo similarity',
    contributionPoints: 30,
    explanationCode: 'VISUAL_MATCH',
    explanation: 'The uploaded photos look similar.',
  },
  {
    factorCode: 'NAME',
    displayName: 'Report title terms',
    contributionPoints: 15.5,
    explanationCode: 'SHARED_TERMS',
    explanation: 'The titles share distinguishing words.',
  },
]

const match: UserMatch = {
  suggestionId: 77,
  ownReportId: 8001,
  otherReport: {
    reportId: 8002,
    reportKind: 'FOUND',
    categoryCode: 'ELECTRONICS',
    categoryName: 'Electronics',
    title: 'Black wireless headphones',
    publicDescription: 'Found near the library entrance.',
    occurredAt: '2026-12-14T10:00:00',
    eventLocationDescription: 'Main Library',
    foundItemStatus: 'AVAILABLE',
  },
  score: 62.5,
  strength: 'POTENTIAL',
  reviewStatus: 'PENDING',
  createdAt: '2026-12-15T12:00:00',
  factors,
}

function renderPage(content: UserMatch[]): Page<UserMatch> {
  return { content, page: 0, size: 10, totalItems: content.length, totalPages: content.length ? 1 : 0 }
}

function mountView() {
  return mount(MyMatchesView, {
    attachTo: document.body,
    global: {
      plugins: [createPinia()],
      stubs: {
        RouterLink: { template: '<a><slot /></a>' },
        AccountTabs: true,
        PageHeader: true,
        PaginationBar: true,
        StatusBadge: true,
      },
    },
  })
}

afterEach(() => {
  routeState.query = {}
  document.body.innerHTML = ''
})

describe('MyMatchesView', () => {
  it('shows the strongest contributing factors and fractional scores on compact cards', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: renderPage([match]) } as never)
    const wrapper = mountView()
    await flushPromises()

    expect(wrapper.find('.match-score span').text()).toBe('62.5')
    const chips = wrapper.findAll('.factor-chip').map((chip) => chip.text())
    expect(chips).toEqual(['Photo similarity +30', 'Report title terms +15.5', 'Category +15'])
    expect(wrapper.text()).not.toContain('Date +5')
    wrapper.unmount()
  })

  it('opens an accessible dialog drawer, then closes it with Escape and restores focus', async () => {
    vi.spyOn(api, 'get').mockImplementation(((url: string) => {
      if (url === '/api/v1/matches/77') return Promise.resolve({ data: match }) as never
      return Promise.resolve({ data: renderPage([match]) }) as never
    }) as never)
    const wrapper = mountView()
    await flushPromises()

    const trigger = wrapper
      .findAll('button')
      .find((button) => button.text().includes('Score breakdown'))
    expect(trigger).toBeDefined()
    ;(trigger!.element as HTMLElement).focus()
    await trigger!.trigger('click')
    await flushPromises()
    await nextTick()

    const dialog = wrapper.find('[role="dialog"]')
    expect(dialog.exists()).toBe(true)
    expect(dialog.attributes('aria-modal')).toBe('true')
    expect(dialog.text()).toContain('Date+5')
    expect(dialog.text()).toContain('The uploaded photos look similar.')
    expect(dialog.element.contains(document.activeElement)).toBe(true)

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
    await nextTick()
    await flushPromises()

    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(document.activeElement).toBe(trigger!.element)
    wrapper.unmount()
  })

  it('shows an empty state when there are no possible matches', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: renderPage([]) } as never)
    const wrapper = mountView()
    await flushPromises()
    expect(wrapper.text()).toContain('No possible matches right now')
    wrapper.unmount()
  })

  it('shows a visible error notice when loading matches fails', async () => {
    vi.spyOn(api, 'get').mockRejectedValue(
      new ApiError(500, 'SERVER_ERROR', 'Matches could not be loaded right now.'),
    )
    const wrapper = mountView()
    await flushPromises()
    const alert = wrapper.find('[role="alert"]')
    expect(alert.exists()).toBe(true)
    expect(alert.text()).toContain('Matches could not be loaded right now.')
    wrapper.unmount()
  })

  it('shows a loading status while matches are being fetched', async () => {
    let resolveRequest: (value: { data: Page<UserMatch> }) => void = () => undefined
    vi.spyOn(api, 'get').mockImplementation(
      () =>
        new Promise((resolve) => {
          resolveRequest = resolve
        }) as never,
    )
    const wrapper = mountView()
    await nextTick()
    expect(wrapper.find('[role="status"]').exists()).toBe(true)
    resolveRequest({ data: renderPage([match]) })
    await flushPromises()
    expect(wrapper.text()).toContain('Black wireless headphones')
    wrapper.unmount()
  })
})
