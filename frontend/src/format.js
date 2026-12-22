export const statuses = {
  PENDING: '待签到',
  CHECKED_IN: '已签到',
  CANCELLED: '已取消',
  EXPIRED: '已超时',
  COMPLETED: '已完成',
}

export function businessDate(offset = 0) {
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(new Date())
  const date = new Date(today + 'T00:00:00+08:00')
  date.setUTCDate(date.getUTCDate() + offset)
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Shanghai' }).format(date)
}

export function weekday(date) {
  return new Intl.DateTimeFormat('zh-CN', { timeZone: 'Asia/Shanghai', weekday: 'short' })
    .format(new Date(date + 'T00:00:00+08:00'))
}

export const time = value => value?.slice(0, 5) || ''
export const dateTime = value => value ? value.replace('T', ' ').slice(0, 16) : '—'
