import { ref } from 'vue'

export const authState = ref(JSON.parse(localStorage.getItem('seat_guard_admin_user') || 'null'))

export function saveSession(token, user) {
  localStorage.setItem('seat_guard_admin_token', token)
  localStorage.setItem('seat_guard_admin_user', JSON.stringify(user))
  authState.value = user
}

export function clearSession() {
  localStorage.removeItem('seat_guard_admin_token')
  localStorage.removeItem('seat_guard_admin_user')
  authState.value = null
}

export function token() {
  return localStorage.getItem('seat_guard_admin_token')
}

export async function api(path, options = {}) {
  const { method = 'GET', body, raw = false } = options
  const headers = {}
  const t = token()
  if (t) headers.Authorization = `Bearer ${t}`
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  let response
  try {
    response = await fetch('/api' + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
  } catch (e) {
    throw new Error('无法连接后端服务，请确认后端已在 8080 端口运行')
  }
  if (response.status === 401) {
    clearSession()
    if (!location.hash.startsWith('#/login')) location.hash = '#/login'
  }
  if (!response.ok) {
    let message = `请求失败（${response.status}）`
    try {
      const data = await response.json()
      if (data.message) message = data.message
    } catch (e) { /* ignore non-json errors */ }
    throw new Error(message)
  }
  if (raw) return response
  if (response.status === 204) return null
  return response.json()
}

export function fmtTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return String(value).replace('T', ' ')
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getMonth() + 1}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

export function fmtDateTime(value) {
  if (!value) return '—'
  let d
  if (value instanceof Date) d = value
  else {
    const str = String(value)
    d = new Date(str)
    if (Number.isNaN(d.getTime())) return str.replace('T', ' ').slice(0, 19)
  }
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

export async function download(path, filename) {
  const response = await api(path, { raw: true })
  const blob = await response.blob()
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
