const { request } = require('../../utils/request')

Component({
  properties: { active: { type: String, value: 'seats' } },
  data: {
    tabs: [
      { key: 'seats', label: '找座', icon: '▦', path: '/pages/seats/seats' },
      { key: 'reservations', label: '我的预约', icon: '◷', path: '/pages/reservations/reservations' },
      { key: 'messages', label: '消息', icon: '✉', path: '/pages/messages/messages' },
      { key: 'credit', label: '信用', icon: '✦', path: '/pages/credit/credit' },
      { key: 'profile', label: '我的', icon: '◉', path: '/pages/profile/profile' }
    ],
    unreadCount: 0
  },
  attached() { this.refresh() },
  pageLifetimes: { show() { this.refresh() } },
  methods: {
    refresh() {
      request('/notifications').then(res => this.setData({ unreadCount: (res && res.unreadCount) || 0 })).catch(() => {})
    },
    go(e) {
      const tab = e.currentTarget.dataset.tab
      if (tab.key === this.properties.active) return
      wx.reLaunch({ url: tab.path })
    }
  }
})
