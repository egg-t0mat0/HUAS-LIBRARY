const { request, showError } = require('../../utils/request')

Page({
  data: {
    username: '202514060320',
    password: 'Student@123',
    loading: false,
    showPwd: false
  },
  onUsername(e) { this.setData({ username: e.detail.value }) },
  onPassword(e) { this.setData({ password: e.detail.value }) },
  togglePwd() { this.setData({ showPwd: !this.data.showPwd }) },
  quick(e) {
    const u = e.currentTarget.dataset.user
    this.setData({ username: u, password: 'Student@123' })
  },
  async submit() {
    if (this.data.loading) return
    const username = this.data.username.trim()
    const password = this.data.password
    if (!username || !password) {
      wx.showToast({ title: '请输入学号和密码', icon: 'none' })
      return
    }
    this.setData({ loading: true })
    try {
      const data = await request('/auth/login', { method: 'POST', body: { username, password } })
      if (!data.user || data.user.role !== 'STUDENT') {
        wx.showModal({ title: '账号角色提示', content: '这是管理员账号，请使用学生演示账号登录，或到管理后台登录。', showCancel: false })
        return
      }
      wx.setStorageSync('seat_guard_token', data.token)
      wx.setStorageSync('seat_guard_user', data.user)
      wx.reLaunch({ url: '/pages/seats/seats' })
    } catch (err) {
      showError(err)
    } finally {
      this.setData({ loading: false })
    }
  }
})
