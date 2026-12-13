import type { Directive } from 'vue'

const reducedMotion = () =>
  typeof window !== 'undefined' &&
  window.matchMedia('(prefers-reduced-motion: reduce)').matches

export const reveal: Directive<HTMLElement, number | undefined> = {
  mounted(element, binding) {
    element.classList.add('reveal')
    if (binding.value) {
      element.style.setProperty('--reveal-delay', `${binding.value}ms`)
    }
    if (reducedMotion() || !('IntersectionObserver' in window)) {
      element.classList.add('is-visible')
      return
    }
    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting) {
            entry.target.classList.add('is-visible')
            observer.unobserve(entry.target)
          }
        }
      },
      { threshold: 0.12, rootMargin: '0px 0px -40px' },
    )
    observer.observe(element)
    ;(element as HTMLElement & { __revealObserver?: IntersectionObserver }).__revealObserver =
      observer
    const fallback = window.setTimeout(() => element.classList.add('is-visible'), 2500)
    ;(element as HTMLElement & { __revealTimer?: number }).__revealTimer = fallback
  },
  unmounted(element) {
    ;(element as HTMLElement & { __revealObserver?: IntersectionObserver }).__revealObserver?.disconnect()
    const timer = (element as HTMLElement & { __revealTimer?: number }).__revealTimer
    if (timer) window.clearTimeout(timer)
  },
}
