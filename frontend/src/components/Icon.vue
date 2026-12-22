<script setup>
defineProps({ name: String, size: { type: Number, default: 20 } })
const paths = {
  logo: 'M4 3h7a3 3 0 0 1 3 3v15a4 4 0 0 0-4-4H4V3Zm16 0h-6m6 0v14h-2a4 4 0 0 0-4 4',
  grid: 'M3 3h7v7H3zM14 3h7v7h-7zM14 14h7v7h-7zM3 14h7v7H3z',
  calendar: 'M3 6h18v15H3zM7 3v6m10-6v6M3 11h18',
  room: 'M3 21h18M5 21V7l7-4 7 4v14m-9 0v-7h4v7',
  chart: 'M4 3v17h17M8 15v-3m5 3V8m5 7V5',
  logout: 'M10 17l5-5-5-5m5 5H3m11-9h6v18h-6',
  seat: 'M6 15V9a3 3 0 0 1 3-3h6a3 3 0 0 1 3 3v6m-14 0h16v4H4zm2 4v2m12-2v2',
  pin: 'M20 10c0 6-8 11-8 11S4 16 4 10a8 8 0 1 1 16 0Zm-8 2a2 2 0 1 0 0-4 2 2 0 0 0 0 4Z',
  clock: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0Zm-9-4v4l3 2',
  arrow: 'M5 12h14m-6-6 6 6-6 6',
  refresh: 'M20 7v5h-5M4 17v-5h5m10-1A7 7 0 0 0 7 7m-2 6a7 7 0 0 0 12 4',
  check: 'm5 12 5 5L20 7',
  lock: 'M5 10h14v11H5zM8 10V7a4 4 0 1 1 8 0v3',
  plus: 'M12 5v14M5 12h14',
  edit: 'm4 16-1 5 5-1L20 8l-4-4Z M13 7l4 4',
}
</script>

<template>
  <svg :width="size" :height="size" viewBox="0 0 24 24" fill="none" stroke="currentColor"
       stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path :d="paths[name]" />
  </svg>
</template>
