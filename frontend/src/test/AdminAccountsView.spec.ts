import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { describe, expect, it, vi } from 'vitest'
import AdminAccountsView from '../views/AdminAccountsView.vue'
import { api } from '../lib/api'
import type { AdminAccount, Page } from '../types/api'

const account: AdminAccount = {
  userId: 7,
  email: 'ada@example.edu',
  displayName: 'Ada Lovelace',
  universityId: 'U-7',
  affiliationType: 'STUDENT',
  department: 'Computer Science',
  affiliationStatus: 'PENDING',
  verificationNote: null,
  verifiedBy: null,
  verifiedAt: null,
  accountStatus: 'ACTIVE',
  roles: ['USER'],
  createdAt: '2026-12-01T09:00:00',
}

const page: Page<AdminAccount> = {
  content: [account],
  page: 0,
  size: 20,
  totalItems: 1,
  totalPages: 1,
}

function mountView() {
  return mount(AdminAccountsView, {
    shallow: true,
    global: { plugins: [createPinia()] },
  })
}

function findButton(wrapper: ReturnType<typeof mountView>, label: string) {
  const button = wrapper.findAll('button').find((candidate) => candidate.text().trim() === label)
  if (!button) throw new Error(`Button "${label}" was not rendered`)
  return button
}

describe('AdminAccountsView verification prompt', () => {
  it('does not send a PATCH when the verification prompt is canceled', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: page } as never)
    const patchSpy = vi.spyOn(api, 'patch')
    const promptSpy = vi.spyOn(window, 'prompt').mockReturnValueOnce(null)

    const wrapper = mountView()
    await flushPromises()
    await findButton(wrapper, 'Verify').trigger('click')
    await flushPromises()

    expect(promptSpy).toHaveBeenCalledTimes(1)
    expect(patchSpy).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('sends the verification note after the admin confirms the prompt', async () => {
    const getSpy = vi.spyOn(api, 'get').mockResolvedValue({ data: page } as never)
    const patchSpy = vi.spyOn(api, 'patch').mockResolvedValue({ data: {} } as never)
    vi.spyOn(window, 'prompt').mockReturnValueOnce('Student card checked')

    const wrapper = mountView()
    await flushPromises()
    await findButton(wrapper, 'Verify').trigger('click')
    await flushPromises()

    expect(patchSpy).toHaveBeenCalledWith('/api/v1/admin/accounts/7/verification', {
      status: 'VERIFIED',
      note: 'Student card checked',
    })
    expect(getSpy.mock.calls.filter(([url]) => url === '/api/v1/admin/accounts')).toHaveLength(2)
    wrapper.unmount()
  })

  it('sends a null note when the prompt is confirmed with blank text', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: page } as never)
    const patchSpy = vi.spyOn(api, 'patch').mockResolvedValue({ data: {} } as never)
    vi.spyOn(window, 'prompt').mockReturnValueOnce('   ')

    const wrapper = mountView()
    await flushPromises()
    await findButton(wrapper, 'Verify').trigger('click')
    await flushPromises()

    expect(patchSpy).toHaveBeenCalledWith('/api/v1/admin/accounts/7/verification', {
      status: 'VERIFIED',
      note: null,
    })
    wrapper.unmount()
  })
})
