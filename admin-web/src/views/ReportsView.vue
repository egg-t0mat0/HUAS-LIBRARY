<script setup>
import { computed, onMounted, ref } from 'vue'
import { api, download, fmtDateTime } from '../api'

function localDate(d) {
  const p = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}
const today = new Date()
const granularity = ref('DAY')
const from = ref(localDate(new Date(today.getFullYear(), today.getMonth(), today.getDate() - 6)))
const to = ref(localDate(today))
const report = ref(null)
const loading = ref(false)
const exporting = ref(false)
const exportingCsv = ref(false)
const error = ref('')
const success = ref('')
const pct = v => `${((Number(v) || 0) * 100).toFixed(2)}%`
const num = v => Number(v || 0).toFixed(2)
const totals = computed(() => {
  if (!report.value) return null
  const r = report.value.rows
  return {
    checkins: r.reduce((s, x) => s + x.successfulCheckins, 0),
    due: r.reduce((s, x) => s + x.dueReservations, 0),
    noshows: r.reduce((s, x) => s + x.noShows, 0),
    cancels: r.reduce((s, x) => s + x.cancelledBeforeStart, 0),
    created: r.reduce((s, x) => s + x.allReservations, 0)
  }
})
async function load() {
  error.value = ''; success.value = ''
  if (!from.value || !to.value) { error.value = '请选择开始日期和结束日期'; return }
  if (from.value > to.value) { error.value = '开始日期不能晚于结束日期'; return }
  loading.value = true
  try { report.value = await api(`/admin/reports?granularity=${granularity.value}&from=${from.value}&to=${to.value}`) }
  catch (e) { error.value = e.message } finally { loading.value = false }
}
async function exportExcel() {
  error.value = ''; success.value = ''
  exporting.value = true
  try {
    await download(`/admin/reports/export?granularity=${granularity.value}&from=${from.value}&to=${to.value}`, `座位管家使用统计-${granularity.value}-${from.value}-${to.value}.xlsx`)
    success.value = 'Excel 已导出。导出内容与当前页面使用同一份计算口径。'
  } catch (e) { error.value = e.message } finally { exporting.value = false }
}
async function exportCsv() {
  error.value = ''; success.value = ''
  exportingCsv.value = true
  try {
    await download(`/admin/reports/export-csv?granularity=${granularity.value}&from=${from.value}&to=${to.value}`, `座位管家使用统计-${granularity.value}-${from.value}-${to.value}.csv`)
    success.value = 'CSV 已导出。导出内容与当前页面使用同一份计算口径。'
  } catch (e) { error.value = e.message } finally { exportingCsv.value = false }
}
onMounted(load)
</script>

<template>
  <div>
    <div class="card intro-card">
      <div><h2>使用统计报表</h2><p>五类指标：座位周转率、签到率、爽约率、平均在座时长、取消率（Q-30 A 选定第 5 类）。统计时区为 Asia/Shanghai；使用记录按结束时间归属周期，签到率和爽约率按预约开始时间归属周期。详细口径见页面下方及导出的 Excel。</p></div>
    </div>
    <div class="card">
      <div class="filter-row report-filter">
        <div class="field"><label>统计粒度</label><select v-model="granularity" class="input"><option value="DAY">按日</option><option value="WEEK">按周</option><option value="MONTH">按月</option></select></div>
        <div class="field"><label>开始日期</label><input v-model="from" type="date" class="input" /></div>
        <div class="field"><label>结束日期</label><input v-model="to" type="date" class="input" /></div>
        <button class="btn btn-primary" :disabled="loading" @click="load">{{ loading ? '统计中…' : '查询统计' }}</button>
        <button class="btn btn-gold" :disabled="exporting" @click="exportExcel">{{ exporting ? '正在导出…' : '导出 Excel' }}</button>
        <button class="btn btn-ghost" :disabled="exportingCsv" @click="exportCsv">{{ exportingCsv ? '正在导出…' : '导出 CSV' }}</button>
      </div>
      <div v-if="error" class="alert-error">{{ error }}</div>
      <div v-if="success" class="alert-success">{{ success }}</div>
      <template v-if="report">
        <div class="report-summary">
          <div><span>可预约座位数</span><b>{{ report.availableSeatCount }}</b><small>不含维修</small></div>
          <div><span>已结束签到使用</span><b>{{ totals.checkins }}</b><small>成功签到并已结束</small></div>
          <div><span>应签到预约</span><b>{{ totals.due }}</b><small>不含开始前主动取消</small></div>
          <div><span>爽约 / 取消</span><b>{{ totals.noshows }} / {{ totals.cancels }}</b><small>超时未签到 / 开始前取消</small></div>
          <div><span>新建预约</span><b>{{ totals.created }}</b><small>所选周期内创建</small></div>
        </div>
        <div class="result-meta">生成时间 {{ fmtDateTime(report.generatedAt) }} · 范围 {{ report.from }} 至 {{ report.to }} · 粒度 {{ report.granularity }}</div>
        <div class="table-wrap">
          <table class="data-table report-table">
            <thead><tr><th>统计周期</th><th>座位周转率<small>次/座</small></th><th>签到率</th><th>爽约率</th><th>平均在座时长<small>分钟</small></th><th>取消率</th><th>签到成功 / 应签到</th><th>爽约 / 取消</th><th>结束使用记录</th></tr></thead>
            <tbody>
              <tr v-if="!report.rows.length"><td colspan="9" class="empty-cell">该范围内没有统计周期</td></tr>
              <tr v-for="r in report.rows" :key="r.label">
                <td><b class="mono">{{ r.label }}</b></td>
                <td class="metric-val">{{ num(r.seatTurnoverRate) }}</td>
                <td><span class="metric-good">{{ pct(r.checkinRate) }}</span></td>
                <td><span class="metric-warn">{{ pct(r.noShowRate) }}</span></td>
                <td class="metric-val">{{ num(r.avgSeatDurationMinutes) }}</td>
                <td class="metric-val">{{ pct(r.cancelRate) }}</td>
                <td>{{ r.checkedInReservations }} / {{ r.dueReservations }}</td>
                <td>{{ r.noShows }} / {{ r.cancelledBeforeStart }}</td>
                <td>{{ r.endedSessions }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
      <div class="metric-notes">
        <h4>口径说明</h4>
        <p><b>座位周转率</b> = 统计期内成功签到的已结束使用次数 ÷ 可预约座位数（不含维修）。<b>签到率</b> = 已签到预约数 ÷ 应签到预约数。<b>爽约率</b> = 超时未签到自动取消数 ÷ 应签到预约数。“应签到预约数”指开始时间落在周期内、签到时间窗已经结束且不是开始前主动取消的预约。<b>平均在座时长</b> = 已结束使用记录的（结束时间 − 签到时间 − 已登记暂离秒数）算术平均，单位为分钟。<b>取消率</b> = 开始前主动取消数 ÷ 周期内新建的全部预约数。</p>
      </div>
    </div>
  </div>
</template>
