import { createRouter, createWebHistory } from 'vue-router'
import { restoreSession, session } from './api.js'
import Login from './views/Login.vue'
import Booking from './views/Booking.vue'
import MyReservations from './views/MyReservations.vue'
import Rooms from './views/Rooms.vue'
import Schedule from './views/Schedule.vue'
import Statistics from './views/Statistics.vue'

export function home(role) {
  return role === 'ADMIN' ? '/admin/rooms' : '/booking'
}

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/login', component: Login },
    { path: '/booking', component: Booking, meta: { role: 'STUDENT' } },
    { path: '/reservations', component: MyReservations, meta: { role: 'STUDENT' } },
    { path: '/admin/rooms', component: Rooms, meta: { role: 'ADMIN' } },
    { path: '/admin/schedule', component: Schedule, meta: { role: 'ADMIN' } },
    { path: '/admin/statistics', component: Statistics, meta: { role: 'ADMIN' } },
    { path: '/:pathMatch(.*)*', redirect: '/booking' },
  ],
})

router.beforeEach(async to => {
  await restoreSession()
  if (!session.user) return to.path === '/login' ? true : '/login'
  if (to.meta.role !== session.user.role) return home(session.user.role)
  return true
})

window.addEventListener('session-expired', () => router.replace('/login'))

export default router
