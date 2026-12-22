<script setup>
import { onUnmounted, ref, watch } from 'vue'
import { messageOf, request } from '../api.js'
import { dateTime, statuses } from '../format.js'
import Icon from '../components/Icon.vue'
import Pager from '../components/Pager.vue'

const status = ref('')
const page = ref(0)
const result = ref(null)
const busy = ref(false)
const acting = ref(null)
const cancelling = ref(null)
const error = ref('')
const notice = ref('')
let controller

async function load({ quiet = false } = {}) {
  if (quiet && (busy.value || acting.value)) return
  controller?.abort()
  const current = new AbortController()
  controller = current
  if (!quiet) busy.value = true
  try {
    result.value = await request('get', '/reservations/me', {
      params: { page: page.value, status: status.value || undefined }, signal: current.signal,
    })
  } catch (failure) {
    if (!current.signal.aborted && !quiet) error.value = messageOf(failure)
  } finally {
    if (!current.signal.aborted) busy.value = false
  }
}

async function action(id, operation) {
  acting.value = id
  cancelling.value = null
  error.value = ''
  notice.value = ''
  try {
    await request('post', `/reservations/${id}/${operation}`)
    notice.value = operation === 'check-in' ? '签到成功，座位将保留至时段结束。' : '预约已取消，座位已释放。'
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    acting.value = null
    await load()
    if (!result.value?.content.length && page.value > 0) page.value--
  }
}

watch([status, page], () => load(), { immediate: true })
const timer = setInterval(() => load({ quiet: true }), 15000)
onUnmounted(() => { clearInterval(timer); controller?.abort() })
</script>

<template>
  <header class="page-title"><h1>我的预约</h1><p>查看签到时间和预约历史。</p></header>
  <section class="panel">
    <header class="panel-heading">
      <label class="inline-label">状态
        <select v-model="status" @change="page = 0">
          <option value="">全部状态</option>
          <option v-for="(label, key) in statuses" :key="key" :value="key">{{ label }}</option>
        </select>
      </label>
      <button type="button" class="secondary" :disabled="busy" @click="error = ''; load()"><Icon name="refresh" :size="16" /> 刷新</button>
    </header>
    <p v-if="error" class="notice error" role="alert">{{ error }}</p>
    <p v-if="notice" class="notice success" role="status">{{ notice }}</p>
    <div class="table-scroll" v-if="result?.content.length">
      <table>
        <thead><tr><th>自习室 / 座位</th><th>自习日期 / 时段</th><th>签到窗口</th><th>状态</th><th>操作</th></tr></thead>
        <tbody>
          <tr v-for="row in result.content" :key="row.id">
            <td><strong>{{ row.roomName }}</strong><small>{{ row.seatCode }}</small></td>
            <td>{{ row.serviceDate }}<small>{{ row.slotLabel }}</small></td>
            <td>{{ dateTime(row.checkInOpensAt) }}<small>截止 {{ dateTime(row.checkInDeadline) }}</small></td>
            <td><span class="badge" :data-status="row.status">{{ statuses[row.status] }}</span>
              <small v-if="row.checkedInAt">已签到 {{ dateTime(row.checkedInAt) }}</small></td>
            <td><div v-if="cancelling === row.id" class="row-actions">
                  <button type="button" class="danger" @click="action(row.id, 'cancel')">确认取消</button>
                  <button type="button" class="secondary" @click="cancelling = null">返回</button>
                </div>
                <div v-else class="row-actions">
                  <button v-if="row.canCheckIn" type="button" class="primary" :disabled="acting !== null" @click="action(row.id, 'check-in')">签到</button>
                  <button v-if="row.canCancel" type="button" class="secondary" :disabled="acting !== null" @click="cancelling = row.id">取消</button>
                  <span v-if="!row.canCheckIn && !row.canCancel" class="muted">—</span>
                </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-else class="empty"><Icon name="calendar" :size="28" /><p>{{ busy ? '正在加载…' : '暂无预约记录' }}</p></div>
    <Pager :result="result" :disabled="busy" @change="page = $event" />
  </section>
</template>
