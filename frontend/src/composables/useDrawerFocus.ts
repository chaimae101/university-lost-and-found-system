import { nextTick, onBeforeUnmount, watch, type Ref } from 'vue'

const FOCUSABLE_SELECTOR = [
  'a[href]',
  'button:not([disabled])',
  'textarea:not([disabled])',
  'input:not([disabled]):not([type="hidden"])',
  'select:not([disabled])',
  '[tabindex]:not([tabindex="-1"])',
].join(', ')

/**
 * WAI-ARIA dialog behaviour for slide-over drawers: moves focus into the
 * drawer when it opens, keeps Tab inside it, closes on Escape, and returns
 * focus to the trigger when it closes.
 */
export function useDrawerFocus(
  container: Ref<HTMLElement | null>,
  isOpen: () => boolean,
  close: () => void,
): void {
  let previouslyFocused: HTMLElement | null = null

  function focusableElements(): HTMLElement[] {
    if (!container.value) return []
    return Array.from(container.value.querySelectorAll<HTMLElement>(FOCUSABLE_SELECTOR)).filter(
      (element) => !element.hasAttribute('disabled') && element.getAttribute('aria-hidden') !== 'true',
    )
  }

  function onKeydown(event: KeyboardEvent): void {
    if (!isOpen()) return
    if (event.key === 'Escape') {
      event.preventDefault()
      close()
      return
    }
    if (event.key !== 'Tab') return
    const root = container.value
    if (!root) return
    const items = focusableElements()
    if (!items.length) {
      event.preventDefault()
      root.focus()
      return
    }
    const first = items[0]
    const last = items[items.length - 1]
    const active = document.activeElement
    if (event.shiftKey) {
      if (active === first || active === root || !root.contains(active)) {
        event.preventDefault()
        last.focus()
      }
    } else if (active === last || !root.contains(active)) {
      event.preventDefault()
      first.focus()
    }
  }

  watch(
    isOpen,
    async (open) => {
      if (open) {
        previouslyFocused =
          document.activeElement instanceof HTMLElement ? document.activeElement : null
        document.addEventListener('keydown', onKeydown)
        await nextTick()
        const root = container.value
        const initial =
          root?.querySelector<HTMLElement>('[data-autofocus]') ??
          focusableElements()[0] ??
          root
        initial?.focus()
      } else {
        document.removeEventListener('keydown', onKeydown)
        previouslyFocused?.focus?.()
        previouslyFocused = null
      }
    },
    { immediate: true },
  )

  onBeforeUnmount(() => document.removeEventListener('keydown', onKeydown))
}
