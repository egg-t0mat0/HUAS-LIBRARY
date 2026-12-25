const { request, ensureStudent, showError, toast } = require('../../utils/request')

const DEMO_PASSWORD = 'Student@123'

function usageText(minutes) {
  const m = Math.max(0, Number(minutes) || 0)
  if (m >= 60) {
    const h = Math.floor(m / 60)
    const rest = m % 60
    return h + ' 小时' + (rest ? ' ' + rest + ' 分钟' : '')
  }
  return m + ' 分钟'
}

Page({
  data: { user: {}, p: null, loading: true, switching: false, usageText: '0 分钟', avatar: '学' },

  async onShow() {
    if (!ensureStudent()) return
    const user = wx.getStorageSync('seat_guard_user') || {}
    this.setData({ user, avatar: (user.name || '学').slice(0, 1) })
    await this.load()
  },

  async onPullDownRefresh() {
    await this.load()
    wx.stopPullDownRefresh()
  },

  async load() {
    this.setData({ loading: true })
    try {
      const p = await request('/profile')
      const user = wx.getStorageSync('seat_guard_user') || {}
      user.creditScore = p.creditScore
      wx.setStorageSync('seat_guard_user', user)
      this.setData({ p, user, usageText: usageText(p.totalUsageMinutes), avatar: (p.name || '学').slice(0, 1) })
    } catch (e) { showError(e) } finally { this.setData({ loading: false }) }
  },

  go(e) {
    wx.reLaunch({ url: e.currentTarget.dataset.url })
  },

  logout() {
    wx.showModal({
      title: '退出登录',
      content: '退出后需要重新选择学生账号登录。预约、信用分和消息数据仍会保留在后端数据库中。',
      confirmText: '退出',
      confirmColor: '#b13c44',
      success: (res) => {
        if (!res.confirm) return
        wx.removeStorageSync('seat_guard_token')
        wx.removeStorageSync('seat_guard_user')
        wx.reLaunch({ url: '/pages/login/login' })
      }
    })
  },

  switchAccount(e) {
    if (this.data.switching) return
    const username = e.currentTarget.dataset.username
    if (username === this.data.user.username) return
    const label = username === '202514060322' ? '王同学（信用受限演示）' : '别海月（主演示）'
    wx.showModal({
      title: '切换演示账号',
      content: '将退出当前账号并切换到 ' + label + '。这是本地课程演示的快捷切换。',
      confirmText: '切换',
      confirmColor: '#2C5A4D',
      success: async (res) => {
        if (!res.confirm) return
        this.setData({ switching: true })
        try {
          const data = await request('/auth/login', { method: 'POST', body: { username, password: DEMO_PASSWORD } })
          if (!data.user || data.user.role !== 'STUDENT') {
            wx.showModal({ title: '切换失败', content: '目标账号不是学生演示账号。', showCancel: false })
            return
          }
          wx.setStorageSync('seat_guard_token', data.token)
          wx.setStorageSync('seat_guard_user', data.user)
          toast('已切换到 ' + data.user.name)
          wx.reLaunch({ url: '/pages/seats/seats' })
        } catch (err) { showError(err) } finally { this.setData({ switching: false }) }
      }
    })
  }
})
