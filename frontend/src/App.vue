<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { logout, messageOf, session } from './api.js'
import Icon from './components/Icon.vue'

const route = useRoute()
const router = useRouter()
const error = ref('')
const leaving = ref(false)
const admin = computed(() => session.user?.role === 'ADMIN')
const links = computed(() => admin.value
  ? [['/admin/rooms', '自习室管理', 'room'], ['/admin/schedule', '开放安排', 'calendar'], ['/admin/statistics', '预约统计', 'chart']]
  : [['/booking', '预约座位', 'grid'], ['/reservations', '我的预约', 'calendar']])

async function signOut() {
  leaving.value = true
  error.value = ''
  try {
    await logout()
    await router.replace('/login')
  } catch (failure) {
    if (session.user) error.value = messageOf(failure)
  } finally {
    leaving.value = false
  }
}
</script>

<template>
  <RouterView v-if="route.path === '/login' || !session.user" />
  <div v-else class="layout">
    <aside class="sidebar">
      <div class="brand"><span><Icon name="logo" :size="24" /></span><div>自习室预约<small>{{ admin ? '管理工作台' : '学生工作台' }}</small></div></div>
      <nav aria-label="主导航">
        <RouterLink v-for="[path, label, icon] in links" :key="path" :to="path">
          <Icon :name="icon" /> {{ label }}
        </RouterLink>
      </nav>
      <div class="account">
        <span class="avatar">{{ session.user.displayName.slice(0, 1) }}</span>
        <div><strong>{{ session.user.displayName }}</strong><small>{{ admin ? '管理员' : '学生' }}</small></div>
        <button type="button" class="sign-out" title="退出登录" aria-label="退出登录" :disabled="leaving" @click="signOut">
          <Icon name="logout" :size="19" />
        </button>
        <p v-if="error" class="account-error" role="alert">{{ error }}</p>
      </div>
    </aside>
    <main class="workspace"><RouterView /></main>
  </div>
</template>
