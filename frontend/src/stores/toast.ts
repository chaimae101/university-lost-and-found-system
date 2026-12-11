import { ref } from 'vue'
import { defineStore } from 'pinia'

export type ToastTone = 'success' | 'error' | 'info'

export interface ToastMessage {
  id: number
  tone: ToastTone
  message: string
}

let nextId = 1

export const useToastStore = defineStore('toast', () => {
  const messages = ref<ToastMessage[]>([])

  function push(message: string, tone: ToastTone = 'info', duration = 4200): void {
    const id = nextId++
    messages.value.push({ id, tone, message })
    window.setTimeout(() => dismiss(id), duration)
  }

  function dismiss(id: number): void {
    messages.value = messages.value.filter((message) => message.id !== id)
  }

  return { messages, push, dismiss }
})
