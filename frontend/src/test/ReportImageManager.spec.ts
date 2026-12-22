import { flushPromises, mount } from '@vue/test-utils'
import { createPinia } from 'pinia'
import { describe, expect, it, vi } from 'vitest'
import ReportImageManager from '../components/ReportImageManager.vue'
import { ApiError, api } from '../lib/api'
import { useToastStore } from '../stores/toast'
import type { ReportImage } from '../types/api'

function image(imageId: number): ReportImage {
  return {
    imageId,
    mediaType: 'image/png',
    sizeBytes: 1234,
    altText: null,
    uploadedAt: '2026-12-15T12:00:00',
    imageOrigin: 'USER_UPLOAD',
  }
}

function png(name: string): File {
  return new File(['fake-image-bytes'], name, { type: 'image/png' })
}

function mountManager(images: ReportImage[] = [], publicationStatus?: string) {
  return mount(ReportImageManager, {
    props: { reportId: 55, images, editable: true, publicationStatus },
    global: { plugins: [createPinia()] },
  })
}

async function selectFiles(wrapper: ReturnType<typeof mountManager>, files: File[]): Promise<void> {
  const input = wrapper.find('input[type="file"]')
  Object.defineProperty(input.element, 'files', { value: files, configurable: true })
  await input.trigger('change')
}

describe('ReportImageManager batch upload', () => {
  it('keeps successfully uploaded photos when another file in the batch fails', async () => {
    const postSpy = vi
      .spyOn(api, 'post')
      .mockResolvedValueOnce({ data: image(101) } as never)
      .mockRejectedValueOnce(new ApiError(422, 'UNPROCESSABLE', 'Image rejected by the server.'))
    const wrapper = mountManager()

    await selectFiles(wrapper, [png('good.png'), png('bad.png')])
    await flushPromises()

    expect(postSpy).toHaveBeenCalledTimes(2)
    const emitted = wrapper.emitted('updated')
    expect(emitted).toHaveLength(1)
    expect(emitted?.[0]?.[0]).toEqual([image(101)])
    expect(emitted?.[0]?.[1]).toBe('USER_UPLOAD')
    expect(wrapper.text()).toContain('Could not upload 1 photo')
    expect(wrapper.text()).toContain('bad.png: Image rejected by the server.')
    wrapper.unmount()
  })

  it('continues with valid files after rejecting an unsupported file type', async () => {
    const postSpy = vi.spyOn(api, 'post').mockResolvedValue({ data: image(102) } as never)
    const wrapper = mountManager()

    const notes = new File(['notes'], 'notes.txt', { type: 'text/plain' })
    await selectFiles(wrapper, [notes, png('ok.png')])
    await flushPromises()

    expect(postSpy).toHaveBeenCalledTimes(1)
    expect(wrapper.emitted('updated')?.[0]?.[0]).toEqual([image(102)])
    expect(wrapper.text()).toContain('Please use PNG, JPEG, or WebP images only.')
    wrapper.unmount()
  })

  it('emits all photos when every upload succeeds', async () => {
    vi.spyOn(api, 'post')
      .mockResolvedValueOnce({ data: image(103) } as never)
      .mockResolvedValueOnce({ data: image(104) } as never)
    const wrapper = mountManager()

    await selectFiles(wrapper, [png('first.png'), png('second.png')])
    await flushPromises()

    const emitted = wrapper.emitted('updated')
    expect(emitted?.[emitted.length - 1]?.[0]).toEqual([image(103), image(104)])
    expect(wrapper.text()).not.toContain('Could not upload')
    wrapper.unmount()
  })

  it('tells the owner that photo changes on a published report return to moderation', async () => {
    const pinia = createPinia()
    vi.spyOn(api, 'post').mockResolvedValue({ data: image(105) } as never)
    const wrapper = mount(ReportImageManager, {
      props: { reportId: 55, images: [], editable: true, publicationStatus: 'PUBLISHED' },
      global: { plugins: [pinia] },
    })

    await selectFiles(wrapper, [png('review.png')])
    await flushPromises()

    const messages = useToastStore(pinia).messages.map((toast) => toast.message)
    expect(messages).toContain('1 photo uploaded. Sent back to moderation for review.')
    wrapper.unmount()
  })

  it('blocks a batch that would exceed the five-photo limit', async () => {
    const postSpy = vi.spyOn(api, 'post')
    const wrapper = mountManager([image(1), image(2), image(3), image(4)])

    await selectFiles(wrapper, [png('five.png'), png('six.png')])
    await flushPromises()

    expect(postSpy).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('A report can have up to 5 photos.')
    wrapper.unmount()
  })
})
