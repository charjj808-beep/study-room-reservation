<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { messageOf, request } from '../api.js'
import Icon from '../components/Icon.vue'
import SeatGrid from '../components/SeatGrid.vue'

const rooms = ref([])
const roomId = ref(null)
const room = computed(() => rooms.value.find(item => item.id === roomId.value))
const seats = ref([])
const seatId = ref(null)
const seat = computed(() => seats.value.find(item => item.id === seatId.value))
const roomForm = ref(null)
const seatForm = ref(null)
const busy = ref(false)
const loadingSeats = ref(false)
const error = ref('')
const notice = ref('')

async function loadRooms() {
  rooms.value = await request('get', '/admin/rooms')
  roomId.value ??= rooms.value[0]?.id ?? null
}

async function loadSeats(id, signal) {
  seats.value = await request('get', `/admin/rooms/${id}/seats`, { signal })
}

onMounted(() => loadRooms().catch(failure => { error.value = messageOf(failure) }))
watch(roomId, async (id, _, onCleanup) => {
  const controller = new AbortController()
  onCleanup(() => controller.abort())
  seats.value = []
  seatId.value = null
  seatForm.value = null
  roomForm.value = null
  if (!id) return
  loadingSeats.value = true
  try {
    await loadSeats(id, controller.signal)
  } catch (failure) {
    if (!controller.signal.aborted) error.value = messageOf(failure)
  } finally {
    if (!controller.signal.aborted) loadingSeats.value = false
  }
})

function editRoom(existing) {
  seatForm.value = null
  roomForm.value = reactive(existing
    ? { id: room.value.id, name: room.value.name, location: room.value.location, enabled: room.value.enabled }
    : { roomCode: '', name: '', location: '' })
}

function editSeat(existing) {
  roomForm.value = null
  seatForm.value = reactive(existing
    ? { id: seat.value.id, seatCode: seat.value.seatCode, rowNo: seat.value.rowNo, columnNo: seat.value.columnNo, enabled: seat.value.enabled }
    : { seatCode: '', rowNo: 1, columnNo: 1 })
}

async function save(kind) {
  busy.value = true
  error.value = ''
  notice.value = ''
  try {
    if (kind === 'room') {
      const { id, ...data } = roomForm.value
      const updated = await request(id ? 'patch' : 'post', id ? `/admin/rooms/${id}` : '/admin/rooms', { data })
      roomForm.value = null
      await loadRooms()
      roomId.value = updated.id
    } else {
      const { id, ...data } = seatForm.value
      const updated = await request(id ? 'patch' : 'post', id ? `/admin/seats/${id}` : `/admin/rooms/${roomId.value}/seats`, { data })
      seatForm.value = null
      await loadSeats(roomId.value)
      seatId.value = updated.id
    }
    notice.value = '已保存'
  } catch (failure) {
    error.value = messageOf(failure)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <header class="page-title"><h1>自习室管理</h1><p>维护房间资料、座位网格和启用状态。</p></header>
  <p v-if="error" class="notice error" role="alert">{{ error }}</p>
  <p v-if="notice" class="notice success" role="status">{{ notice }}</p>

  <div class="management-board">
    <section class="panel room-list">
      <header class="panel-heading"><h2>自习室</h2><button type="button" class="secondary" :disabled="busy" @click="editRoom(false)"><Icon name="plus" :size="16" /> 新增</button></header>
      <button v-for="item in rooms" :key="item.id" type="button" class="room-option" :class="{ chosen: item.id === roomId }"
              :aria-pressed="item.id === roomId" :disabled="busy"
              @click="roomId = item.id; error = ''; notice = ''">
        <Icon name="room" /><span><strong>{{ item.name }}</strong><small>{{ item.roomCode }} · {{ item.enabled ? '启用' : '停用' }}</small></span>
      </button>
      <p v-if="!rooms.length" class="muted">暂无自习室</p>
    </section>

    <section class="panel">
      <header class="panel-heading">
        <div><h2>{{ room?.name || '座位网格' }}</h2><p v-if="room">{{ room.location }}</p></div>
        <div v-if="room" class="row-actions">
          <button type="button" class="secondary" :disabled="busy" @click="editRoom(true)"><Icon name="edit" :size="16" /> 编辑房间</button>
          <button type="button" class="primary" :disabled="busy" @click="editSeat(false)"><Icon name="plus" :size="16" /> 新增座位</button>
        </div>
      </header>
      <div v-if="seats.length" class="legend"><span><i class="available-key"></i>启用</span><span><i class="unavailable-key"></i>停用</span></div>
      <SeatGrid v-if="seats.length" v-model="seatId" :seats="seats" admin :disabled="busy" />
      <div v-else class="empty"><Icon name="seat" :size="28" /><p>{{ loadingSeats ? '正在加载…' : '暂无座位' }}</p></div>
      <div v-if="seat" class="seat-selection"><span>{{ seat.seatCode }} · 第 {{ seat.rowNo }} 行，第 {{ seat.columnNo }} 列</span>
        <button type="button" class="secondary" :disabled="busy" @click="editSeat(true)">编辑座位</button></div>
    </section>
  </div>

  <form v-if="roomForm" class="panel editor" @submit.prevent="save('room')">
    <h2>{{ roomForm.id ? '编辑自习室' : '新增自习室' }}</h2>
    <div class="form-grid">
      <label v-if="!roomForm.id">房间编号<input v-model.trim="roomForm.roomCode" maxlength="32" required></label>
      <label>房间名称<input v-model.trim="roomForm.name" maxlength="80" required></label>
      <label>位置<input v-model.trim="roomForm.location" maxlength="120" required></label>
      <label v-if="roomForm.id">状态<select v-model="roomForm.enabled"><option :value="true">启用</option><option :value="false">停用</option></select></label>
    </div>
    <div class="row-actions"><button class="primary" :disabled="busy">保存</button><button type="button" class="secondary" :disabled="busy" @click="roomForm = null">取消</button></div>
  </form>

  <form v-if="seatForm" class="panel editor" @submit.prevent="save('seat')">
    <h2>{{ seatForm.id ? '编辑座位' : '新增座位' }}</h2>
    <div class="form-grid">
      <label>座位编号<input v-model.trim="seatForm.seatCode" maxlength="32" required></label>
      <label>行<input v-model.number="seatForm.rowNo" type="number" min="1" max="20" required></label>
      <label>列<input v-model.number="seatForm.columnNo" type="number" min="1" max="20" required></label>
      <label v-if="seatForm.id">状态<select v-model="seatForm.enabled"><option :value="true">启用</option><option :value="false">停用</option></select></label>
    </div>
    <div class="row-actions"><button class="primary" :disabled="busy">保存</button><button type="button" class="secondary" :disabled="busy" @click="seatForm = null">取消</button></div>
  </form>
</template>
