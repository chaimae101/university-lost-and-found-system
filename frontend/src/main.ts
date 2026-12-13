import { createApp } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import router from './router'
import './style.css'
import './redesign.css'
import { reveal } from './directives/reveal'

const app = createApp(App)
app.directive('reveal', reveal)
app.use(createPinia())
app.use(router)
app.mount('#app')
