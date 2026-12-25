function pad(n) { return n < 10 ? '0' + n : '' + n }

function dateStr(d) {
  d = d || new Date()
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate())
}

function localIso(d) {
  d = d || new Date()
  return dateStr(d) + 'T' + pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds())
}

function timeOf(s) { return s ? String(s).slice(11, 16) : '—' }

function dateTimeOf(s) {
  if (!s) return '—'
  const t = String(s).replace('T', ' ')
  return t.slice(5, 16)
}

const STATUS = {
  PENDING_CHECKIN: { text: '待签到', cls: 'pending', tip: '请在开始后 15 分钟内扫码签到' },
  IN_USE: { text: '使用中', cls: 'inuse', tip: '已签到，座位正在被您使用' },
  TEMPORARY_LEAVE: { text: '暂时离开', cls: 'leave', tip: '暂离期间内请一键恢复' },
  COMPLETED: { text: '已结束', cls: 'ended', tip: '本次使用已主动结束' },
  CANCELLED: { text: '已取消', cls: 'ended', tip: '开始前主动取消，不扣信用分' },
  NO_SHOW: { text: '已爽约', cls: 'danger', tip: '超时未签到，已自动释放座位并扣信用分' },
  TEMP_LEAVE_TIMEOUT: { text: '暂离超时释放', cls: 'ended', tip: '超时未返回，座位已释放（不扣分）' },
  ADMIN_RELEASED: { text: '管理员释放', cls: 'ended', tip: '管理员已强制释放该座位' }
}

function decorateReservation(r) {
  const st = STATUS[r.status] || { text: r.status, cls: 'ended', tip: '' }
  const out = Object.assign({}, r)
  out.statusText = st.text
  out.statusClass = st.cls
  out.statusTip = st.tip
  out.timeText = timeOf(r.startTime) + '–' + timeOf(r.endTime)
  out.rangeText = dateTimeOf(r.startTime) + '–' + timeOf(r.endTime)
  out.checkinDueText = timeOf(r.checkinDueAt)
  out.checkinWindowText = timeOf(r.startTime) + '–' + timeOf(r.checkinDueAt)
  out.tempRemaining = Math.max(0, r.maxTempLeaveCount - r.tempLeaveCount)
  out.checkinText = r.checkinAt ? dateTimeOf(r.checkinAt) : '未签到'
  out.leaveDeadlineText = r.leaveDeadline ? timeOf(r.leaveDeadline) : ''
  out.endedText = r.endedAt ? dateTimeOf(r.endedAt) : ''
  out.checkinMethodText = { ONLINE: '在线扫码', OFFLINE_CACHED: '离线补交', MANUAL_REVIEW: '人工复核恢复' }[r.checkinMethod] || '—'
  out.latestReviewText = r.latestReview ? ({ PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }[r.latestReview.status] || r.latestReview.status) : ''
  out.scanViews = (r.offlineScans || []).slice(0, 5).map(s => Object.assign({}, s, {
    scannedText: dateTimeOf(s.scannedAt), receivedText: dateTimeOf(s.receivedAt),
    resultText: { ACCEPTED: '已接受', EVIDENCE_ONLY: '已存为复核证据', REJECTED_WINDOW: '不在时间窗', REJECTED_SEAT: '座位不符', DUPLICATE: '重复提交', REJECTED_STATUS: '状态不符' }[s.result] || s.result
  }))
  return out
}

module.exports = { pad, dateStr, localIso, timeOf, dateTimeOf, STATUS, decorateReservation }
