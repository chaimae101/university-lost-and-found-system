<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { Bell, LogOut, Menu, Plus, Search, ShieldCheck, Sparkles, X } from '@lucide/vue'
import { useAuthStore } from '../stores/auth'
import { useReferenceStore } from '../stores/reference'
import { useToastStore } from '../stores/toast'
import { api } from '../lib/api'
import { connectNotificationStream } from '../lib/notificationStream'
import type { NotificationItem, NotificationUnreadCount } from '../types/api'

const auth = useAuthStore()
const reference = useReferenceStore()
const toasts = useToastStore()
const route = useRoute()
const router = useRouter()
const mobileOpen = ref(false)
const unread = ref(0)
let pollTimer: number | undefined
let disconnectStream: (() => void) | undefined

const isAdmin = computed(() => auth.isAdmin)
const canManage = computed(() => auth.isStaffOrAdmin)
const signedIn = computed(() => auth.isAuthenticated)
const initial = computed(() => auth.displayName.trim().slice(0, 1).toUpperCase() || 'F')

async function refreshUnread(): Promise<void> {
  if (!auth.isAuthenticated) {
    unread.value = 0
    return
  }
  try {
    const { data } = await api.get<NotificationUnreadCount>(
      '/api/v1/notifications/unread-count',
    )
    unread.value = data.unreadCount
  } catch {
    unread.value = 0
  }
}

function handleLiveNotification(notification: NotificationItem): void {
  unread.value += 1
  toasts.push(`${notification.title}: ${notification.body}`, 'info', 6000)
  window.dispatchEvent(new CustomEvent('lf:notification', { detail: notification }))
}

function stopStream(): void {
  disconnectStream?.()
  disconnectStream = undefined
}

async function logout(): Promise<void> {
  stopStream()
  await auth.logout()
  mobileOpen.value = false
  await router.push({ name: 'home' })
}

function closeMenu(): void {
  mobileOpen.value = false
}

watch(
  () => route.fullPath,
  () => {
    closeMenu()
    void refreshUnread()
  },
)

watch(
  () => auth.isAuthenticated,
  async (signedInNow) => {
    stopStream()
    if (signedInNow) {
      await reference.load().catch(() => undefined)
      await refreshUnread()
      disconnectStream = connectNotificationStream(handleLiveNotification)
    } else {
      unread.value = 0
    }
  },
)

onMounted(async () => {
  await auth.bootstrap()
  await refreshUnread()
  pollTimer = window.setInterval(() => void refreshUnread(), 60_000)
})

onBeforeUnmount(() => {
  if (pollTimer) window.clearInterval(pollTimer)
  stopStream()
})
</script>

<template>
  <header class="site-header">
    <div class="header-inner">
      <RouterLink class="brand" :to="{ name: 'home' }" @click="closeMenu">
        <span class="brand-mark" aria-hidden="true">FD</span>
        <span class="brand-copy">
          <span class="brand-name">The Found Desk</span>
          <span class="brand-sub">University Lost &amp; Found</span>
        </span>
      </RouterLink>

      <nav class="desktop-nav" aria-label="Main navigation">
        <RouterLink :to="{ name: 'home' }">
          <Search :size="15" aria-hidden="true" />
          Browse
        </RouterLink>
        <a href="/#how-it-works">How it works</a>
        <RouterLink v-if="signedIn" :to="{ name: 'my-reports' }">My desk</RouterLink>
        <RouterLink v-if="canManage" :to="{ name: 'admin-moderation' }">
          <ShieldCheck :size="15" aria-hidden="true" />
          {{ isAdmin ? 'Admin' : 'Staff' }}
        </RouterLink>
      </nav>

      <div class="header-actions">
        <RouterLink
          v-if="signedIn"
          class="icon-button notification-button"
          :to="{ name: 'notifications' }"
          aria-label="Notifications"
        >
          <Bell :size="18" aria-hidden="true" />
          <span v-if="unread > 0" class="notification-count">{{ unread > 99 ? '99+' : unread }}</span>
        </RouterLink>
        <RouterLink
          v-if="signedIn"
          class="button button-primary button-compact"
          :to="{ name: 'report-create' }"
        >
          <Plus :size="16" aria-hidden="true" />
          Report an item
        </RouterLink>
        <template v-if="signedIn">
          <span class="header-user" :title="auth.displayName">{{ auth.displayName }}</span>
          <button class="icon-button" type="button" aria-label="Sign out" @click="logout">
            <LogOut :size="17" aria-hidden="true" />
          </button>
        </template>
        <template v-else>
          <RouterLink class="text-link" :to="{ name: 'login' }">Sign in</RouterLink>
          <RouterLink class="button button-primary button-compact" :to="{ name: 'register' }">
            Create an account
          </RouterLink>
        </template>
        <button
          class="icon-button mobile-menu-button"
          type="button"
          :aria-expanded="mobileOpen"
          aria-controls="mobile-navigation"
          aria-label="Open or close menu"
          @click="mobileOpen = !mobileOpen"
        >
          <X v-if="mobileOpen" :size="21" aria-hidden="true" />
          <Menu v-else :size="21" aria-hidden="true" />
        </button>
      </div>
    </div>

    <Transition name="mobile-menu">
      <nav v-if="mobileOpen" id="mobile-navigation" class="mobile-nav" aria-label="Mobile navigation">
        <RouterLink :to="{ name: 'home' }" @click="closeMenu">Browse items</RouterLink>
        <a href="/#how-it-works" @click="closeMenu">How it works</a>
        <RouterLink v-if="signedIn" :to="{ name: 'my-reports' }" @click="closeMenu">My desk</RouterLink>
        <RouterLink v-if="signedIn" :to="{ name: 'profile' }" @click="closeMenu">Profile</RouterLink>
        <RouterLink v-if="signedIn" :to="{ name: 'notifications' }" @click="closeMenu">
          Notifications <span v-if="unread" class="chip chip-amber">{{ unread }}</span>
        </RouterLink>
        <RouterLink v-if="canManage" :to="{ name: 'admin-moderation' }" @click="closeMenu">
          {{ isAdmin ? 'Admin dashboard' : 'Staff dashboard' }}
        </RouterLink>
        <RouterLink v-if="signedIn" :to="{ name: 'report-create' }" @click="closeMenu">
          <Sparkles :size="15" aria-hidden="true" /> Report an item
        </RouterLink>
        <RouterLink v-if="!signedIn" :to="{ name: 'login' }" @click="closeMenu">Sign in</RouterLink>
        <RouterLink v-if="!signedIn" :to="{ name: 'register' }" @click="closeMenu">
          Create an account
        </RouterLink>
        <button v-if="signedIn" class="mobile-signout" type="button" @click="logout">
          Sign out
        </button>
      </nav>
    </Transition>
  </header>
</template>
