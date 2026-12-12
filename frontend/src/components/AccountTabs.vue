<script setup lang="ts">
import { Bell, FileText, Handshake, PackageCheck, Sparkles, UserRound } from '@lucide/vue'
</script>

<template>
  <nav class="section-tabs" aria-label="My desk sections">
    <RouterLink :to="{ name: 'my-reports' }">
      <FileText :size="16" aria-hidden="true" /> My reports
    </RouterLink>
    <RouterLink :to="{ name: 'my-matches' }">
      <Sparkles :size="16" aria-hidden="true" /> Matches
    </RouterLink>
    <RouterLink :to="{ name: 'my-claims' }">
      <Handshake :size="16" aria-hidden="true" /> Claims
    </RouterLink>
    <RouterLink :to="{ name: 'my-handovers' }">
      <PackageCheck :size="16" aria-hidden="true" /> Collections
    </RouterLink>
    <RouterLink :to="{ name: 'notifications' }">
      <Bell :size="16" aria-hidden="true" /> Notifications
    </RouterLink>
    <RouterLink :to="{ name: 'profile' }">
      <UserRound :size="16" aria-hidden="true" /> Profile
    </RouterLink>
  </nav>

</template>
