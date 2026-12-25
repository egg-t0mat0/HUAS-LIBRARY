<script setup>
import { onMounted, ref } from 'vue'
import { api, fmtDateTime } from '../api'

const rows = ref([])
const loading = ref(false)
const error = ref('')
const actionLabels = { FORCE_RELEASE: '强制释放', CONFIG_UPDATE: '修改业务参数', HOT_PERIOD_CREATE: '新增热门时段', HOT_PERIOD_UPDATE: '修改热门时段', HOT_PERIOD_DELETE: '删除热门时段', REVIEW_APPROVE: '复核通过', REVIEW_REJECT: '复核驳回' }
async function load() {
  loading.value = true; error.value = ''
  try { rows.value = await api('/admin/logs?limit=300') } catch (e) { error.value = e.message } finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <div class="card">
    <div class="toolbar-between"><div><h2>管理员操作日志</h2><p class="muted small">强制释放、规则配置、热门时段、复核审核等后台操作都会留下记录。按 NFR-04，强制释放日志含操作人、时间、座位、原因，并保留不少于 180 天。</p></div><button class="btn btn-ghost btn-small" @click="load">刷新</button></div>
    <div v-if="error" class="alert-error">{{ error }}</div>
    <div v-if="loading" class="empty-block">正在加载操作日志…</div>
    <div v-else-if="!rows.length" class="empty-block">暂无操作日志。</div>
    <div v-else class="table-wrap">
      <table class="data-table logs-table">
        <thead><tr><th>时间</th><th>操作人</th><th>操作</th><th>座位 / 预约</th><th>原因 / 摘要</th><th>详情</th></tr></thead>
        <tbody>
          <tr v-for="r in rows" :key="r.id">
            <td class="mono nowrap">{{ fmtDateTime(r.createdAt) }}</td>
            <td>{{ r.adminName }}</td>
            <td><span class="pill pill-action">{{ actionLabels[r.action] || r.action }}</span></td>
            <td><span class="mono">{{ r.seatCode || '—' }}</span><small v-if="r.reservationId" class="sub">预约 #{{ r.reservationId }}</small></td>
            <td class="wrap-cell">{{ r.reason || '—' }}</td>
            <td class="muted wrap-cell">{{ r.detail || '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
