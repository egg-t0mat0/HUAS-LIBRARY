const { request } = require('./request')
const { localIso } = require('./format')

const KEY = 'seat_guard_offline_scans'

function getQueue() {
  try {
    const q = wx.getStorageSync(KEY)
    return Array.isArray(q) ? q : []
  } catch (e) { return [] }
}

function saveQueue(q) { wx.setStorageSync(KEY, q) }

function enqueue(reservationId, seatCode, scannedAt) {
  const q = getQueue()
  const rec = { reservationId, seatCode, scannedAt: scannedAt || localIso(new Date()) }
  const exists = q.some(x => x.reservationId === rec.reservationId && x.seatCode === rec.seatCode && x.scannedAt === rec.scannedAt)
  if (!exists) q.push(rec)
  saveQueue(q)
  return q
}

async function syncAll() {
  let q = getQueue()
  if (!q.length) return { processed: 0, remaining: 0, messages: [] }
  const messages = []
  let processed = 0
  for (let i = 0; i < q.length;) {
    const rec = q[i]
    try {
      const res = await request('/reservations/' + rec.reservationId + '/offline-checkin', {
        method: 'POST', body: { seatCode: rec.seatCode, scannedAt: rec.scannedAt }
      })
      processed++
      messages.push((res.accepted ? '离线签到补交成功' : '已提交离线扫码记录') + (res.canApplyReview ? '，可申请一次人工复核' : ''))
      q.splice(i, 1)
      saveQueue(q)
    } catch (e) {
      if (e.isNetworkError) break
      processed++
      messages.push(e.message)
      q.splice(i, 1)
      saveQueue(q)
    }
  }
  return { processed, remaining: q.length, messages }
}

module.exports = { getQueue, enqueue, syncAll }
