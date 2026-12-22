<script setup>
import { onMounted, ref } from 'vue'
import { request, messageOf } from '../api.js'
import { businessDate, dateTime, statuses } from '../format.js'
import Icon from '../components/Icon.vue'
import Pager from '../components/Pager.vue'

const rooms = ref([])
const roomId = ref('')
const fromDate = ref(businessDate(-6))
const toDate = ref(businessDate(6))
const status = ref('')
const stats = ref(null)
const result = ref(null)
const busy = ref(false)
const error = ref('')
let activeFilters

async function apply() {
  if (fromDate.value > toDate.value) {
    error.value = '起始日期不能晚于结束日期'
    return
  }
  activeFilters = { roomId: roomId.value || undefined, fromDate: fromDate.value, toDate: toDate.value,
    status: status.value || undefined }
  await load(0, true)
}

async function load(page, refreshStats = false) {
  if (!activeFilters) return
  busy.value = true
  error.value = ''
  const { status: filterStatus, ...datesAndRoom } = activeFilters
  try {
    const [rows, counts] = await Promise.all([
      request('get', '/admin/reservations', { params: { ...datesAndRoom, status: filterStatus, page } }),
      refreshStats ? request('get', '/admin/statistics', { params: datesAndRoom }) : Promise.resolve(stats.value),
    ])
    result.value = rows
    stats.value = counts
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    busy.value = false
  }
}

onMounted(async () => {
  await Promise.all([
    request('get', '/admin/rooms').then(list => { rooms.value = list }).catch(failure => { error.value = messageOf(failure) }),
    apply(),
  ])
})
</script>

<template>
  <header class="page-title"><h1>预约统计</h1><p>按自习日期和房间查看预约明细与签到情况。</p></header>
  <form class="panel form-grid" @submit.prevent="apply">
    <label>起始日期<input v-model="fromDate" type="date" required></label>
    <label>结束日期<input v-model="toDate" type="date" required></label>
    <label>自习室<select v-model="roomId"><option value="">全部自习室</option><option v-for="room in rooms" :key="room.id" :value="room.id">{{ room.name }}</option></select></label>
    <label>明细状态<select v-model="status"><option value="">全部状态</option><option v-for="(label, key) in statuses" :key="key" :value="key">{{ label }}</option></select></label>
    <button class="primary" :disabled="busy">查询</button>
  </form>
  <p v-if="error" class="notice error" role="alert">{{ error }}</p>
  <div v-if="stats" class="metrics" aria-label="统计指标">
    <section class="panel metric"><span>预约量</span><strong>{{ stats.reservationCount }}</strong><small>含已取消预约</small></section>
    <section class="panel metric"><span>签到数</span><strong>{{ stats.checkInCount }}</strong><small>已签到与已完成</small></section>
    <section class="panel metric"><span>超时数</span><strong>{{ stats.expiredCount }}</strong><small>到期未签到</small></section>
    <section class="panel metric"><span>签到率</span><strong>{{ stats.checkInRate === null ? '—' : (stats.checkInRate * 100).toFixed(1) + '%' }}</strong><small>{{ stats.checkInRate === null ? '暂无可统计记录' : '签到数 ÷（签到数 + 超时数）' }}</small></section>
  </div>
  <section class="panel">
    <header class="panel-heading"><h2>预约明细</h2></header>
    <div v-if="result?.content.length" class="table-scroll">
      <table>
        <thead><tr><th>学生</th><th>自习室 / 座位</th><th>自习日期 / 时段</th><th>预约时间</th><th>状态</th></tr></thead>
        <tbody><tr v-for="row in result.content" :key="row.id">
          <td><strong>{{ row.studentName }}</strong><small>{{ row.username }}</small></td>
          <td>{{ row.roomName }}<small>{{ row.seatCode }}</small></td>
          <td>{{ row.serviceDate }}<small>{{ row.slotLabel }}</small></td>
          <td>{{ dateTime(row.createdAt) }}</td>
          <td><span class="badge" :data-status="row.status">{{ statuses[row.status] }}</span></td>
        </tr></tbody>
      </table>
    </div>
    <div v-else class="empty"><Icon name="chart" :size="28" /><p>{{ busy ? '正在查询…' : '暂无预约记录' }}</p></div>
    <Pager :result="result" :disabled="busy" @change="load($event)" />
  </section>
</template>
