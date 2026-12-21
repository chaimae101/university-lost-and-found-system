<script setup lang="ts">
const year = new Date().getFullYear()
</script>

<template>
  <footer class="site-footer">
    <div class="footer-inner">
      <div>
        <p class="footer-brand">The Found Desk</p>
        <p class="footer-note">
          A university lost &amp; found desk for reporting items, finding matches, making claims,
          and recording handovers. Privacy, clear ownership checks, and safe returns come first.
        </p>
      </div>
      <div class="footer-links">
        <RouterLink :to="{ name: 'home' }">Browse reports</RouterLink>
        <RouterLink :to="{ name: 'report-create', query: { kind: 'LOST' } }">Report a lost item</RouterLink>
        <RouterLink :to="{ name: 'report-create', query: { kind: 'FOUND' } }">Report a found item</RouterLink>
        <RouterLink :to="{ name: 'my-reports' }">My desk</RouterLink>
        <a href="/#how-it-works">How it works</a>
      </div>
      <div class="footer-links">
        <a href="/#recently-returned">Recently returned</a>
        <a href="/#private-by-design">Privacy and safety</a>
        <RouterLink :to="{ name: 'login' }">Sign in</RouterLink>
        <RouterLink :to="{ name: 'register' }">Create an account</RouterLink>
      </div>
    </div>
    <div class="footer-bottom">
      <span>© {{ year }} The Found Desk</span>
      <span class="footer-meta">Private course project · Not publicly deployed</span>
    </div>
  </footer>
</template>
