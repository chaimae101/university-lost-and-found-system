<template>
  <div class="state-block state-empty not-found">
    <p class="eyebrow">Notice 404</p>
    <h1>This page slipped off the desk</h1>
    <p>The link may be old, or the record may have moved. Try the public ledger instead.</p>
    <RouterLink class="button button-primary" :to="{ name: 'home' }">Back to the ledger</RouterLink>
  </div>
</template>
