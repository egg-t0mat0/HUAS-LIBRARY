const { request, ensureStudent, showError } = require('../../utils/request')
const { decorateReservation } = require('../../utils/format')
const { getQueue, syncAll } = require('../../utils/offline')

Page({
  data: {
    user: {}, loading: false, all: [], shown: [], tab: 'all',
    activeCount: 0, historyCount: 0, offlineCount: 0
  },

  async onShow() {
    if (!ensureStudent()) return
    this.setData({ user: wx.getStorageSync('seat_guard_user') || {}, offlineCount: getQueue().length })
    if (getQueue().length) {
      const synced = await syncAll()
      if (synced.processed > 0) {
        this.setData({ offlineCount: getQueue().length })
        if (synced.messages.length) {
          wx.showModal({ title: '离线扫码自动补交', content: synced.messages.join('\n'), showCancel: false, confirmText: '知道了', confirmColor: '#2C5A4D' })
        }
      }
    }
    await this.load()
  },

  async onPullDownRefresh() {
    await this.load()
    wx.stopPullDownRefresh()
  },

  async load() {
    this.setData({ loading: true })
    try {
      const rows = await request('/reservations')
      const all = rows.map(decorateReservation)
      this.setData({ all, activeCount: all.filter(r => r.status === 'PENDING_CHECKIN' || r.status === 'IN_USE' || r.status === 'TEMPORARY_LEAVE').length,
        historyCount: all.filter(r => !(r.status === 'PENDING_CHECKIN' || r.status === 'IN_USE' || r.status === 'TEMPORARY_LEAVE')).length })
      this.applyTab()
    } catch (e) { showError(e) } finally { this.setData({ loading: false }) }
  },

  setTab(e) {
    this.setData({ tab: e.currentTarget.dataset.tab }, () => this.applyTab())
  },

  applyTab() {
    const t = this.data.tab
    let shown = this.data.all
    if (t === 'active') shown = shown.filter(r => r.status === 'PENDING_CHECKIN' || r.status === 'IN_USE' || r.status === 'TEMPORARY_LEAVE')
    if (t === 'history') shown = shown.filter(r => !(r.status === 'PENDING_CHECKIN' || r.status === 'IN_USE' || r.status === 'TEMPORARY_LEAVE'))
    this.setData({ shown })
  },

  goDetail(e) {
    wx.navigateTo({ url: '/pages/reservation/reservation?id=' + e.currentTarget.dataset.id })
  },

  goSeats() { wx.reLaunch({ url: '/pages/seats/seats' }) }
})
