<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { api, fmtDateTime } from '../api'

const rows = ref([])
const status = ref('PENDING')
const loading = ref(false)
const error = ref('')
const success = ref('')
const active = ref(null)
const approve = ref(true)
const note = ref('')
const busy = ref(false)
const modalError = ref('')
const pendingCount = computed(() => rows.value.filter(r => r.status === 'PENDING').length)

const statusLabel = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const resStatus = { NO_SHOW: '爽约', IN_USE: '已签到', COMPLETE: '已结束' }
async function load() {
  loading.value = true; error.value = ''
  try { rows.value = await api(`/admin/reviews?status=${status.value}`) } catch (e) { error.value = e.message } finally { loading.value = false }
}
function open(item, ok) {
  active.value = item; approve.value = ok; note.value = ''
  if (!ok) note.value = ''
  modalError.value = ''
}
async function resolve() {
  busy.value = true; modalError.value = ''
  try {
    const r = await api(`/admin/reviews/${active.value.id}/resolve`, { method: 'POST', body: { approve: approve.value, note: note.value.trim() || null } })
    success.value = r.status === 'APPROVED'
      ? (r.reservationStatus === 'IN_USE' ? '复核通过，已恢复原座位并补记签到，恢复已扣信用分。' : '复核通过，已恢复信用分；原座位已被占用，按规则不占回原座位。')
      : '复核已驳回，预约维持爽约处理。'
    active.value = null
    await load()
  } catch (e) { modalError.value = e.message } finally { busy.value = false }
}
function scanResultName(s) {
  const map = { ACCEPTED: '已接受', EVIDENCE_ONLY: '已存为复核证据', REJECTED_WINDOW: '不在时间窗', REJECTED_SEAT: '座位不符', REJECTED_STATUS: '状态不符', DUPLICATE: '重复提交' }
  return map[s] || s
}
onMounted(load)
watch(status, load)
</script>

<template>
  <div>
    <div class="card intro-card">
      <div><h2>离线扫码人工复核</h2><p>每个爽约预约只有一次复核机会。管理员查看设备记录的扫码时间、服务器收到时间、座位和原因后，选择通过或驳回。通过时：原座位空闲则恢复为已签到并恢复被扣信用分；原座位已被占用则只恢复信用分，不占回原座位。</p></div>
    </div>
    <div class="card">
      <div class="toolbar-between">
        <div class="segmented"><button v-for="s in ['PENDING','ALL','APPROVED','REJECTED']" :key="s" :class="{ active: status === s }" @click="status = s">{{ s === 'ALL' ? '全部' : statusLabel[s] }}</button></div>
        <button class="btn btn-ghost btn-small" @click="load">刷新</button>
      </div>
      <div v-if="error" class="alert-error">{{ error }}</div>
      <div v-if="success" class="alert-success">{{ success }}</div>
      <div v-if="loading" class="empty-block">正在加载复核申请…</div>
      <div v-else-if="!rows.length" class="empty-block">{{ status === 'PENDING' ? '当前没有待审核的复核申请。' : '暂无复核申请。' }}</div>
      <div v-for="r in rows" :key="r.id" class="review-card">
        <div class="review-head">
          <div><span class="mono seat-tag">{{ r.seatCode }}</span><b class="review-applicant">{{ r.applicantName }}</b><span class="muted mono">{{ r.applicantUsername }}</span></div>
          <span class="status-badge" :class="'rv-' + r.status">{{ statusLabel[r.status] }}</span>
        </div>
        <div class="review-grid">
          <div><small>申请原因</small><p>{{ r.reason }}</p></div>
          <div><small>设备记录的扫码时间</small><p class="mono">{{ fmtDateTime(r.scanTime) }}</p></div>
          <div><small>申请时间</small><p class="mono">{{ fmtDateTime(r.createdAt) }}</p></div>
          <div><small>当前预约状态</small><p>{{ resStatus[r.reservationStatus] || r.reservationStatus }}</p></div>
        </div>
        <div v-if="r.offlineScans?.length" class="scan-list">
          <small>离线扫码提交记录</small>
          <div v-for="s in r.offlineScans" :key="s.id" class="scan-line"><span class="mono">{{ fmtDateTime(s.scannedAt) }}</span><span>服务器收到：{{ fmtDateTime(s.receivedAt) }}</span><span class="pill pill-soft">{{ scanResultName(s.result) }}</span><span class="muted">{{ s.message }}</span></div>
        </div>
        <div v-if="r.adminNote" class="admin-note"><b>审核备注：</b>{{ r.adminNote }}</div>
        <div v-if="r.status === 'PENDING'" class="review-actions"><button class="btn btn-primary btn-small" @click="open(r, true)">通过复核</button><button class="btn btn-ghost btn-small danger-text" @click="open(r, false)">驳回</button></div>
      </div>
    </div>
    <div v-if="active" class="modal-mask" @click.self="active = null">
      <div class="modal-card">
        <div class="modal-kicker" :class="approve ? 'teal' : 'danger'">{{ approve ? '通过复核' : '驳回复核' }}</div>
        <h3>{{ active.seatCode }} · {{ active.applicantName }}（{{ active.applicantUsername }}）</h3>
        <div class="notice-box">申请原因：{{ active.reason }}<br>设备扫码时间：<b class="mono">{{ fmtDateTime(active.scanTime) }}</b></div>
        <p v-if="approve" class="small muted">通过后：若原座位仍空闲，恢复为已签到并恢复已扣信用分；若原座位已被占用，仅恢复信用分，不占回原座位。</p>
        <p v-else class="small muted">驳回后将维持原爽约结果，本次复核机会视为已使用。</p>
        <label class="form-label">审核意见（可选）</label>
        <textarea v-model="note" class="input textarea" rows="3" maxlength="1000" placeholder="例如：设备扫码时间在有效签到窗内，予以通过。"></textarea>
        <div v-if="modalError" class="alert-error">{{ modalError }}</div>
        <div class="modal-actions"><button class="btn btn-ghost" @click="active = null">取消</button><button class="btn" :class="approve ? 'btn-primary' : 'btn-danger'" :disabled="busy" @click="resolve">{{ busy ? '处理中…' : approve ? '确认通过' : '确认驳回' }}</button></div>
      </div>
    </div>
  </div>
</template>
