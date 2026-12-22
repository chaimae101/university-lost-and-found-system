<script setup lang="ts">
import { computed } from 'vue'
import { CalendarDays, MapPin } from '@lucide/vue'
import type { PublicItem } from '../types/api'
import { formatDate, locationLabel, reportKindLabel, truncate } from '../lib/format'
import { firstImage, publicImageUrl, usesDefaultImage } from '../lib/images'
import { itemPhoto } from '../lib/photos'
import StatusBadge from './StatusBadge.vue'

const props = defineProps<{ item: PublicItem }>()
const leadImage = computed(() => firstImage(props.item.images))
const showDefaultImage = computed(() => usesDefaultImage(props.item))
const fallbackImage = computed(() => itemPhoto(props.item))

const unavailable = computed(
  () =>
    props.item.reportKind === 'FOUND' &&
    props.item.foundItemStatus !== null &&
    props.item.foundItemStatus !== 'AVAILABLE',
)
</script>

<template>
  <article class="item-card" :class="`item-card-${item.reportKind.toLowerCase()}`">
    <div class="item-card-topline">
      <span class="kind-stamp" :class="`kind-${item.reportKind.toLowerCase()}`">
        {{ reportKindLabel(item.reportKind) }}
      </span>
      <span class="item-card-category">{{ item.categoryName }}</span>
    </div>
    <div class="item-card-media">
      <img
        v-if="leadImage"
        :src="publicImageUrl(item.reportId, leadImage.imageId)"
        :alt="leadImage.altText || item.title"
        loading="lazy"
      />
      <img
        v-else-if="showDefaultImage"
        :src="fallbackImage"
        alt=""
        aria-hidden="true"
        loading="lazy"
      />
      <span v-if="showDefaultImage" class="default-photo-chip">Illustration</span>
      <span v-if="item.valuable" class="valuable-chip">Valuable · needs special care</span>
    </div>
    <h3 class="item-card-title">
      <RouterLink :to="{ name: 'item-detail', params: { id: item.reportId } }">
        {{ item.title }}
      </RouterLink>
    </h3>
    <p class="item-card-description">{{ truncate(item.publicDescription, 140) }}</p>
    <dl class="item-card-meta">
      <div>
        <dt><CalendarDays :size="14" aria-hidden="true" /> Seen</dt>
        <dd>{{ formatDate(item.occurredAt) }}</dd>
      </div>
      <div>
        <dt><MapPin :size="14" aria-hidden="true" /> Place</dt>
        <dd>{{ locationLabel(item.eventLocationDescription, item.eventLocationUnknown) }}</dd>
      </div>
    </dl>
    <div class="item-card-footer">
      <StatusBadge
        v-if="item.reportKind === 'FOUND'"
        :status="item.foundItemStatus ?? 'AVAILABLE'"
        subtle
      />
      <span v-else class="item-card-ref">Ref. {{ item.reportId }}</span>
      <RouterLink
        class="card-link"
        :to="{ name: 'item-detail', params: { id: item.reportId } }"
      >
        View report
        <span aria-hidden="true">→</span>
      </RouterLink>
    </div>
    <p v-if="unavailable" class="item-card-unavailable">
      This item is no longer available for new claims.
    </p>
  </article>
</template>
