<script setup>
import { onMounted, ref } from 'vue'
import { api, fmtDateTime } from '../api'

const query = ref('202514060322')
const student = ref(null)
const loading = ref(false)
const busy = ref(false)
const error = ref('')
const success = ref('')
const delta = ref(-5)
const reason = ref('')

async function load(page = 0) {
  error.value = ''; success.value = ''
  if (!query.value.trim()) { error.value = '请输入学生学号'; return }
  loading.value = true
  try {
    student.value = await api(`/admin/students/credit?username=${encodeURIComponent(query.value.trim())}&page=${page}&size=10`)
  } catch (e) { error.value = e.message; student.value = null } finally { loading.value = false }
}
async function adjust() {
  error.value = ''; success.value = ''
  if (!student.value) return
  const d = Number(delta.value)
  if (!Number.isInteger(d) || d === 0) { error.value = '调整分值必须是非 0 的整数'; return }
  if (!reason.value.trim()) { error.value = '请填写调整原因（会显示在信用记录中）'; return }
  busy.value = true
  try {
    const updated = await api(`/admin/students/${student.value.userId}/credit-adjustments`, { method: 'POST', body: { delta: d, reason: reason.value.trim() } })
    success.value = `已${d > 0 ? '增加' : '扣除'} ${Math.abs(d)} 分，${updated.name} 当前信用分为 ${updated.creditScore} 分。已写入信用明细和操作日志。`
    student.value = updated
    delta.value = -5; reason.value = ''
  } catch (e) { error.value = e.message } finally { busy.value = false }
}
function setDelta(v) { delta.value = v }
onMounted(() => load())
</script>

<template>
  <div>
    <div class="card intro-card">
      <div><h2>查询学生信用分与手动调整</h2><p>按学号查询当前信用分、是否具备热门时段预约资格和近 30 天加减分记录。手动调整必须填写原因，会留下信用明细、通知学生并写入管理员操作日志。</p></div>
    </div>
    <div class="card">
      <div class="filter-row">
        <div class="field credit-query-field"><label>学生学号</label><input v-model="query" class="input" placeholder="例如 202514060322" @keyup.enter="load(0)" /></div>
        <button class="btn btn-primary" :disabled="loading" @click="load(0)">{{ loading ? '查询中…' : '查询信用' }}</button>
        <span class="query-hint">演示：<button class="link-btn" @click="query = '202514060322'; load(0)">202514060322 王同学（55 分）</button></span>
      </div>
      <div v-if="error" class="alert-error">{{ error }}</div>
      <div v-if="success" class="alert-success">{{ success }}</div>
    </div>

    <template v-if="student">
      <div class="student-credit-top">
        <div class="student-identity"><div class="student-avatar">{{ student.name?.slice(0, 1) }}</div><div><div class="student-name">{{ student.name }}</div><div class="student-id">{{ student.username }} · 学生</div></div></div>
        <div class="score-ring" :class="{ low: student.creditScore < student.threshold }"><div><b>{{ student.creditScore }}</b><span>当前信用分</span></div></div>
        <div class="credit-condition">
          <div class="status-badge" :class="student.eligible ? 'st-AVAILABLE' : 'st-MAINTENANCE'">{{ student.eligible ? '可预约热门时段' : '不能预约热门时段' }}</div>
          <p>低信用门槛：<b>{{ student.threshold }}</b> 分；达到门槛即实时恢复资格。</p>
        </div>
      </div>

      <div class="two-col credit-cols">
        <div class="card">
          <div class="section-head"><div><div class="eyebrow teal">RECORDS · LAST 30 DAYS</div><h2>近期信用记录</h2></div><span class="count-badge">{{ student.totalElements }} 条</span></div>
          <div v-if="!student.records.length" class="empty-block">近 30 天没有加减分记录。</div>
          <div v-for="r in student.records" :key="r.id" class="credit-record">
            <div class="credit-delta" :class="r.delta < 0 ? 'minus' : 'plus'">{{ r.delta > 0 ? '+' : '' }}{{ r.delta }}</div>
            <div class="credit-record-main"><b>{{ r.reason }}</b><span>{{ fmtDateTime(r.createdAt) }}<template v-if="r.seatCode"> · {{ r.seatCode }}</template> · 变更后 {{ r.balanceAfter }} 分</span></div>
          </div>
          <div v-if="student.totalPages > 1" class="pager"><button class="btn btn-ghost btn-small" :disabled="student.page <= 0" @click="load(student.page - 1)">上一页</button><span>第 {{ student.page + 1 }} / {{ student.totalPages }} 页</span><button class="btn btn-ghost btn-small" :disabled="student.page + 1 >= student.totalPages" @click="load(student.page + 1)">下一页</button></div>
        </div>
        <div class="card">
          <div class="section-head"><div><div class="eyebrow teal">MANUAL ADJUSTMENT</div><h2>手动调整信用分</h2></div></div>
          <div class="notice-box">学生：<b>{{ student.name }}（{{ student.username }}）</b>；调整前：<b>{{ student.creditScore }}</b> 分。<br>调整值范围 −100～100，最终分数始终限制在 0～100。</div>
          <label class="form-label">调整分值</label>
          <div class="delta-row"><input v-model.number="delta" type="number" class="input delta-input" min="-100" max="100" /><button class="btn btn-ghost btn-small" @click="setDelta(-5)">−5</button><button class="btn btn-ghost btn-small" @click="setDelta(-1)">−1</button><button class="btn btn-ghost btn-small" @click="setDelta(1)">+1</button><button class="btn btn-ghost btn-small" @click="setDelta(5)">+5</button></div>
          <label class="form-label">调整原因 <span class="required">*</span></label>
          <textarea v-model="reason" class="input textarea" rows="4" maxlength="240" placeholder="例如：志愿活动加分 / 核实违规占座扣分（将写进学生的信用明细）"></textarea>
          <div class="form-actions"><button class="btn btn-primary" :disabled="busy" @click="adjust">{{ busy ? '提交中…' : '确认调整信用分' }}</button></div>
          <div class="tip-line">调整会产生一条不可删除的信用记录，并向学生发送“信用分变动”站内消息。学生对扣分有异议时，可在学生小程序的“信用”页提出一次申诉。</div>
        </div>
      </div>
    </template>
  </div>
</template>
