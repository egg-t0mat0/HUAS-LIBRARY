import { createApp } from 'vue'
import { createRouter, createWebHashHistory, createWebHistory } from 'vue-router'
import App from './App.vue'
import LoginView from './views/LoginView.vue'
import DashboardView from './views/DashboardView.vue'
import SeatsView from './views/SeatsView.vue'
import AnnouncementsView from './views/AnnouncementsView.vue'
import StudentCreditView from './views/StudentCreditView.vue'
import CreditAppealsView from './views/CreditAppealsView.vue'
import HotPeriodsView from './views/HotPeriodsView.vue'
import ConfigView from './views/ConfigView.vue'
import ReviewsView from './views/ReviewsView.vue'
import ReportsView from './views/ReportsView.vue'
import LogsView from './views/LogsView.vue'
import './style.css'

const router = createRouter({
  history: createWebHashHistory('/admin/'),
  routes: [
    { path: '/', redirect: '/dashboard' },
    { path: '/login', component: LoginView, meta: { public: true } },
    { path: '/dashboard', component: DashboardView, meta: { title: '运行看板' } },
    { path: '/seats', component: SeatsView, meta: { title: '巡查座位' } },
    { path: '/announcements', component: AnnouncementsView, meta: { title: '发布公告' } },
    { path: '/student-credit', component: StudentCreditView, meta: { title: '学生信用' } },
    { path: '/credit-appeals', component: CreditAppealsView, meta: { title: '信用申诉' } },
    { path: '/hot-periods', component: HotPeriodsView, meta: { title: '热门时段' } },
    { path: '/config', component: ConfigView, meta: { title: '业务参数' } },
    { path: '/reviews', component: ReviewsView, meta: { title: '离线复核' } },
    { path: '/reports', component: ReportsView, meta: { title: '使用统计' } },
    { path: '/logs', component: LogsView, meta: { title: '操作日志' } }
  ]
})

router.beforeEach((to) => {
  const token = localStorage.getItem('seat_guard_admin_token')
  if (!to.meta.public && !token) return '/login'
  if (to.path === '/login' && token) return '/dashboard'
  return true
})

createApp(App).use(router).mount('#app')
