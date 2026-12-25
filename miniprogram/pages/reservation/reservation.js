const { request, ensureStudent, showError, toast } = require('../../utils/request')
const { decorateReservation, localIso, dateTimeOf } = require('../../utils/format')
const { getQueue, enqueue, syncAll } = require('../../utils/offline')

Page({
  data: {
    id: 0, r: null, loading: true, busy: false,
    localQueued: 0, offlineCount: 0, reviewReason: '', reviewScanTime: ''
  },

  onLoad(options) {
    this.setData({ id: Number(options.id) })
  },

  async onShow() {
    if (!ensureStudent()) return
    if (!this.data.id) { wx.navigateBack(); return }
    const q = getQueue()
    if (q.length) {
      const synced = await syncAll()
      if (synced.processed > 0 && synced.messages.length) {
        wx.showModal({ title: '离线扫码自动补交', content: synced.messages.join('\n'), showCancel: false, confirmText: '知道了', confirmColor: '#2C5A4D' })
      }
    }
    await this.loadDetail()
  },

  async loadDetail() {
    try {
      const data = await request('/reservations/' + this.data.id)
      const r = decorateReservation(data)
      const local = getQueue().filter(x => Number(x.reservationId) === this.data.id)
      r.localQueued = local.length
      let scanTime = ''
      if (r.offlineScans && r.offlineScans.length) {
        const withScan = r.offlineScans.find(x => x.scannedAt)
        if (withScan) scanTime = withScan.scannedAt || ''
      }
      if (!scanTime && local.length) scanTime = local[0].scannedAt
      this.setData({
        r, loading: false, localQueued: local.length, offlineCount: getQueue().length,
        reviewScanTime: scanTime || ''
      })
    } catch (e) {
      this.setData({ loading: false })
      showError(e)
    }
  },

  onReviewInput(e) { this.setData({ reviewReason: e.detail.value }) },

  onScanCode() {
    if (this.data.busy) return
    wx.scanCode({
      onlyFromCamera: false, scanType: ['qrCode'],
      success: res => { if (res.result) this.doCheckin(res.result) },
      fail: err => { if (!String(err.errMsg || '').includes('cancel')) showError('扫码未完成，请再试一次') }
    })
  },

  onDemoScan() {
    if (this.data.busy || !this.data.r) return
    const seatCode = 'SEAT:' + this.data.r.seatCode
    wx.showModal({
      title: '演示：模拟扫码',
      content: '将模拟扫描本预约座位的二维码：\n' + seatCode + '\n\n用于老师演示电脑上没有摄像头时的签到流程。',
      confirmText: '模拟扫码', confirmColor: '#2C5A4D',
      success: res => { if (res.confirm) this.doCheckin(seatCode) }
    })
  },

  async doCheckin(rawSeatCode) {
    if (this.data.busy) return
    this.setData({ busy: true })
    try {
      await request('/reservations/' + this.data.id + '/checkin', { method: 'POST', body: { seatCode: rawSeatCode } })
      toast('签到成功，请对号入座')
      await this.loadDetail()
    } catch (err) {
      if (err.isNetworkError) {
        const scannedAt = localIso(new Date())
        enqueue(this.data.id, rawSeatCode, scannedAt)
        const local = getQueue().filter(x => Number(x.reservationId) === this.data.id)
        this.setData({ localQueued: local.length, offlineCount: getQueue().length })
        wx.showModal({
          title: '已保存离线扫码',
          content: '当前网络不可用，扫码时间和座位已保存在本机。恢复网络后进入本页会自动补交；若已超时，可凭此记录申请一次人工复核。',
          showCancel: false, confirmText: '知道了', confirmColor: '#2C5A4D'
        })
        await this.loadDetail()
      } else {
        showError(err)
        await this.loadDetail()
      }
    } finally {
      this.setData({ busy: false })
    }
  },

  async syncPending() {
    if (this.data.busy) return
    this.setData({ busy: true })
    try {
      const synced = await syncAll()
      this.setData({ offlineCount: getQueue().length, localQueued: getQueue().filter(x => Number(x.reservationId) === this.data.id).length })
      if (synced.messages.length) {
        wx.showModal({ title: '离线扫码补交结果', content: synced.messages.join('\n'), showCancel: false, confirmText: '知道了', confirmColor: '#2C5A4D' })
      } else if (synced.remaining > 0) {
        showError('仍然无法联网，离线记录已保留，请检查后端或网络后重试。')
      }
      await this.loadDetail()
    } finally {
      this.setData({ busy: false })
    }
  },

  confirmAction(title, content, path, successMsg) {
    if (this.data.busy) return
    wx.showModal({
      title, content, confirmText: '确认', confirmColor: '#2C5A4D',
      success: async res => {
        if (!res.confirm) return
        this.setData({ busy: true })
        try {
          await request('/reservations/' + this.data.id + '/' + path, { method: 'POST' })
          toast(successMsg)
          await this.loadDetail()
        } catch (e) {
          showError(e)
          await this.loadDetail()
        } finally {
          this.setData({ busy: false })
        }
      }
    })
  },

  onCancel() {
    this.confirmAction('取消预约', '取消后座位立即释放，不扣信用分。确定取消这次预约吗？', 'cancel', '已取消预约')
  },

  onLeave() {
    const r = this.data.r
    this.confirmAction('暂时离开', '本次将使用 1 次暂离机会（还剩 ' + r.tempRemaining + ' 次）。座位保留 ' + r.tempLeaveMinutes + ' 分钟，期间请一键恢复；超时自动释放且不扣分。', 'leave', '已标记暂时离开')
  },

  async onReturn() {
    if (this.data.busy) return
    this.setData({ busy: true })
    try {
      await request('/reservations/' + this.data.id + '/return', { method: 'POST' })
      toast('已恢复使用')
      await this.loadDetail()
    } catch (e) { showError(e); await this.loadDetail() } finally { this.setData({ busy: false }) }
  },

  onEnd() {
    this.confirmAction('结束使用', '结束后座位立即释放，不扣信用分。确定现在结束使用吗？', 'end', '已结束使用，座位已释放')
  },

  async applyReview() {
    if (this.data.busy || !this.data.r) return
    const reason = this.data.reviewReason.trim()
    if (!reason) { wx.showToast({ title: '请先填写复核原因', icon: 'none' }); return }
    this.setData({ busy: true })
    try {
      await request('/reservations/' + this.data.id + '/reviews', { method: 'POST', body: { reason, scanTime: this.data.reviewScanTime || null } })
      toast('复核申请已提交')
      await this.loadDetail()
    } catch (e) { showError(e); await this.loadDetail() } finally { this.setData({ busy: false }) }
  },

  goReservations() { wx.reLaunch({ url: '/pages/reservations/reservations' }) }
})
