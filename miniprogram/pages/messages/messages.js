const { request, ensureStudent, showError, toast } = require('../../utils/request')
const { dateTimeOf } = require('../../utils/format')

const TYPE_META = {
  RESERVATION_SUCCESS: ['预约成功', '✓'],
  CHECKIN_SUCCESS: ['签到成功', '◉'],
  SEAT_RELEASED: ['座位释放', '↩'],
  NO_SHOW_RELEASE: ['爽约释放', '!'],
  START_REMINDER: ['开始提醒', '◷'],
  CREDIT_CHANGE: ['信用变动', '✦'],
  CREDIT_APPEAL_APPROVED: ['申诉通过', '⚖'],
  CREDIT_APPEAL_REJECTED: ['申诉驳回', '⚖'],
  REVIEW_APPROVED: ['复核通过', '⇅'],
  REVIEW_APPROVED_CREDIT_ONLY: ['复核通过', '⇅'],
  REVIEW_REJECTED: ['复核驳回', '⇅']
}

Page({
  data: {
    all: [], shown: [], unreadCount: 0, tab: 'all', loading: false, markingAll: false
  },

  async onShow() {
    if (!ensureStudent()) return
    await this.load()
  },

  async onPullDownRefresh() {
    await this.load()
    wx.stopPullDownRefresh()
  },

  async load() {
    this.setData({ loading: true })
    try {
      const data = await request('/notifications')
      const all = (data.items || []).map(n => {
        const meta = TYPE_META[n.type] || ['通知', '•']
        return { ...n, typeLabel: meta[0], typeIcon: meta[1], timeText: dateTimeOf(n.createdAt) }
      })
      this.setData({ all, unreadCount: data.unreadCount || 0 })
      this.applyTab()
      const nav = this.selectComponent('#nav')
      if (nav) nav.refresh()
    } catch (e) { showError(e) } finally { this.setData({ loading: false }) }
  },

  setTab(e) { this.setData({ tab: e.currentTarget.dataset.tab }, () => this.applyTab()) },

  applyTab() {
    const shown = this.data.tab === 'unread' ? this.data.all.filter(n => !n.read) : this.data.all
    this.setData({ shown })
  },

  async markOne(e) {
    const id = Number(e.currentTarget.dataset.id)
    const item = this.data.all.find(n => n.id === id)
    if (!item || item.read) return
    try {
      await request('/notifications/' + id + '/read', { method: 'POST' })
      const all = this.data.all.map(n => n.id === id ? { ...n, read: true } : n)
      this.setData({ all, unreadCount: Math.max(0, this.data.unreadCount - 1) }, () => this.applyTab())
      const nav = this.selectComponent('#nav')
      if (nav) nav.refresh()
    } catch (err) { showError(err) }
  },

  async readAll() {
    if (this.data.markingAll || !this.data.unreadCount) return
    this.setData({ markingAll: true })
    try {
      await request('/notifications/read-all', { method: 'POST' })
      const all = this.data.all.map(n => ({ ...n, read: true }))
      this.setData({ all, unreadCount: 0 }, () => this.applyTab())
      toast('已全部标为已读')
      const nav = this.selectComponent('#nav')
      if (nav) nav.refresh()
    } catch (err) { showError(err) } finally { this.setData({ markingAll: false }) }
  },

  async goReservation(e) {
    const id = e.currentTarget.dataset.id
    try { await request('/notifications/' + id + '/read', { method: 'POST' }) } catch (err) { /* 不影响跳转 */ }
    wx.navigateTo({ url: '/pages/reservation/reservation?id=' + e.currentTarget.dataset.reservation })
  }
})
