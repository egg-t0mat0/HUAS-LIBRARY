<script setup>
import { onMounted, reactive, ref } from 'vue'
import { api, fmtDateTime } from '../api'

const items = ref([])
const form = reactive({})
const busy = ref(false)
const error = ref('')
const success = ref('')
const labels = {
  checkinWindowMinutes: ['签到时间窗', '预约开始后允许签到的时间，含起止两端（分钟）'],
  tempLeaveMinutes: ['暂离保留时长', '点“暂时离开”后保留座位的时间（分钟）'],
  maxTempLeaveCount: ['暂留次数上限', '一次预约内最多可暂时离开几次'],
  initialCredit: ['初始信用分', '新学生初始信用分（0–100）'],
  noShowDeduction: ['爽约扣分', '超时未签到自动释放时扣除的信用分'],
  lowCreditThreshold: ['低信用分门槛', '低于该分数时不能预约热门时段；达到门槛实时恢复资格'],
  monthlyRecovery: ['每月恢复分值', '每月 1 日 00:00（Asia/Shanghai）恢复的分数，封顶 maxCredit'],
  maxCredit: ['信用分上限', '信用分最多到多少（通常 100）']
}
function syncForm(rows) {
  items.value = rows
  rows.forEach(i => { form[i.configKey] = Number(i.configValue) })
}
async function load() {
  error.value = ''
  try { syncForm(await api('/admin/config')) } catch (e) { error.value = e.message }
}
async function save() {
  error.value = ''; success.value = ''
  busy.value = true
  try {
    const values = {}
    items.value.forEach(i => { values[i.configKey] = String(form[i.configKey]) })
    syncForm(await api('/admin/config', { method: 'PUT', body: { values } }))
    success.value = '业务参数已保存。新规则只对保存后新建的预约生效；已有预约保留创建时的规则快照。'
  } catch (e) { error.value = e.message } finally { busy.value = false }
}
onMounted(load)
</script>

<template>
  <div>
    <div class="card intro-card">
      <div><h2>可配置业务参数</h2><p>按 Q-27 A，仅开放 NFR-06 点名的三类：<b>签到时限、暂离时长、信用分规则</b>（含单次最多暂离次数）。修改保存后立即生效，无需重启或重新发布；按 Q-28 A，只对保存后<b>新建的预约</b>生效，已有预约按创建时的参数执行到结束。</p></div>
    </div>
    <div class="card">
      <div v-if="error" class="alert-error">{{ error }}</div>
      <div v-if="success" class="alert-success">{{ success }}</div>
      <div class="config-grid">
        <div v-for="i in items" :key="i.configKey" class="config-item">
          <div class="config-head"><b>{{ labels[i.configKey]?.[0] || i.configKey }}</b><code>{{ i.configKey }}</code></div>
          <div class="config-input-row"><input v-model.number="form[i.configKey]" type="number" class="input config-input" min="0" max="1000" /><span class="config-unit">{{ i.configKey.includes('Minutes') ? '分钟' : i.configKey.includes('Credit') || i.configKey.includes('Recovery') || i.configKey.includes('Deduction') || i.configKey.includes('Threshold') ? '分' : '次' }}</span></div>
          <p class="muted small">{{ labels[i.configKey]?.[1] || i.description }}</p>
          <div class="config-updated">上次修改：{{ fmtDateTime(i.updatedAt) }}</div>
        </div>
      </div>
      <div class="form-actions"><button class="btn btn-primary" :disabled="busy" @click="save">{{ busy ? '保存中…' : '保存业务参数' }}</button><button class="btn btn-ghost" @click="load">重新读取</button></div>
      <div class="tip-line">规则快照：预约创建时会把签到时间窗、暂离时长、最多暂离次数、爽约扣分写入该预约，因此旧预约不会被新参数意外改变。低于门槛的信用分资格会按当前分数实时判断。</div>
    </div>
  </div>
</template>
