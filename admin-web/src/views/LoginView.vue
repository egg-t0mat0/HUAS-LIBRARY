<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, saveSession } from '../api'

const router = useRouter()
const username = ref('admin')
const password = ref('Admin@123')
const loading = ref(false)
const error = ref('')

async function submit() {
  error.value = ''
  if (!username.value.trim() || !password.value) {
    error.value = '请输入账号和密码'
    return
  }
  loading.value = true
  try {
    const data = await api('/auth/login', { method: 'POST', body: { username: username.value.trim(), password: password.value } })
    if (data.user.role !== 'ADMIN') throw new Error('该账号不是管理员，请使用管理员账号登录')
    saveSession(data.token, data.user)
    router.push('/dashboard')
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-art">
      <div class="art-grid"></div>
      <div class="art-copy">
        <div class="eyebrow">SEAT STEWARD · 2026</div>
        <h1>让每一个座位<br><span>都被真实使用。</span></h1>
        <p>“座位管家”面向高校图书馆阅览室，<br>用扫码签到、自动释放和信用分，<br>把“谁约了”变成“谁真的在”。</p>
        <div class="art-chips"><span>320 个座位</span><span>3 个阅览区</span><span>本地演示</span></div>
      </div>
      <div class="art-seat">座</div>
    </div>
    <div class="login-panel">
      <div class="login-box">
        <div class="login-kicker">ADMINISTRATOR</div>
        <h2>管理员登录</h2>
        <p class="muted">使用本地模拟统一身份认证的管理员账号进入后台。</p>
        <form @submit.prevent="submit">
          <label>管理员账号</label>
          <input v-model="username" class="input" autocomplete="username" placeholder="请输入管理员账号" />
          <label>登录密码</label>
          <input v-model="password" class="input" type="password" autocomplete="current-password" placeholder="请输入密码" />
          <div v-if="error" class="alert-error">{{ error }}</div>
          <button class="btn btn-primary btn-block" :disabled="loading">{{ loading ? '登录中…' : '进入管理后台 →' }}</button>
        </form>
        <div class="demo-hint">
          <b>演示管理员账号</b>
          <span>账号 <code>admin</code> ／ 密码 <code>Admin@123</code></span>
          <small>本系统为本地演示模拟认证，不连接真实学校账号。</small>
        </div>
      </div>
    </div>
  </div>
</template>
