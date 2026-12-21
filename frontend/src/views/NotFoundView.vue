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
      <p class="eyebrow">Page not found</p>
      <h1>We couldn't find this page.</h1>
      <p>The link may be out of date, or the page may have moved. Try browsing reports instead.</p>
      <RouterLink class="button button-primary" :to="{ name: 'home' }">Back to home</RouterLink>
    </div>
  </div>
</template>
