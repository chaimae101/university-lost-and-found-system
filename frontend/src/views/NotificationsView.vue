<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import { CheckCheck, RefreshCw } from '@lucide/vue'
import AccountTabs from '../components/AccountTabs.vue'
import EmptyState from '../components/EmptyState.vue'
import ErrorNotice from '../components/ErrorNotice.vue'
import LoadingBlock from '../components/LoadingBlock.vue'
import PageHeader from '../components/PageHeader.vue'
import PaginationBar from '../components/PaginationBar.vue'
import { api, errorMessage } from '../lib/api'
import { formatDateTime } from '../lib/format'
import { useToastStore } from '../stores/toast'
import type {
  NotificationItem,
  NotificationReadAll,
  NotificationUnreadCount,
  Page,
} from '../types/api'

const toasts = useToastStore()
const notifications = ref<NotificationItem[]>([])
const loading = ref(true)
const error = ref('')
const unreadOnly = ref(false)
const unreadCount = ref(0)
const page = ref(0)
const totalPages = ref(0)
const totalItems = ref(0)

const allCaughtUp = computed(() => unreadCount.value === 0)

async function fetchNotifications(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    const { data } = await api.get<Page<NotificationItem>>('/api/v1/notifications', {
      params: {
        page: page.value,
        size: 15,
        unreadOnly: unreadOnly.value,
      },
    })
    notifications.value = data.content
    totalPages.value = data.totalPages
    totalItems.value = data.totalItems
    const count = await api.get<NotificationUnreadCount>('/api/v1/notifications/unread-count')
    unreadCount.value = count.data.unreadCount
  } catch (caught) {
    error.value = errorMessage(caught)
  } finally {
    loading.value = false
  }
}

async function markRead(notification: NotificationItem): Promise<void> {
  if (notification.readAt) return
  try {
    await api.patch(`/api/v1/notifications/${notification.notificationId}/read`)
    notification.readAt = new Date().toISOString()
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

async function markAllRead(): Promise<void> {
  try {
    const { data } = await api.post<NotificationReadAll>('/api/v1/notifications/read-all')
    toasts.push(`${data.updated} notification${data.updated === 1 ? '' : 's'} marked read.`, 'success')
    await fetchNotifications()
  } catch (caught) {
    toasts.push(errorMessage(caught), 'error')
  }
}

function targetLink(notification: NotificationItem): RouteLocationRaw {
  const eventType = notification.eventType
  if (notification.suggestionId && eventType.startsWith('MATCH_')) {
    return { name: 'my-matches', query: { suggestion: String(notification.suggestionId) } }
  }
  if (eventType === 'CLAIM_SUBMITTED_REVIEW' && notification.claimId) {
    return { name: 'admin-claims', query: { claim: String(notification.claimId) } }
  }
  if (eventType.startsWith('CLAIM_') && notification.claimId) {
    return { name: 'my-claims', query: { claim: String(notification.claimId) } }
  }
  if (eventType.startsWith('HANDOVER_') && notification.reportId) {
    return { name: 'item-detail', params: { id: notification.reportId } }
  }
  if (notification.reportId) {
    return { name: 'my-reports', query: { report: String(notification.reportId) } }
  }
  if (notification.suggestionId) {
    return { name: 'my-matches', query: { suggestion: String(notification.suggestionId) } }
  }
  if (notification.claimId) {
    return { name: 'my-claims', query: { claim: String(notification.claimId) } }
  }
  return { name: 'notifications' }
}

function handleLiveNotification(): void {
  void fetchNotifications()
}

onMounted(() => {
  void fetchNotifications()
  window.addEventListener('lf:notification', handleLiveNotification)
})

onBeforeUnmount(() => {
  window.removeEventListener('lf:notification', handleLiveNotification)
})
</script>

<template>
  <div class="account-view">
    <PageHeader
      eyebrow="My desk"
      title="Notifications"
      description="Updates about claims, moderation, collection appointments, and confirmed matches."
    >
      <template #actions>
        <div class="button-row">
          <button class="button button-ghost button-compact" type="button" @click="fetchNotifications">
            <RefreshCw :size="16" aria-hidden="true" /> Refresh
          </button>
          <button class="button button-secondary button-compact" type="button" :disabled="allCaughtUp" @click="markAllRead">
            <CheckCheck :size="16" aria-hidden="true" /> Mark all read
          </button>
        </div>
      </template>
    </PageHeader>
    <AccountTabs />

    <div class="toolbar">
      <label class="inline-check">
        <input v-model="unreadOnly" type="checkbox" @change="page = 0; fetchNotifications()" />
        Show unread only
      </label>
      <span class="results-count">{{ unreadCount }} unread · {{ totalItems }} total</span>
    </div>

    <ErrorNotice v-if="error" :message="error" />
    <LoadingBlock v-if="loading" />
    <template v-else>
      <div v-if="notifications.length" class="notification-list">
        <article
          v-for="notification in notifications"
          :key="notification.notificationId"
          class="notification-row"
          :class="{ unread: !notification.readAt }"
        >
          <div class="notification-marker" aria-hidden="true" />
          <div class="notification-main">
            <div class="ledger-row-topline">
              <h2>{{ notification.title }}</h2>
              <span class="ledger-ref">{{ formatDateTime(notification.createdAt) }}</span>
            </div>
            <p>{{ notification.body }}</p>
            <div class="notification-actions">
              <RouterLink class="card-link" :to="targetLink(notification)">Open related record →</RouterLink>
              <button v-if="!notification.readAt" class="text-button" type="button" @click="markRead(notification)">
                Mark read
              </button>
            </div>
          </div>
        </article>
      </div>
      <EmptyState
        v-else
        title="The inbox is clear"
        message="Claim decisions, collection updates, moderation outcomes, and confirmed matches will arrive here."
      />
    </template>

    <PaginationBar :page="page" :total-pages="totalPages" :total-items="totalItems" @change="page = $event; fetchNotifications()" />
  </div>
</template>
