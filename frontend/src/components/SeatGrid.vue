<script setup>
import { computed } from 'vue'
import Icon from './Icon.vue'

const props = defineProps({ seats: { type: Array, required: true }, modelValue: Number, admin: Boolean, disabled: Boolean })
const emit = defineEmits(['update:modelValue'])
const columns = computed(() => Math.max(1, ...props.seats.map(seat => seat.columnNo)))
</script>

<template>
  <div class="grid-scroll">
    <div class="seat-grid" :style="{ '--columns': columns }">
      <button v-for="seat in seats" :key="seat.id" type="button" class="seat"
              :class="{ unavailable: admin ? !seat.enabled : !seat.available, selected: modelValue === seat.id }"
              :style="{ gridRow: seat.rowNo, gridColumn: seat.columnNo }"
              :title="seat.seatCode + ' · ' + (admin ? (seat.enabled ? '启用' : '已停用') : (seat.available ? '可预约' : '不可预约'))"
              :aria-label="seat.seatCode + ' ' + (admin ? (seat.enabled ? '启用' : '已停用') : (seat.available ? '可预约' : '不可预约'))"
              :aria-pressed="modelValue === seat.id"
              :disabled="disabled || (!admin && !seat.available)"
              @click="emit('update:modelValue', seat.id)">
        <Icon :name="modelValue === seat.id ? 'check' : (admin ? !seat.enabled : !seat.available) ? 'lock' : 'seat'" :size="19" />
        {{ seat.seatCode }}
      </button>
    </div>
  </div>
</template>
