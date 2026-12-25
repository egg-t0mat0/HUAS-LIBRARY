<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { api, fmtDateTime } from '../api'

const seats = ref([])
const filters = ref({ floors: [], areas: [], seatTypes: [] })
const query = reactive({ floor: '', areaId: '', type: '', status: '' })
const loading = ref(false)
const error = ref('')
const success = ref('')
const page = ref(1)
const pageSize = 20
const forceSeat = ref(null)
const forceReason = ref('')
const forceConfirmed = ref(false)
const forceBusy = ref(false)
const forceError = ref('')
const qrSeat = ref(null)
const qrUrl = ref('')
const maintenanceSeat = ref(null)
const maintenanceMode = ref(true)
const maintenanceReason = ref('')
const maintenanceBusy = ref(false)
const maintenanceError = ref('')

const statusLabels = {
  AVAILABLE: '可预约', RESERVED: '已预约', IN_USE: '使用中', TEMPORARY_LEAVE: '暂时离开', MAINTENANCE: '维修'
}
const totalPages = computed(() => Math.max(1, Math.ceil(seats.value.length / pageSize)))
const paged = computed(() => seats.value.slice((page.value - 1) * pageSize, page.value * pageSize))
const summary = computed(() => {
  const c = { AVAILABLE: 0, RESERVED: 0, IN_USE: 0, TEMPORARY_LEAVE: 0, MAINTENANCE: 0 }
  seats.value.forEach(s => { c[s.status] = (c[s.status] || 0) + 1 })
  return c
})
const forceReasonLength = computed(() => [...forceReason.value.trim()].length)
const forceCanSubmit = computed(() => forceConfirmed.value && forceReasonLength.value >= 10 && !forceBusy.value)

function qs() {
  const p = new URLSearchParams()
  Object.entries(query).forEach(([k, v]) => { if (v !== '' && v !== null) p.set(k, v) })
  const s = p.toString()
  return s ? `?${s}` : ''
}

async function load() {
  loading.value = true; error.value = ''
  try {
    seats.value = await api('/admin/seats' + qs())
    if (page.value > totalPages.value) page.value = totalPages.value
  } catch (e) { error.value = e.message } finally { loading.value = false }
}

async function resetFilters() {
  Object.assign(query, { floor: '', areaId: '', type: '', status: '' })
  page.value = 1
  await load()
}

function openForce(seat) {
  forceSeat.value = seat; forceReason.value = ''; forceConfirmed.value = false; forceError.value = ''
}
async function submitForce() {
  if (!forceCanSubmit.value) return
  forceBusy.value = true; forceError.value = ''
  try {
    await api(`/admin/reservations/${forceSeat.value.activeReservationId}/force-release`, {
      method: 'POST', body: { reason: forceReason.value.trim(), confirmed: true }
    })
    success.value = `已强制释放 ${forceSeat.value.seatCode}，操作已记入日志并通知被释放用户。`
    forceSeat.value = null
    await load()
  } catch (e) { forceError.value = e.message } finally { forceBusy.value = false }
}

async function openQr(seat) {
  if (qrUrl.value) URL.revokeObjectURL(qrUrl.value)
  qrSeat.value = seat
  qrUrl.value = ''
  try {
    const res = await api(`/admin/seats/${seat.seatId}/qr`, { raw: true })
    qrUrl.value = URL.createObjectURL(await res.blob())
  } catch (e) { error.value = e.message }
}
function closeQr() {
  if (qrUrl.value) URL.revokeObjectURL(qrUrl.value)
  qrUrl.value = ''; qrSeat.value = null
}
function openMaintenance(seat, mode) {
  maintenanceSeat.value = seat
  maintenanceMode.value = mode
  maintenanceReason.value = ''
  maintenanceError.value = ''
}
async function submitMaintenance() {
  if (!maintenanceSeat.value || maintenanceBusy.value) return
  if (!maintenanceReason.value.trim()) { maintenanceError.value = '请填写原因'; return }
  maintenanceBusy.value = true; maintenanceError.value = ''
  try {
    const res = await api(`/admin/seats/${maintenanceSeat.value.seatId}/maintenance`, { method: 'POST', body: { maintenance: maintenanceMode.value, reason: maintenanceReason.value.trim() } })
    success.value = maintenanceSeat.value.seatCode + '：' + res.message + '。已写入操作日志。'
    maintenanceSeat.value = null
    await load()
  } catch (e) { maintenanceError.value = e.message } finally { maintenanceBusy.value = false }
}
onMounted(async () => {
  try { filters.value = await api('/seats/filters') } catch (e) { error.value = e.message }
  await load()
})
onBeforeUnmount(closeQr)
watch(() => [query.floor, query.areaId, query.type, query.status], () => { page.value = 1; load() })
</script>

<template>
  <div>
    <div class="card intro-card">
      <div>
        <h2>巡查阅览室座位</h2>
        <p>查看任意区域的实时座位状态、预约人和签到时间。强制释放前请确认情况；操作必须填写不少于 10 个字的原因并二次确认。</p>
      </div>
      <div class="stat-strip">
        <div class="mini-stat"><b>{{ summary.AVAILABLE }}</b><span>可预约</span></div>
        <div class="mini-stat"><b>{{ summary.RESERVED }}</b><span>已预约</span></div>
        <div class="mini-stat"><b>{{ summary.IN_USE }}</b><span>使用中</span></div>
        <div class="mini-stat"><b>{{ summary.TEMPORARY_LEAVE }}</b><span>暂时离开</span></div>
        <div class="mini-stat"><b>{{ summary.MAINTENANCE }}</b><span>维修</span></div>
      </div>
    </div>

    <div class="card">
      <div class="filter-row">
        <div class="field"><label>楼层</label><select v-model="query.floor" class="input"><option value="">全部楼层</option><option v-for="f in filters.floors" :key="f" :value="f">{{ f }} 楼</option></select></div>
        <div class="field"><label>阅览区</label><select v-model="query.areaId" class="input"><option value="">全部区域</option><option v-for="a in filters.areas" :key="a.id" :value="a.id">{{ a.name }}</option></select></div>
        <div class="field"><label>座位类型</label><select v-model="query.type" class="input"><option value="">全部类型</option><option v-for="t in filters.seatTypes" :key="t" :value="t">{{ t }}</option></select></div>
        <div class="field"><label>实时状态</label><select v-model="query.status" class="input"><option value="">全部状态</option><option v-for="(label, key) in statusLabels" :key="key" :value="key">{{ label }}</option></select></div>
        <button class="btn btn-ghost" @click="resetFilters">清空筛选</button>
        <button class="btn btn-primary" @click="load">刷新</button>
      </div>
      <div v-if="error" class="alert-error">{{ error }}</div>
      <div v-if="success" class="alert-success">{{ success }}</div>
      <div class="result-meta">共 <b>{{ seats.length }}</b> 个座位 <span v-if="seats.length">· 第 {{ page }} / {{ totalPages }} 页，每页 {{ pageSize }} 个</span></div>
      <div class="table-wrap">
        <table class="data-table">
          <thead><tr><th>座位</th><th>阅览区</th><th>类型</th><th>状态</th><th>预约人</th><th>预约时段</th><th>签到时间</th><th>操作</th></tr></thead>
          <tbody>
            <tr v-if="loading"><td colspan="8" class="empty-cell">正在加载座位状态…</td></tr>
            <tr v-else-if="!paged.length"><td colspan="8" class="empty-cell">没有符合条件的座位</td></tr>
            <tr v-for="s in paged" :key="s.seatId" :class="{ 'row-dim': s.status === 'MAINTENANCE' }">
              <td><b class="mono">{{ s.seatCode }}</b></td>
              <td>{{ s.areaName }}<small class="sub">{{ s.floor }}F</small></td>
              <td><span class="pill pill-soft">{{ s.seatType }}</span></td>
              <td><span class="status-badge" :class="'st-' + s.status">{{ statusLabels[s.status] || s.status }}</span><small v-if="s.status === 'TEMPORARY_LEAVE' && s.leaveDeadline" class="sub">保留至 {{ fmtDateTime(s.leaveDeadline).slice(11,16) }}</small></td>
              <td><template v-if="s.holderName"><b>{{ s.holderName }}</b><small class="sub mono">{{ s.holderUsername }}</small></template><span v-else class="muted">—</span></td>
              <td><template v-if="s.startTime"><span class="mono">{{ fmtDateTime(s.startTime).slice(11,16) }}–{{ fmtDateTime(s.endTime).slice(11,16) }}</span></template><span v-else class="muted">—</span></td>
              <td><span class="mono">{{ s.checkinAt ? fmtDateTime(s.checkinAt).slice(11,16) : '—' }}</span></td>
              <td class="actions">
                <button class="link-btn" @click="openQr(s)">二维码</button>
                <button v-if="s.activeReservationId && (s.status === 'IN_USE' || s.status === 'TEMPORARY_LEAVE')" class="link-btn danger-link" @click="openForce(s)">强制释放</button>
                <button v-if="s.status === 'MAINTENANCE'" class="link-btn" @click="openMaintenance(s, false)">恢复可用</button>
                <button v-else-if="!s.activeReservationId" class="link-btn" @click="openMaintenance(s, true)">设为维修</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="totalPages > 1" class="pager">
        <button class="btn btn-ghost btn-small" :disabled="page <= 1" @click="page--">上一页</button>
        <span>第 <b>{{ page }}</b> / {{ totalPages }} 页</span>
        <button class="btn btn-ghost btn-small" :disabled="page >= totalPages" @click="page++">下一页</button>
      </div>
    </div>

    <div v-if="forceSeat" class="modal-mask" @click.self="forceSeat = null">
      <div class="modal-card">
        <div class="modal-kicker danger">高影响操作 · 二次确认</div>
        <h3>强制释放 {{ forceSeat.seatCode }}</h3>
        <div class="notice-box">
          当前状态：<b>{{ statusLabels[forceSeat.status] }}</b>；预约人：<b>{{ forceSeat.holderName }}（{{ forceSeat.holderUsername }}）</b>；
          时段 {{ fmtDateTime(forceSeat.startTime).slice(11,16) }}–{{ fmtDateTime(forceSeat.endTime).slice(11,16) }}。
        </div>
        <label class="form-label">强制释放原因 <span class="required">*</span>（不少于 10 个字，将写入审计日志并通知学生）</label>
        <textarea v-model="forceReason" class="input textarea" rows="4" placeholder="例如：现场核实该座位超过三十分钟无人返回且并非暂离状态，管理员二次确认后收回。"></textarea>
        <div class="char-count" :class="{ ok: forceReasonLength >= 10 }">当前 {{ forceReasonLength }} / 10 字</div>
        <label class="check-line"><input type="checkbox" v-model="forceConfirmed" /> 我已现场核实，并再次确认强制释放该座位（被释放用户 <b>不扣信用分</b>）。</label>
        <div v-if="forceError" class="alert-error">{{ forceError }}</div>
        <div class="modal-actions">
          <button class="btn btn-ghost" @click="forceSeat = null">先不释放</button>
          <button class="btn btn-danger" :disabled="!forceCanSubmit" @click="submitForce">{{ forceBusy ? '释放中…' : '确认强制释放' }}</button>
        </div>
      </div>
    </div>

    <div v-if="qrSeat" class="modal-mask" @click.self="closeQr">
      <div class="modal-card qr-card">
        <div class="modal-kicker">座位二维码</div>
        <h3>{{ qrSeat.seatCode }} · {{ qrSeat.areaName }}</h3>
        <div v-if="qrUrl" class="qr-box"><img :src="qrUrl" :alt="qrSeat.seatCode + ' 二维码'" /></div>
        <div v-else class="muted">正在生成二维码…</div>
        <p class="qr-content">扫码内容：<code>SEAT:{{ qrSeat.seatCode }}</code></p>
        <p class="muted small">学生到座后扫描此码，系统会比对座位编号与预约，并存下签到时间。</p>
        <div class="modal-actions">
          <a v-if="qrUrl" class="btn btn-primary" :href="qrUrl" :download="`seat-${qrSeat.seatCode}.png`">下载二维码 PNG</a>
          <button class="btn btn-ghost" @click="closeQr">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="maintenanceSeat" class="modal-mask" @click.self="maintenanceSeat = null">
      <div class="modal-card">
        <div class="modal-kicker">{{ maintenanceMode ? '设为维修' : '恢复可用' }}</div>
        <h3>{{ maintenanceSeat.seatCode }} · {{ maintenanceSeat.areaName }} · {{ maintenanceSeat.floor }}F</h3>
        <div class="notice-box">{{ maintenanceMode ? '设为维修后，学生找座页会显示“维修”，且无法预约该座位。若该座位有进行中的预约，系统会拒绝本次操作。' : '恢复可用后，学生会重新看到该座位可预约。' }}</div>
        <label class="form-label">原因 <span class="required">*</span>（写入管理员操作日志）</label>
        <textarea v-model="maintenanceReason" class="input textarea" rows="3" maxlength="300" :placeholder="maintenanceMode ? '例如：桌面松动，临时检修，预计下午恢复。' : '例如：检修完成，恢复开放。'"></textarea>
        <div v-if="maintenanceError" class="alert-error">{{ maintenanceError }}</div>
        <div class="modal-actions"><button class="btn btn-ghost" @click="maintenanceSeat = null">取消</button><button class="btn" :class="maintenanceMode ? 'btn-danger' : 'btn-primary'" :disabled="maintenanceBusy || !maintenanceReason.trim()" @click="submitMaintenance">{{ maintenanceBusy ? '保存中…' : (maintenanceMode ? '确认设为维修' : '确认恢复可用') }}</button></div>
      </div>
    </div>
  </div>
</template>
