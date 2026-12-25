const { request, ensureStudent, showError, toast } = require('../../utils/request')
const { dateTimeOf } = require('../../utils/format')

const APPEAL_STATUS = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }

Page({
  data: {
    user: {}, score: 100, threshold: 60, eligible: true, totalElements: 0,
    records: [], rawRecords: [], appeals: [], appealList: [], page: 0, totalPages: 0,
    selectedRecord: null, appealReason: '', submitting: false, loading: true
  },

  async onShow() {
    if (!ensureStudent()) return
    this.setData({ user: wx.getStorageSync('seat_guard_user') || {} })
    await this.loadAll()
  },

  async onPullDownRefresh() {
    await this.loadAll()
    wx.stopPullDownRefresh()
  },

  async loadAll() {
    this.setData({ loading: true })
    try {
      await Promise.all([this.loadCredit(this.data.page), this.loadAppeals()])
    } catch (e) { showError(e) } finally { this.setData({ loading: false }) }
  },

  async loadCredit(page) {
    const data = await request('/credit?page=' + page + '&size=20')
    const user = wx.getStorageSync('seat_guard_user') || {}
    user.creditScore = data.score
    wx.setStorageSync('seat_guard_user', user)
    this.setData({
      score: data.score, threshold: data.threshold, eligible: data.eligible,
      totalElements: data.totalElements, page: data.page, totalPages: data.totalPages,
      rawRecords: data.records || [], user
    })
    this.mergeRecords()
  },

  async loadAppeals() {
    const rows = await request('/credit/appeals')
    const appealList = rows.map(a => ({
      ...a,
      statusText: APPEAL_STATUS[a.status] || a.status,
      createdText: dateTimeOf(a.createdAt),
      resolvedText: dateTimeOf(a.resolvedAt)
    }))
    this.setData({ appeals: rows, appealList })
    this.mergeRecords()
  },

  mergeRecords() {
    const byRecord = {}
    this.data.appeals.forEach(a => { byRecord[a.creditRecordId] = a })
    const records = (this.data.rawRecords || []).map(r => {
      const appeal = byRecord[r.id] || null
      return {
        ...r,
        deltaText: (r.delta > 0 ? '+' : '') + r.delta,
        timeText: dateTimeOf(r.createdAt),
        appeal,
        appealStatusText: appeal ? (APPEAL_STATUS[appeal.status] || appeal.status) : '',
        canAppeal: r.delta < 0 && !appeal
      }
    })
    this.setData({ records })
  },

  selectRecord(e) {
    const id = Number(e.currentTarget.dataset.id)
    const r = this.data.records.find(x => x.id === id)
    if (!r) return
    if (!r.canAppeal) {
      wx.showToast({ title: '每条扣分记录只能申诉一次', icon: 'none' })
      return
    }
    this.setData({ selectedRecord: r, appealReason: '' })
  },

  onAppealReason(e) { this.setData({ appealReason: e.detail.value }) },
  cancelAppeal() { this.setData({ selectedRecord: null, appealReason: '' }) },

  async submitAppeal() {
    if (this.data.submitting || !this.data.selectedRecord) return
    const reason = this.data.appealReason.trim()
    if (!reason) { wx.showToast({ title: '请填写申诉原因', icon: 'none' }); return }
    this.setData({ submitting: true })
    try {
      await request('/credit/appeals', { method: 'POST', body: { creditRecordId: this.data.selectedRecord.id, reason } })
      toast('申诉已提交，等待人工审核')
      this.setData({ selectedRecord: null, appealReason: '' })
      await this.loadAll()
    } catch (e) { showError(e) } finally { this.setData({ submitting: false }) }
  },

  async prevPage() {
    if (this.data.page <= 0) return
    try { await this.loadCredit(this.data.page - 1) } catch (e) { showError(e) }
  },

  async nextPage() {
    if (this.data.page + 1 >= this.data.totalPages) return
    try { await this.loadCredit(this.data.page + 1) } catch (e) { showError(e) }
  }
})
