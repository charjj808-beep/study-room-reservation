<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { login, messageOf, session } from '../api.js'
import { home } from '../router.js'
import Icon from '../components/Icon.vue'

const username = ref('')
const password = ref('')
const error = ref('')
const busy = ref(false)
const router = useRouter()

async function submit() {
  busy.value = true
  error.value = ''
  try {
    await login(username.value.trim(), password.value)
    await router.replace(home(session.user.role))
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <main class="login-shell">
    <section class="login-intro">
      <div class="brand"><span><Icon name="logo" :size="24" /></span><div>自习室预约</div></div>
      <div class="login-headline">
        <h1>自习室座位<br>预约与签到</h1>
        <p>查看开放时段，预约座位，并在签到窗口内完成签到。</p>
      </div>
      <div class="login-graphic" aria-hidden="true"><i v-for="n in 24" :key="n" :class="{ lit: [3, 4, 10, 11, 17, 18, 24].includes(n) }" /></div>
    </section>
    <section class="login-form">
      <form @submit.prevent="submit">
        <h2>登录</h2>
        <label>账号<input v-model="username" name="username" autocomplete="username" required maxlength="64" placeholder="输入账号"></label>
        <label>密码<input v-model="password" name="password" type="password" autocomplete="current-password" required placeholder="输入密码"></label>
        <p v-if="error" class="notice error" role="alert">{{ error }}</p>
        <button class="primary" :disabled="busy">{{ busy ? '正在登录…' : '登录' }}<Icon name="arrow" :size="18" /></button>
      </form>
    </section>
  </main>
</template>
