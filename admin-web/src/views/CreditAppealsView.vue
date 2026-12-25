<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { api, authState, fmtDateTime } from '../api'

const rows = ref([])
const status = ref('PENDING')
const loading = ref(false)
const error = ref('')
const success = ref('')
const reviewers = ref([])
const reviewersBusy = ref(0)
const active = ref(null)
const approve = ref(true)
const note = ref('')
const busy = ref(false)
const modalError = ref('')
const statusLabel = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const isSuper = computed(() => authState.value?.username === 'admin')
const isReviewer = computed(() => reviewers.value.some(r => r.userId === authState.value?.id && r.reviewer))

async function load() {
  loading.value = true; error.value = ''
  try { rows.value = await api(`/admin/credit-appeals?status=${status.value}`) } catch (e) { error.value = e.message } finally { loading.value = false }
}
async function loadReviewers() {
  try { reviewers.value = await api('/admin/appeal-reviewers') } catch (e) { error.value = e.message }
}
async function setReviewer(r, value) {
  reviewersBusy.value = r.userId; error.value = ''; success.value = ''
  try {
    const updated = await api(`/admin/appeal-reviewers/${r.userId}`, { method: 'PUT', body: { reviewer: value } })
    success.value = `${updated.name}（${updated.username}）${updated.reviewer ? '已被设为' : '已被取消'}信用分申诉审核人员。`
    await loadReviewers()
  } catch (e) { error.value = e.message; await loadReviewers() } finally { reviewersBusy.value = 0 }
}
function open(item, ok) { active.value = item; approve.value = ok; note.value = ''; modalError.value = '' }
async function resolve() {
  busy.value = true; modalError.value = ''
  try {
    const r = await api(`/admin/credit-appeals/${active.value.id}/resolve`, { method: 'POST', body: { approve: approve.value, note: note.value.trim() || null } })
    success.value = r.status === 'APPROVED'
      ? `申诉已通过，返还 ${r.restoredPoints} 分，当前学生 ${r.studentName} 的信用分已更新并已通知。`
      : `申诉已驳回，${r.studentName} 的信用分保持不变。`
    active.value = null
    await load()
  } catch (e) { modalError.value = e.message } finally { busy.value = false }
}
onMounted(async () => { await loadReviewers(); await load() })
watch(status, load)
</script>

<template>
  <div>
    <div class="card intro-card">
      <div><h2>信用分申诉 · 人工审核</h2><p>学生对一条扣分记录只能申诉一次。申诉由管理员指定的“信用分申诉审核人员”人工审核：通过则按原扣分分值返还信用分（封顶 100），驳回则维持原结果。普通管理员若未被授权，不能处理申诉。</p></div>
    </div>
    <div v-if="error" class="alert-error">{{ error }}</div>
    <div v-if="success" class="alert-success">{{ success }}</div>

    <div class="card reviewer-card">
      <div class="section-head"><div><div class="eyebrow teal">APPEAL REVIEWERS</div><h2>申诉审核人员设置</h2></div><span class="status-badge" :class="isReviewer ? 'st-AVAILABLE' : 'st-MAINTENANCE'">当前账号：{{ isReviewer ? '审核员' : '非审核员' }}</span></div>
      <p class="muted small">按“申诉功能人工审核，人员由管理员设置”的要求：主管理员 <code>admin</code> 可以勾选/取消下列管理员账号的审核资格；被设为审核员后才能通过或驳回学生申诉。至少保留一名审核员。</p>
      <div class="reviewer-grid">
        <div v-for="r in reviewers" :key="r.userId" class="reviewer-item" :class="{ active: r.reviewer }">
          <div class="reviewer-avatar">{{ r.name?.slice(0,1) }}</div>
          <div class="reviewer-info"><b>{{ r.name }}</b><span>{{ r.username }} · 管理员</span></div>
          <button class="btn btn-small" :class="r.reviewer ? 'btn-primary' : 'btn-ghost'" :disabled="!isSuper || reviewersBusy === r.userId" @click="setReviewer(r, !r.reviewer)">{{ reviewersBusy === r.userId ? '保存中…' : (r.reviewer ? '审核员 ✓' : '设为审核员') }}</button>
        </div>
      </div>
      <div v-if="!isSuper" class="tip-line">当前登录的不是主管理员 <code>admin</code>，只能查看审核人员名单，不能修改。演示可用主管理员登录调整；例如把 <code>staff01 张老师</code> 设为审核员后用该账号处理申诉。</div>
    </div>

    <div class="card">
      <div class="toolbar-between"><div class="segmented"><button v-for="s in ['PENDING','ALL','APPROVED','REJECTED']" :key="s" :class="{ active: status === s }" @click="status = s">{{ s === 'ALL' ? '全部' : statusLabel[s] }}</button></div><button class="btn btn-ghost btn-small" @click="load">刷新</button></div>
      <div v-if="loading" class="empty-block">正在加载申诉…</div>
      <div v-else-if="!rows.length" class="empty-block">{{ status === 'PENDING' ? '当前没有待审核的信用分申诉。' : '暂无信用分申诉记录。' }}</div>
      <div v-for="r in rows" :key="r.id" class="review-card appeal-card">
        <div class="review-head"><div><b class="review-applicant">{{ r.studentName }}</b><span class="muted mono">{{ r.studentUsername }}</span></div><span class="status-badge" :class="'rv-' + r.status">{{ statusLabel[r.status] }}</span></div>
        <div class="appeal-original">
          <div class="appeal-original-delta">{{ r.originalDelta > 0 ? '+' : '' }}{{ r.originalDelta }}<small>原扣分</small></div>
          <div><b>{{ r.originalReason }}</b><span>{{ fmtDateTime(r.originalCreatedAt) }}<template v-if="r.originalSeatCode"> · {{ r.originalSeatCode }}</template></span></div>
        </div>
        <div class="appeal-reason"><small>学生申诉理由</small><p>{{ r.reason }}</p></div>
        <div class="appeal-meta">提交时间 {{ fmtDateTime(r.createdAt) }}<template v-if="r.resolvedAt"> · 审核时间 {{ fmtDateTime(r.resolvedAt) }} · 返还 {{ r.restoredPoints }} 分</template></div>
        <div v-if="r.adminNote" class="admin-note"><b>审核备注：</b>{{ r.adminNote }}</div>
        <div v-if="r.status === 'PENDING'" class="review-actions">
          <span v-if="!isReviewer" class="muted small">当前账号不是审核员，不能处理；请主管理员在上方设置审核人员。</span>
          <template v-else><button class="btn btn-primary btn-small" @click="open(r, true)">通过并返还信用分</button><button class="btn btn-ghost btn-small danger-text" @click="open(r, false)">驳回</button></template>
        </div>
      </div>
    </div>

    <div v-if="active" class="modal-mask" @click.self="active = null">
      <div class="modal-card">
        <div class="modal-kicker" :class="approve ? 'teal' : 'danger'">{{ approve ? '通过信用分申诉' : '驳回信用分申诉' }}</div>
        <h3>{{ active.studentName }}（{{ active.studentUsername }}）· 返还 {{ approve ? Math.abs(active.originalDelta) : 0 }} 分</h3>
        <div class="notice-box">原扣分：{{ active.originalDelta }} 分 · {{ active.originalReason }}<br>学生申诉理由：{{ active.reason }}</div>
        <p v-if="approve" class="small muted">通过后会返还该条扣分的分值（实际返还受 100 分上限限制），同时通知学生并写入操作日志。每条扣分记录只能申诉一次。</p>
        <p v-else class="small muted">驳回后学生信用分保持不变，本次申诉机会视为已使用。</p>
        <label class="form-label">审核意见（可选）</label>
        <textarea v-model="note" class="input textarea" rows="3" maxlength="1000" placeholder="例如：核实为系统故障，同意返还。"></textarea>
        <div v-if="modalError" class="alert-error">{{ modalError }}</div>
        <div class="modal-actions"><button class="btn btn-ghost" @click="active = null">取消</button><button class="btn" :class="approve ? 'btn-primary' : 'btn-danger'" :disabled="busy" @click="resolve">{{ busy ? '处理中…' : approve ? '确认通过' : '确认驳回' }}</button></div>
      </div>
    </div>
  </div>
</template>
