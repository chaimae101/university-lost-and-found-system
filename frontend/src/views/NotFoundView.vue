<script setup lang="ts">
import hallway from '../assets/photos/hallway.webp'
</script>

<template>
  <div class="not-found">
    <div class="not-found-visual">
      <img :src="hallway" alt="A university hallway" />
      <span>404</span>
    </div>
    <div class="not-found-copy">
      <p class="eyebrow">Notice 404</p>
      <h1>This page slipped off the desk.</h1>
      <p>The link may be old, or the record may have moved. Try the public ledger instead.</p>
      <RouterLink class="button button-primary" :to="{ name: 'home' }">Back to the ledger</RouterLink>
    </div>
  </div>
</template>
