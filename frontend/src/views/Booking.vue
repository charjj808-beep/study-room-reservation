<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { messageOf, request } from '../api.js'
import { businessDate, dateTime, weekday } from '../format.js'
import Icon from '../components/Icon.vue'
import SeatGrid from '../components/SeatGrid.vue'

const dates = Array.from({ length: 7 }, (_, offset) => businessDate(offset))
const rooms = ref([])
const roomId = ref(null)
const date = ref(dates[0])
const slots = ref([])
const slotId = ref(null)
const seats = ref([])
const seatId = ref(null)
const refresh = ref(0)
const loadingRooms = ref(true)
const loadingSlots = ref(false)
const loadingSeats = ref(false)
const sending = ref(false)
const error = ref('')
const result = ref(null)
const room = computed(() => rooms.value.find(item => item.id === roomId.value))
const slot = computed(() => slots.value.find(item => item.id === slotId.value))
const seat = computed(() => seats.value.find(item => item.id === seatId.value))
const available = computed(() => seats.value.filter(item => item.available).length)

onMounted(async () => {
  try {
    rooms.value = await request('get', '/rooms')
    roomId.value = rooms.value[0]?.id ?? null
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    loadingRooms.value = false
  }
})

watch([roomId, date], async ([id, value], _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  slots.value = []
  slotId.value = null
  error.value = ''
  result.value = null
  if (!id) return
  loadingSlots.value = true
  try {
    slots.value = await request('get', `/rooms/${id}/open-slots`, { params: { date: value }, signal: controller.signal })
    slotId.value = (slots.value.find(item => item.bookable) || slots.value[0])?.id ?? null
  } catch (failure) {
    if (!controller.signal.aborted) error.value = messageOf(failure)
  } finally {
    if (!controller.signal.aborted) loadingSlots.value = false
  }
})

watch([slotId, refresh], async ([id, version], [previousId, previousVersion], onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  seatId.value = null
  seats.value = []
  if (id !== previousId && version === previousVersion) result.value = null
  if (!id) {
    loadingSeats.value = false
    return
  }
  loadingSeats.value = true
  try {
    seats.value = await request('get', `/open-slots/${id}/seats`, { signal: controller.signal })
  } catch (failure) {
    if (!controller.signal.aborted) error.value = messageOf(failure)
  } finally {
    if (!controller.signal.aborted) loadingSeats.value = false
  }
})

async function reserve() {
  sending.value = true
  error.value = ''
  result.value = null
  try {
    result.value = await request('post', '/reservations', { data: { openSlotId: slotId.value, seatId: seatId.value } })
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    refresh.value++
    sending.value = false
  }
}
</script>

<template>
  <header class="page-title"><h1>预约座位</h1><p>选择自习室、日期和时段，再从座位图选位。</p></header>
  <section class="panel booking-filters" aria-label="预约条件">
    <label class="room-select">自习室
      <select v-model="roomId" :disabled="sending || loadingRooms">
        <option v-if="!rooms.length" :value="null">{{ loadingRooms ? '正在加载…' : '暂无启用自习室' }}</option>
        <option v-for="item in rooms" :key="item.id" :value="item.id">{{ item.name }} · {{ item.roomCode }}</option>
      </select>
    </label>
    <div>
      <span class="label-text">预约日期</span>
      <div class="date-strip">
        <button v-for="(day, index) in dates" :key="day" type="button" class="date-chip"
                :class="{ chosen: day === date }" :aria-pressed="day === date" :disabled="sending" @click="date = day">
          <span>{{ index === 0 ? '今天' : weekday(day) }}</span><strong>{{ day.slice(5).replace('-', '/') }}</strong>
        </button>
      </div>
    </div>
    <div class="slot-filter">
      <span class="label-text">开放时段</span>
      <div v-if="slots.length" class="slot-list">
        <button v-for="item in slots" :key="item.id" type="button" class="slot-chip" :class="{ chosen: item.id === slotId }"
                :aria-pressed="item.id === slotId" :disabled="sending" @click="slotId = item.id">
          {{ item.label }}<small v-if="!item.bookable">已截止</small>
        </button>
      </div>
      <p v-else class="muted">{{ loadingSlots ? '正在加载时段…' : '该日期暂无开放时段' }}</p>
    </div>
  </section>

  <p v-if="error" class="notice error" role="alert">{{ error }}</p>
  <p v-if="result" class="notice success" role="status">
    已预约 {{ result.seatCode }}。签到窗口 {{ dateTime(result.checkInOpensAt) }} 至 {{ dateTime(result.checkInDeadline) }}。
    <RouterLink to="/reservations">查看我的预约</RouterLink>
  </p>

  <div class="booking-board">
    <section class="panel seat-panel">
      <header class="panel-heading">
        <div><h2>座位图</h2><p v-if="room"><Icon name="pin" :size="15" /> {{ room.location }}</p></div>
        <button type="button" class="secondary" :disabled="!slotId || sending || loadingSeats"
                @click="error = ''; refresh++"><Icon name="refresh" :size="16" /> 刷新</button>
      </header>
      <div v-if="seats.length" class="legend">
        <span><i class="available-key"></i>可约 {{ available }}</span>
        <span><i class="unavailable-key"></i>不可约 {{ seats.length - available }}</span>
        <span><i class="selected-key"></i>已选</span>
      </div>
      <SeatGrid v-if="seats.length" v-model="seatId" :seats="seats" :disabled="sending" />
      <div v-else class="empty"><Icon name="seat" :size="30" />
        <p>{{ loadingSeats ? '正在加载座位…' : slotId ? '此自习室暂无启用座位' : '选择开放时段后查看座位' }}</p>
      </div>
    </section>
    <aside class="panel summary">
      <h2>预约信息</h2>
      <dl>
        <div><dt>自习室</dt><dd>{{ room?.name || '—' }}</dd></div>
        <div><dt>日期</dt><dd>{{ date }}</dd></div>
        <div><dt>时段</dt><dd>{{ slot?.label || '—' }}</dd></div>
        <div><dt>座位</dt><dd class="seat-name">{{ seat?.seatCode || '尚未选择' }}</dd></div>
      </dl>
      <p class="tip"><Icon name="clock" :size="18" />开始前 10 分钟开放签到。提交后可在「我的预约」查看签到截止时间。</p>
      <button type="button" class="primary" :disabled="!seat?.available || sending" @click="reserve">
        {{ sending ? '正在提交…' : '确认预约' }} <Icon name="arrow" :size="18" />
      </button>
    </aside>
  </div>
</template>
