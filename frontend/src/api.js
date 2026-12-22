import axios from 'axios'
import { reactive } from 'vue'

const client = axios.create({ baseURL: '/api', timeout: 15000 })
export const session = reactive({ user: null })
let csrfRequest
let restored = false

function csrf() {
  csrfRequest ??= client.get('/auth/csrf').then(response => response.data).catch(error => {
    csrfRequest = undefined
    throw error
  })
  return csrfRequest
}

export async function request(method, url, options = {}) {
  const config = { method, url, ...options }
  const write = !['get', 'head'].includes(method)
  async function send() {
    if (write) {
      const token = await csrf()
      config.headers = { ...options.headers, [token.headerName]: token.token }
    }
    return (await client.request(config)).data
  }

  try {
    return await send()
  } catch (error) {
    if (write && error.response?.data?.code === 'CSRF_INVALID') {
      csrfRequest = undefined
      return send()
    }
    if (error.response?.data?.code === 'UNAUTHENTICATED' && session.user) {
      session.user = null
      csrfRequest = undefined
      window.dispatchEvent(new Event('session-expired'))
    }
    throw error
  }
}

export async function restoreSession() {
  if (restored) return
  try {
    session.user = await request('get', '/auth/me')
  } catch (error) {
    if (error.response?.status !== 401) return
  }
  restored = true
}

export async function login(username, password) {
  const data = new URLSearchParams({ username, password })
  session.user = await request('post', '/auth/login', { data })
  restored = true
  csrfRequest = undefined
  await csrf().catch(() => {})
}

export async function logout() {
  await request('post', '/auth/logout')
  session.user = null
  csrfRequest = undefined
  await csrf().catch(() => {})
}

export function messageOf(error) {
  return error.response?.data?.message || '无法连接服务，请稍后重试'
}
