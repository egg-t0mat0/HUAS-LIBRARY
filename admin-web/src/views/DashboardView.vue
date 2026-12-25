<script setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { api, authState, download, fmtDateTime } from '../api'

const d = ref(null)
const loading = ref(false)
const error = ref('')
const refreshed = ref('')
const exporting = ref(false)
const exportMessage = ref('')
let timer = null

const groups = computed(() => {
  if (!d.value) return []
  return [
    { title: '座位概览', kicker: 'SEATS', items: [
      { label: '座位总数', value: d.value.totalSeats, icon: '▦', cls: 'navy', hint: '2–4 楼、3 个阅览区' },
      { label: '当前可预约', value: d.value.availableSeats, icon: '✓', cls: 'teal', hint: '实时可用座位' },
      { label: '维修中', value: d.value.maintenanceSeats, icon: '⚙', cls: 'grey', hint: '学生端不可预约' }
    ] },
    { title: '今日预约', kicker: 'TODAY', items: [
      { label: '今日预约数', value: d.value.todayReservations, icon: '◷', cls: 'blue', hint: '今日时段的预约' },
      { label: '今日已签到', value: d.value.todayCheckins, icon: '◉', cls: 'teal', hint: '今日成功签到' },
      { label: '今日爽约', value: d.value.todayNoShows, icon: '!', cls: 'warn', hint: '超时未签到自动释放' }
    ] },
    { title: '当前实时', kicker: 'LIVE', items: [
      { label: '正在使用', value: d.value.currentInUse, icon: '●', cls: 'blue', hint: '已签到、正在用座' },
      { label: '暂时离开中', value: d.value.currentTemporaryLeave, icon: '◐', cls: 'warn', hint: '暂离保留中' }
    ] },
    { title: '待处理', kicker: 'TO DO', items: [
      { label: '离线复核待审', value: d.value.pendingOfflineReviews, icon: '⇅', cls: 'warn', hint: '离线扫码人工复核', to: '/reviews' },
      { label: '信用申诉待审', value: d.value.pendingCreditAppeals, icon: '⚖', cls: 'teal', hint: '由管理员指派的审核员处理', to: '/credit-appeals' }
    ] }
  ]
})

const chart = computed(() => {
  const rows = d.value?.trend || []
  const actualMax = Math.max(1, ...rows.flatMap(p => [p.reservations, p.checkins, p.noShows]))
  const max = Math.max(4, Math.ceil(actualMax / 4) * 4)
  const width = 720, height = 218, left = 42, right = 14, top = 18, base = 173
  const step = (width - left - right) / Math.max(rows.length, 1)
  const barW = 17, innerGap = 5, groupW = barW * 3 + innerGap * 2
  const series = [
    { key: 'reservations', color: '#2563EB', label: '预约' },
    { key: 'checkins', color: '#60A5FA', label: '签到' },
    { key: 'noShows', color: '#94A3B8', label: '爽约' }
  ]
  const days = rows.map((p, i) => {
    const start = left + i * step + (step - groupW) / 2
    return {
      label: p.date.slice(5).replace('-', '/'),
      bars: series.map((s, j) => {
        const h = p[s.key] / max * (base - top)
        return { ...s, x: start + j * (barW + innerGap), y: base - h, h: Math.max(h, p[s.key] > 0 ? 2 : 0), w: barW, value: p[s.key] }
      })
    }
  })
  const ticks = [0, 1, 2, 3, 4].map(i => ({ value: Math.round(max * i / 4), y: base - (base - top) * i / 4 }))
  return { days, ticks, width, height, base }
})

const trendTotals = computed(() => (d.value?.trend || []).reduce((a, p) => ({
  reservations: a.reservations + p.reservations,
  checkins: a.checkins + p.checkins,
  noShows: a.noShows + p.noShows
}), { reservations: 0, checkins: 0, noShows: 0 }))

async function load(silent = false) {
  if (!silent) loading.value = true
  error.value = ''
  try {
    d.value = await api('/admin/dashboard')
    refreshed.value = fmtDateTime(new Date())
  } catch (e) { error.value = e.message } finally { loading.value = false }
}
async function exportTrend() {
  exporting.value = true; exportMessage.value = ''
  try {
    await download('/admin/dashboard/trend-export', '座位管家近7日趋势.csv')
    exportMessage.value = '近 7 日趋势 CSV 已导出。'
  } catch (e) { exportMessage.value = e.message } finally { exporting.value = false }
}
onMounted(() => {
  load()
  timer = setInterval(() => load(true), 10000)
})
onBeforeUnmount(() => clearInterval(timer))
</script>

<template>
  <div>
    <div class="dashboard-hero">
      <div>
        <div class="dashboard-kicker">GOOD EVENING · {{ authState?.name }}</div>
        <h2>图书馆的座位，现在是什么状态？</h2>
        <p>实时视图每 10 秒自动更新；也可以点右侧“立即刷新”。这里只展示与座位使用和信用申诉有关的关键数字。</p>
      </div>
      <div class="dashboard-hero-actions">
        <button class="btn btn-gold" @click="load()">{{ loading ? '刷新中…' : '立即刷新' }}</button>
        <router-link to="/credit-appeals" class="btn btn-light">处理信用申诉 →</router-link>
      </div>
    </div>
    <div v-if="error" class="alert-error">{{ error }}</div>
    <div v-if="!d && loading" class="card empty-block">正在加载运行数据…</div>
    <template v-if="d">
      <div v-for="g in groups" :key="g.title" class="dash-group">
        <div class="dash-group-head"><span>{{ g.kicker }}</span><h3>{{ g.title }}</h3></div>
        <div class="dash-grid">
          <component :is="item.to ? 'router-link' : 'div'" v-for="item in g.items" :key="item.label" :to="item.to" class="dash-card" :class="[item.cls, { clickable: item.to }]">
            <div class="dash-card-icon">{{ item.icon }}</div>
            <div class="dash-card-body"><div class="dash-label">{{ item.label }}</div><div class="dash-value">{{ item.value }}</div><div class="dash-hint">{{ item.hint }}</div></div>
            <span v-if="item.to" class="dash-arrow">›</span>
          </component>
        </div>
      </div>
      <div class="card trend-card">
        <div class="section-head">
          <div><div class="eyebrow teal">LAST 7 DAYS</div><h2>近 7 天预约 / 签到 / 爽约趋势</h2></div>
          <button class="btn btn-gold btn-small" :disabled="exporting" @click="exportTrend">{{ exporting ? '正在导出…' : '导出近 7 日 CSV' }}</button>
        </div>
        <div class="trend-legend">
          <span><i style="background:#2563EB"></i>预约数</span>
          <span><i style="background:#60A5FA"></i>签到数</span>
          <span><i style="background:#94A3B8"></i>爽约数</span>
          <span class="trend-total">7 日合计：预约 {{ trendTotals.reservations }} · 签到 {{ trendTotals.checkins }} · 爽约 {{ trendTotals.noShows }}</span>
        </div>
        <div v-if="exportMessage" class="alert-success">{{ exportMessage }}</div>
        <div class="trend-chart-wrap">
          <svg class="trend-svg" :viewBox="`0 0 ${chart.width} ${chart.height}`" role="img" aria-label="近7天预约签到爽约趋势柱状图">
            <g>
              <line v-for="t in chart.ticks" :key="t.y" :x1="32" :x2="chart.width - 12" :y1="t.y" :y2="t.y" stroke="#e8eef4" stroke-width="1" />
              <text v-for="t in chart.ticks" :key="'v' + t.y" :x="26" :y="t.y + 4" text-anchor="end" class="trend-axis-text">{{ t.value }}</text>
              <line :x1="32" :x2="chart.width - 12" :y1="chart.base" :y2="chart.base" stroke="#cbd8e4" stroke-width="1.2" />
              <g v-for="day in chart.days" :key="day.label">
                <rect v-for="bar in day.bars" :key="bar.key" :x="bar.x" :y="bar.y" :width="bar.w" :height="bar.h" :fill="bar.color" rx="3" />
                <text :x="day.bars[1].x + 8.5" :y="chart.base + 20" text-anchor="middle" class="trend-axis-text">{{ day.label }}</text>
              </g>
            </g>
          </svg>
        </div>
        <p class="trend-note">口径：预约数按预约开始日期统计（含取消/爽约）；签到数按实际签到日期统计；爽约数按预约开始日期统计且状态为“已爽约”。当前演示数据量较小，图表按天真实显示。</p>
      </div>
      <div class="dash-footer"><span class="live-dot"></span>数据更新时间：{{ refreshed }} <span>·</span> 共 {{ d.totalSeats }} 个座位、{{ d.todayReservations }} 条今日预约</div>
      <div class="dash-quick">
        <router-link to="/seats" class="quick-card"><b>巡查座位</b><span>查看座位、预约人和签到时间，可强制释放或设为维修 →</span></router-link>
        <router-link to="/announcements" class="quick-card"><b>发布公告</b><span>标题和正文发布后，学生端首页即可看到 →</span></router-link>
        <router-link to="/student-credit" class="quick-card"><b>学生信用</b><span>按学号查询信用分、查看明细、手动调整信用分 →</span></router-link>
      </div>
    </template>
  </div>
</template>
