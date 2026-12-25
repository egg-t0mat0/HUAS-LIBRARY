<script setup>
import { onMounted, ref } from 'vue'
import { api, fmtDateTime } from '../api'

const rows = ref([])
const editingId = ref(null)
const form = ref({ title: '', content: '', published: true })
const busy = ref(false)
const error = ref('')
const success = ref('')

function reset() { editingId.value = null; form.value = { title: '', content: '', published: true }; error.value = '' }
function edit(row) {
  editingId.value = row.id
  form.value = { title: row.title, content: row.content, published: row.published }
  success.value = ''; window.scrollTo({ top: 0, behavior: 'smooth' })
}
async function load() {
  error.value = ''
  try { rows.value = await api('/admin/announcements') } catch (e) { error.value = e.message }
}
async function save() {
  error.value = ''; success.value = ''
  if (!form.value.title.trim()) { error.value = '请填写公告标题'; return }
  if (!form.value.content.trim()) { error.value = '请填写公告正文'; return }
  busy.value = true
  const body = { title: form.value.title.trim(), content: form.value.content.trim(), published: form.value.published }
  try {
    if (editingId.value) await api(`/admin/announcements/${editingId.value}`, { method: 'PUT', body })
    else await api('/admin/announcements', { method: 'POST', body })
    success.value = form.value.published ? '公告已保存并发布，学生端首页可看到。' : '草稿已保存（未发布）。'
    reset(); await load()
  } catch (e) { error.value = e.message } finally { busy.value = false }
}
async function remove(row) {
  if (!window.confirm(`确定删除公告“${row.title}”吗？`)) return
  try { await api(`/admin/announcements/${row.id}`, { method: 'DELETE' }); success.value = '公告已删除'; await load() } catch (e) { error.value = e.message }
}
async function togglePublished(row) {
  error.value = ''; success.value = ''
  try {
    await api(`/admin/announcements/${row.id}`, { method: 'PUT', body: { title: row.title, content: row.content, published: !row.published } })
    success.value = row.published ? '公告已撤回，不再对学生显示。' : '公告已发布，学生端首页可看到。'
    await load()
  } catch (e) { error.value = e.message }
}
onMounted(load)
</script>

<template>
  <div class="two-col announcement-cols">
    <div class="card">
      <div class="section-head"><div><div class="eyebrow teal">PUBLISH NOTICE</div><h2>{{ editingId ? '编辑公告' : '发布新公告' }}</h2></div><span v-if="editingId" class="pill pill-warn">正在编辑 #{{ editingId }}</span></div>
      <p class="muted small">公告保存并发布后，学生端“找座”首页会显示标题和正文。可先存为草稿，确认后再发布。</p>
      <div v-if="error" class="alert-error">{{ error }}</div>
      <label class="form-label">公告标题</label>
      <input v-model="form.title" class="input" maxlength="120" placeholder="例如：考试周开放时间提醒" />
      <label class="form-label">公告正文</label>
      <textarea v-model="form.content" class="input textarea" rows="8" maxlength="3000" placeholder="写给同学们看的内容，建议简短明确，说明对预约、签到或离座的要求。"></textarea>
      <label class="check-line"><input type="checkbox" v-model="form.published" /> 立即发布（不勾选则只保存草稿）</label>
      <div class="form-actions"><button class="btn btn-primary" :disabled="busy" @click="save">{{ busy ? '保存中…' : editingId ? '保存修改' : '发布公告' }}</button><button v-if="editingId" class="btn btn-ghost" @click="reset">取消编辑</button></div>
    </div>
    <div class="card">
      <div class="section-head"><div><div class="eyebrow teal">HISTORY</div><h2>已发布 / 草稿</h2></div><span class="count-badge">{{ rows.length }} 条</span></div>
      <div v-if="success" class="alert-success">{{ success }}</div>
      <div v-if="!rows.length" class="empty-block">还没有公告。左侧写一条，保存并发布后学生端首页就会显示。</div>
      <div v-for="r in rows" :key="r.id" class="announcement-row">
        <div class="rule-top"><b>{{ r.title }}</b><span class="status-badge" :class="r.published ? 'st-AVAILABLE' : 'st-MAINTENANCE'">{{ r.published ? '已发布' : '草稿/未发布' }}</span></div>
        <p class="announcement-content">{{ r.content }}</p>
        <div class="announcement-meta">{{ r.createdByName }} · {{ fmtDateTime(r.updatedAt) }}</div>
        <div class="rule-actions"><button class="link-btn" @click="edit(r)">编辑</button><button class="link-btn" @click="togglePublished(r)">{{ r.published ? '撤回' : '发布' }}</button><button class="link-btn danger-link" @click="remove(r)">删除</button></div>
      </div>
    </div>
  </div>
</template>
