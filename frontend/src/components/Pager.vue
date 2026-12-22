<script setup>
defineProps({ result: Object, disabled: Boolean })
defineEmits(['change'])
</script>

<template>
  <div v-if="result?.totalElements" class="pager">
    <span>共 {{ result.totalElements }} 条 · 第 {{ result.page + 1 }} / {{ result.totalPages }} 页</span>
    <div>
      <button type="button" class="secondary" :disabled="disabled || result.page === 0" @click="$emit('change', result.page - 1)">上一页</button>
      <button type="button" class="secondary" :disabled="disabled || result.page + 1 >= result.totalPages" @click="$emit('change', result.page + 1)">下一页</button>
    </div>
  </div>
</template>
