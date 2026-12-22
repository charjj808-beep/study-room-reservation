<script setup>
import { onMounted, ref, watch } from 'vue'
import { request, messageOf } from '../api.js'
import { businessDate } from '../format.js'
import Icon from '../components/Icon.vue'

const rooms = ref([])
const slots = ref([])
const rows = ref([])
const date = ref(businessDate())
const filter = ref('')
const roomId = ref(null)
const slotId = ref(null)
const busy = ref(false)
const loading = ref(false)
const error = ref('')
const notice = ref('')
let controller

async function load() {
  controller?.abort()
  const current = new AbortController()
  controller = current
  loading.value = true
  try {
    rows.value = await request('get', '/admin/open-slots', {
      params: { date: date.value, roomId: filter.value || undefined }, signal: current.signal,
    })
  } catch (failure) {
    if (!current.signal.aborted) error.value = messageOf(failure)
  } finally {
    if (!current.signal.aborted) loading.value = false
  }
}

onMounted(async () => {
  try {
    const [roomList, slotList] = await Promise.all([request('get', '/admin/rooms'), request('get', '/admin/time-slots')])
    rooms.value = roomList
    slots.value = slotList
    roomId.value = rooms.value.find(room => room.enabled)?.id ?? null
    slotId.value = slots.value[0]?.id ?? null
  } catch (failure) {
    error.value = messageOf(failure)
  }
})

watch([date, filter], () => {
  error.value = ''
  notice.value = ''
  rows.value = []
  if (date.value) load()
}, { immediate: true })

async function update(row) {
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    if (row) {
      const status = row.status === 'OPEN' ? 'CLOSED' : 'OPEN'
      await request('patch', `/admin/open-slots/${row.id}`, { data: { status } })
      notice.value = status === 'OPEN' ? '安排已重新开放' : '安排已关闭'
    } else {
      await request('post', '/admin/open-slots', { data: { serviceDate: date.value, roomId: roomId.value, slotId: slotId.value } })
      notice.value = '安排已发布'
    }
    await load()
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <header class="page-title"><h1>开放安排</h1><p>按日期发布固定时段，也可以关闭或重新开放已发布的安排。</p></header>
  <section class="panel">
    <div class="form-grid">
      <label>自习日期<input v-model="date" type="date" required :disabled="busy"></label>
      <label>筛选自习室<select v-model="filter" :disabled="busy"><option value="">全部自习室</option><option v-for="room in rooms" :key="room.id" :value="room.id">{{ room.name }}</option></select></label>
    </div>
  </section>
  <form class="panel editor" @submit.prevent="update()">
    <h2>发布开放时段</h2>
    <div class="form-grid">
      <label>自习室<select v-model="roomId" required :disabled="busy"><option v-for="room in rooms.filter(item => item.enabled)" :key="room.id" :value="room.id">{{ room.name }}</option></select></label>
      <label>固定时段<select v-model="slotId" required :disabled="busy"><option v-for="slot in slots" :key="slot.id" :value="slot.id">{{ slot.label }}</option></select></label>
      <button class="primary" :disabled="busy || !date || !roomId || !slotId"><Icon name="plus" :size="17" /> 发布</button>
    </div>
  </form>
  <p v-if="error" class="notice error" role="alert">{{ error }}</p>
  <p v-if="notice" class="notice success" role="status">{{ notice }}</p>
  <section class="panel">
    <header class="panel-heading"><h2>已发布安排</h2></header>
    <div v-if="rows.length" class="table-scroll">
      <table><thead><tr><th>自习室</th><th>日期</th><th>时段</th><th>状态</th><th>操作</th></tr></thead>
        <tbody><tr v-for="row in rows" :key="row.id">
          <td>{{ row.roomName }}</td><td>{{ row.serviceDate }}</td><td>{{ row.label }}</td>
          <td><span class="badge" :data-status="row.status === 'OPEN' ? 'CHECKED_IN' : 'CANCELLED'">{{ row.status === 'OPEN' ? '已开放' : '已关闭' }}</span></td>
          <td><button type="button" class="secondary" :disabled="busy" @click="update(row)">{{ row.status === 'OPEN' ? '关闭' : '重新开放' }}</button></td>
        </tr></tbody>
      </table>
    </div>
    <div v-else class="empty"><Icon name="calendar" :size="28" /><p>{{ loading ? '正在加载…' : '暂无开放安排' }}</p></div>
  </section>
</template>
