<template>
  <footer class="site-footer">
    <div class="footer-inner">
      <div>
        <p class="footer-brand">The Found Desk</p>
        <p class="footer-note">
          A university lost &amp; found desk for reporting, matching, claiming, and collection.
        </p>
      </div>
      <div class="footer-links">
        <RouterLink :to="{ name: 'home' }">Browse</RouterLink>
        <RouterLink :to="{ name: 'report-create' }">Report an item</RouterLink>
        <RouterLink :to="{ name: 'my-reports' }">My desk</RouterLink>
        <a href="/#how-it-works">How it works</a>
      </div>
      <p class="footer-meta">Private course project · No public deployment claimed</p>
    </div>
  </footer>
</template>
