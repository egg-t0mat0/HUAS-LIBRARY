const { BASE_URL } = require('./config')

function currentUser() {
  return wx.getStorageSync('seat_guard_user') || null
}

function request(path, options) {
  options = options || {}
  return new Promise((resolve, reject) => {
    const headers = { 'content-type': 'application/json' }
    const token = wx.getStorageSync('seat_guard_token')
    if (token) headers.Authorization = 'Bearer ' + token
    wx.request({
      url: BASE_URL + '/api' + path,
      method: options.method || 'GET',
      data: options.body,
      header: headers,
      timeout: options.timeout || 12000,
      success(res) {
        if (res.statusCode >= 200 && res.statusCode < 300) {
          resolve(res.data)
          return
        }
        const err = new Error((res.data && res.data.message) || ('请求失败（' + res.statusCode + '）'))
        err.statusCode = res.statusCode
        if (res.statusCode === 401 && path !== '/auth/login') {
          wx.removeStorageSync('seat_guard_token')
          wx.removeStorageSync('seat_guard_user')
          wx.reLaunch({ url: '/pages/login/login' })
        }
        reject(err)
      },
      fail() {
        const err = new Error('网络连接失败：请确认电脑上的后端已启动，或稍后重试。')
        err.isNetworkError = true
        reject(err)
      }
    })
  })
}

function ensureStudent() {
  const token = wx.getStorageSync('seat_guard_token')
  const user = currentUser()
  if (!token || !user || user.role !== 'STUDENT') {
    wx.reLaunch({ url: '/pages/login/login' })
    return false
  }
  return true
}

function showError(err) {
  const msg = typeof err === 'string' ? err : (err && err.message) || '操作失败，请稍后重试'
  wx.showModal({ title: '提示', content: msg, showCancel: false, confirmText: '知道了', confirmColor: '#2C5A4D' })
}

function toast(title) {
  wx.showToast({ title: title || '操作成功', icon: 'none', duration: 1800 })
}

module.exports = { BASE_URL, request, currentUser, ensureStudent, showError, toast }
