<script setup lang="ts">
import {
  BarChart3,
  ClipboardCheck,
  Handshake,
  MapPinned,
  PackageCheck,
  ScrollText,
  ShieldCheck,
  Sparkles,
  UsersRound,
} from '@lucide/vue'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
</script>

<template>
  <nav class="section-tabs admin-tabs" aria-label="Admin sections">
    <RouterLink v-if="auth.isAdmin" :to="{ name: 'admin-analytics' }">
      <BarChart3 :size="16" aria-hidden="true" /> Analytics
    </RouterLink>
    <RouterLink :to="{ name: 'admin-moderation' }">
      <ClipboardCheck :size="16" aria-hidden="true" /> Moderation
    </RouterLink>
    <RouterLink :to="{ name: 'admin-claims' }">
      <Handshake :size="16" aria-hidden="true" /> Claims
    </RouterLink>
    <RouterLink :to="{ name: 'admin-matches' }">
      <Sparkles :size="16" aria-hidden="true" /> Matches
    </RouterLink>
    <RouterLink :to="{ name: 'admin-handovers' }">
      <PackageCheck :size="16" aria-hidden="true" /> Handovers
    </RouterLink>
    <RouterLink :to="{ name: 'admin-safekeeping' }">
      <ShieldCheck :size="16" aria-hidden="true" /> Safekeeping
    </RouterLink>
    <RouterLink v-if="auth.isAdmin" :to="{ name: 'admin-accounts' }">
      <UsersRound :size="16" aria-hidden="true" /> Accounts
    </RouterLink>
    <RouterLink v-if="auth.isAdmin" :to="{ name: 'admin-reference' }">
      <MapPinned :size="16" aria-hidden="true" /> Locations &amp; data
    </RouterLink>
    <RouterLink v-if="auth.isAdmin" :to="{ name: 'admin-audit' }">
      <ScrollText :size="16" aria-hidden="true" /> Audit
    </RouterLink>
  </nav>
</template>
