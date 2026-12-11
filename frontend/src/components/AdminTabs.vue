<script setup lang="ts">
import {
  BarChart3,
  ClipboardCheck,
  Handshake,
  PackageCheck,
  ScrollText,
  ShieldCheck,
  Sparkles,
} from '@lucide/vue'
</script>

<template>
  <nav class="section-tabs admin-tabs" aria-label="Admin sections">
    <RouterLink :to="{ name: 'admin-analytics' }">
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
    <RouterLink :to="{ name: 'admin-audit' }">
      <ScrollText :size="16" aria-hidden="true" /> Audit
    </RouterLink>
  </nav>
</template>
