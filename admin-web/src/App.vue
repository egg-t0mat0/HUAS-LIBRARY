<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api, authState, clearSession, fmtDateTime } from './api'

const route = useRoute()
const router = useRouter()
const isPublic = computed(() => route.meta.public === true)
const navOpen = ref(false)
const message = ref('')

const menus = [
  { path: '/dashboard', icon: '◈', label: '运行看板' },
  { path: '/seats', icon: '▦', label: '巡查座位' },
  { path: '/announcements', icon: '✎', label: '发布公告' },
  { path: '/student-credit', icon: '✦', label: '学生信用' },
  { path: '/credit-appeals', icon: '⚖', label: '信用申诉' },
  { path: '/reviews', icon: '⌁', label: '离线复核' },
  { path: '/hot-periods', icon: '◷', label: '热门时段' },
  { path: '/config', icon: '⚙', label: '业务参数' },
  { path: '/reports', icon: '▤', label: '使用统计' },
  { path: '/logs', icon: '☰', label: '操作日志' }
]

async function logout() {
  try { await api('/auth/logout', { method: 'POST' }) } catch (e) { /* token may be expired */ }
  clearSession()
  router.push('/login')
}
</script>

<template>
  <div v-if="isPublic" class="public-shell">
    <router-view />
  </div>
  <div v-else class="app-shell">
    <aside class="sidebar" :class="{ open: navOpen }">
      <div class="brand">
        <div class="brand-mark">座</div>
        <div>
          <div class="brand-name">座位管家</div>
          <div class="brand-sub">LIBRARY SEAT CONTROL</div>
        </div>
      </div>
      <div class="side-label">管理后台</div>
      <nav class="nav-list">
        <router-link v-for="m in menus" :key="m.path" :to="m.path" class="nav-item" @click="navOpen = false">
          <span class="nav-icon">{{ m.icon }}</span><span>{{ m.label }}</span>
        </router-link>
      </nav>
      <div class="side-foot">
        <div class="signed-name">{{ authState?.name }}</div>
        <div class="signed-role">图书馆管理员 · {{ authState?.username }}</div>
        <button class="btn btn-ghost btn-small" @click="logout">退出登录</button>
      </div>
    </aside>
    <div class="mobile-trigger" @click="navOpen = !navOpen">☰</div>
    <main class="main">
      <header class="topbar">
        <div>
          <div class="crumb">座位管家 / 管理后台</div>
          <h1>{{ route.meta.title || '管理后台' }}</h1>
        </div>
        <div class="topbar-right">
          <span class="live-dot"></span>
          <span>本地演示环境</span>
          <span class="sep">·</span>
          <span>{{ fmtDateTime(new Date()) }}</span>
        </div>
      </header>
      <div class="content"><router-view /></div>
    </main>
  </div>
</template>
