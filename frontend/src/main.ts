import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import './style.css'
import './redesign.css'
import { reveal } from './directives/reveal'
import { setUnauthorizedHandler } from './lib/api'
import { useAuthStore } from './stores/auth'

const app = createApp(App)
const pinia = createPinia()
app.directive('reveal', reveal)
app.use(pinia)
app.use(router)

// When an authenticated request returns 401, clear the stale session and send
// the visitor to the login page instead of leaving protected views populated.
setUnauthorizedHandler(() => {
  const auth = useAuthStore(pinia)
  auth.clearSession()
  const current = router.currentRoute.value
  if (current.meta.requiresAuth) {
    void router.replace({ name: 'login', query: { next: current.fullPath } })
  }
})

app.mount('#app')
