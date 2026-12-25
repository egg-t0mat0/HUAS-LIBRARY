<script setup>
import { onMounted, ref } from 'vue'
import { api } from '../api'

const rows = ref([])
const filters = ref({ areas: [], seatTypes: [] })
const editingId = ref(null)
const busy = ref(false)
const error = ref('')
const success = ref('')
const days = [{ value: 1, label: '周一' }, { value: 2, label: '周二' }, { value: 3, label: '周三' }, { value: 4, label: '周四' }, { value: 5, label: '周五' }, { value: 6, label: '周六' }, { value: 7, label: '周日' }]

function blank() {
  return { name: '', areaId: '', seatType: '', startTime: '08:00', endTime: '10:00', daysOfWeek: [1, 2, 3, 4, 5, 6, 7], enabled: true }
}
const form = ref(blank())

async function load() {
  error.value = ''
  try { rows.value = await api('/admin/hot-periods') } catch (e) { error.value = e.message }
}
function edit(row) {
  editingId.value = row.id
  form.value = { name: row.name, areaId: row.areaId ?? '', seatType: row.seatType ?? '', startTime: row.startTime?.slice(0, 5) || '08:00', endTime: row.endTime?.slice(0, 5) || '10:00', daysOfWeek: [...row.daysOfWeek], enabled: row.enabled }
  success.value = ''
  window.scrollTo({ top: 0, behavior: 'smooth' })
}
function cancelEdit() { editingId.value = null; form.value = blank(); error.value = '' }
function toggleDay(day) {
  const i = form.value.daysOfWeek.indexOf(day)
  if (i >= 0) form.value.daysOfWeek.splice(i, 1)
  else form.value.daysOfWeek.push(day)
}
async function save() {
  error.value = ''; success.value = ''
  if (!form.value.name.trim()) { error.value = '请填写时段名称'; return }
  if (!form.value.daysOfWeek.length) { error.value = '至少选择一个生效星期'; return }
  if (form.value.startTime >= form.value.endTime) { error.value = '开始时间必须早于结束时间'; return }
  busy.value = true
  const body = {
    name: form.value.name.trim(), areaId: form.value.areaId === '' ? null : Number(form.value.areaId),
    seatType: form.value.seatType || null, startTime: form.value.startTime + ':00', endTime: form.value.endTime + ':00',
    daysOfWeek: [...form.value.daysOfWeek].sort((a, b) => a - b), enabled: form.value.enabled
  }
  try {
    if (editingId.value) await api(`/admin/hot-periods/${editingId.value}`, { method: 'PUT', body })
    else await api('/admin/hot-periods', { method: 'POST', body })
    success.value = editingId.value ? '热门时段已更新。新成立的预约会立即按新规则判断资格。' : '热门时段已新增。'
    editingId.value = null; form.value = blank()
    await load()
  } catch (e) { error.value = e.message } finally { busy.value = false }
}
async function remove(row) {
  if (!window.confirm(`确定删除热门时段“${row.name}”吗？`)) return
  try { await api(`/admin/hot-periods/${row.id}`, { method: 'DELETE' }); success.value = '已删除'; await load() } catch (e) { error.value = e.message }
}
function dayText(ds) { return ds.map(d => days.find(x => x.value === d)?.label || d).join('、') }
onMounted(async () => {
  try { filters.value = await api('/seats/filters') } catch (e) { error.value = e.message }
  await load()
})
</script>

<template>
  <div class="two-col">
    <div class="card">
      <div class="section-head"><div><div class="eyebrow teal">HOT WINDOWS</div><h2>{{ editingId ? '编辑热门时段' : '新增热门时段' }}</h2></div><span v-if="editingId" class="pill pill-warn">正在编辑 #{{ editingId }}</span></div>
      <p class="muted small">按 Q-24 B：可针对全部座位，或按“阅览区 / 座位类型 + 时间段”设置。信用分低于门槛的学生不能预约与热门时段重叠的预约。</p>
      <div v-if="error" class="alert-error">{{ error }}</div>
      <label class="form-label">时段名称</label>
      <input v-model="form.name" class="input" placeholder="例如：考试周晚间高峰" maxlength="80" />
      <div class="form-grid-2">
        <div><label class="form-label">阅览区（留空=全部）</label><select v-model="form.areaId" class="input"><option value="">全部阅览区</option><option v-for="a in filters.areas" :key="a.id" :value="a.id">{{ a.floor }}F · {{ a.name }}</option></select></div>
        <div><label class="form-label">座位类型（留空=全部）</label><select v-model="form.seatType" class="input"><option value="">全部类型</option><option v-for="t in filters.seatTypes" :key="t" :value="t">{{ t }}</option></select></div>
      </div>
      <div class="form-grid-2">
        <div><label class="form-label">开始时间</label><input v-model="form.startTime" type="time" class="input" /></div>
        <div><label class="form-label">结束时间</label><input v-model="form.endTime" type="time" class="input" /></div>
      </div>
      <label class="form-label">生效星期</label>
      <div class="day-chips"><button v-for="d in days" :key="d.value" type="button" class="day-chip" :class="{ active: form.daysOfWeek.includes(d.value) }" @click="toggleDay(d.value)">{{ d.label }}</button></div>
      <label class="check-line"><input type="checkbox" v-model="form.enabled" /> 启用这个热门时段</label>
      <div class="form-actions"><button class="btn btn-primary" :disabled="busy" @click="save">{{ busy ? '保存中…' : editingId ? '保存修改' : '新增时段' }}</button><button v-if="editingId" class="btn btn-ghost" @click="cancelEdit">取消编辑</button></div>
    </div>
    <div class="card">
      <div class="section-head"><div><div class="eyebrow teal">CURRENT RULES</div><h2>当前热门时段</h2></div><span class="count-badge">{{ rows.length }} 条</span></div>
      <div v-if="success" class="alert-success">{{ success }}</div>
      <div v-if="!rows.length" class="empty-block">还没有配置热门时段。</div>
      <div v-for="r in rows" :key="r.id" class="rule-card" :class="{ disabled: !r.enabled }">
        <div class="rule-top"><b>{{ r.name }}</b><span class="status-badge" :class="r.enabled ? 'st-AVAILABLE' : 'st-MAINTENANCE'">{{ r.enabled ? '已启用' : '已停用' }}</span></div>
        <div class="rule-time">{{ r.startTime?.slice(0,5) }} – {{ r.endTime?.slice(0,5) }}</div>
        <div class="rule-meta"><span>{{ r.areaName || '全部阅览区' }}</span><span>{{ r.seatType || '全部座位类型' }}</span><span>{{ dayText(r.daysOfWeek) }}</span></div>
        <div class="rule-actions"><button class="link-btn" @click="edit(r)">编辑</button><button class="link-btn danger-link" @click="remove(r)">删除</button></div>
      </div>
      <div class="tip-line">提示：初始有两条“演示数据”早/晚高峰，老师验收时可按实际规则修改或删除。</div>
    </div>
  </div>
</template>
