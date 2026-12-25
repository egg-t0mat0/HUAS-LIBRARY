const { request, ensureStudent, showError, toast } = require('../../utils/request')
const { dateStr, pad } = require('../../utils/format')
const { getQueue } = require('../../utils/offline')

const STATUS_MAP = {
  AVAILABLE: ['可预约', 'available'],
  RESERVED: ['已预约', 'reserved'],
  IN_USE: ['使用中', 'inuse'],
  TEMPORARY_LEAVE: ['暂离中', 'leave'],
  MAINTENANCE: ['维修', 'maint']
}

function toMinutes(t) { const a = t.split(':'); return Number(a[0]) * 60 + Number(a[1]) }
function hhmm(m) { return pad(Math.floor(m / 60)) + ':' + pad(m % 60) }

function buildStarts() {
  const now = new Date()
  const nowStr = hhmm(now.getHours() * 60 + now.getMinutes()) + ':' + pad(now.getSeconds())
  const arr = []
  for (let m = 8 * 60; m <= 21 * 60 + 30; m += 30) {
    const t = hhmm(m)
    if (t + ':00' > nowStr) arr.push(t)
  }
  return arr
}

function buildEnds(start) {
  const s = toMinutes(start)
  const arr = []
  for (let d = 30; d <= 240; d += 30) {
    if (s + d <= 22 * 60) arr.push(hhmm(s + d))
  }
  return arr
}

function todayLabel() {
  const d = new Date()
  const week = ['周日', '周一', '周二', '周三', '周四', '周五', '周六'][d.getDay()]
  return (d.getMonth() + 1) + '月' + d.getDate() + '日 · ' + week
}

Page({
  data: {
    user: {}, floors: [2, 3, 4], types: ['全部', '靠窗', '带电源', '普通'],
    selectedFloor: 2, selectedType: '全部', today:'', todayLabel: todayLabel(),
    openingStart: '08:00', openingEnd: '22:00',
    startOptions: [], endOptions: [], startIndex: 0, endIndex: 0, startValue: '', endValue: '',
    allSeats: [], seats: [], seatCount: 0, availableCount: 0, filteredCount: 0,
    displayCount: 30, onlyAvailable: false, loading: false, noSlots: false, bookingId: 0,
    offlineCount: 0, announcements: []
  },

  onLoad() {
    this.setData({ today: dateStr(new Date()) })
  },

  onShow() {
    if (!ensureStudent()) return
    this.setData({ user: wx.getStorageSync('seat_guard_user') || {}, offlineCount: getQueue().length })
    this.loadAnnouncements()
    if (this.data.startOptions.length || this.data.noSlots) this.loadSeats()
    else this.init()
  },

  async loadAnnouncements() {
    try {
      const rows = await request('/announcements')
      this.setData({ announcements: rows || [] })
    } catch (e) { /* 公告失败不阻断找座主流程 */ }
  },

  async onPullDownRefresh() {
    await this.loadSeats()
    wx.stopPullDownRefresh()
  },

  async init() {
    this.setData({ loading: true })
    try {
      const f = await request('/seats/filters')
      const starts = buildStarts()
      if (!starts.length) {
        this.setData({ noSlots: true, loading: false, startOptions: [], types: ['全部'].concat(f.seatTypes || []) })
        return
      }
      const start = starts[0]
      const ends = buildEnds(start)
      this.setData({
        floors: f.floors, types: ['全部'].concat(f.seatTypes || []),
        selectedFloor: (f.floors || []).includes(this.data.selectedFloor) ? this.data.selectedFloor : (f.floors || [2])[0],
        openingStart: f.openingStart, openingEnd: f.openingEnd,
        startOptions: starts, endOptions: ends, startIndex: 0, endIndex: 0,
        startValue: start, endValue: ends[0], noSlots: false
      })
      await this.loadSeats()
    } catch (e) {
      this.setData({ loading: false })
      showError(e)
    }
  },

  async loadSeats() {
    if (!this.data.startValue || !this.data.endValue) return
    this.setData({ loading: true })
    try {
      const q = ['floor=' + this.data.selectedFloor,
        'startTime=' + encodeURIComponent(this.data.today + 'T' + this.data.startValue + ':00'),
        'endTime=' + encodeURIComponent(this.data.today + 'T' + this.data.endValue + ':00')]
      if (this.data.selectedType !== '全部') q.push('type=' + encodeURIComponent(this.data.selectedType))
      const rows = await request('/seats?' + q.join('&'))
      const allSeats = rows.map(s => {
        const st = STATUS_MAP[s.status] || [s.status, 'available']
        const symbol = s.seatType === '靠窗' ? '窗' : s.seatType === '带电源' ? '电' : '普'
        return Object.assign({}, s, { statusLabel: st[0], statusClass: st[1], bookable: !!s.bookableForRange, symbol })
      })
      this.setData({ allSeats, displayCount: 30, offlineCount: getQueue().length })
      this.applyFilter()
    } catch (e) {
      showError(e)
    } finally {
      this.setData({ loading: false })
    }
  },

  applyFilter() {
    const all = this.data.allSeats
    const base = this.data.onlyAvailable ? all.filter(s => s.bookable) : all
    this.setData({
      seats: base.slice(0, this.data.displayCount),
      seatCount: all.length, availableCount: all.filter(s => s.bookable).length, filteredCount: base.length
    })
  },

  selectFloor(e) {
    const v = Number(e.currentTarget.dataset.floor)
    if (v === this.data.selectedFloor) return
    this.setData({ selectedFloor: v }, () => { this.applyFilter(); this.loadSeats() })
  },

  selectType(e) {
    const v = e.currentTarget.dataset.type
    if (v === this.data.selectedType) return
    this.setData({ selectedType: v }, () => this.loadSeats())
  },

  onStartChange(e) {
    const idx = Number(e.detail.value)
    const start = this.data.startOptions[idx]
    const ends = buildEnds(start)
    this.setData({ startIndex: idx, startValue: start, endOptions: ends, endIndex: 0, endValue: ends[0] }, () => this.loadSeats())
  },

  onEndChange(e) {
    const idx = Number(e.detail.value)
    this.setData({ endIndex: idx, endValue: this.data.endOptions[idx] }, () => this.loadSeats())
  },

  toggleOnlyFree() {
    const v = !this.data.onlyAvailable
    this.setData({ onlyAvailable: v, displayCount: 30 }, () => this.applyFilter())
  },

  showMore() {
    this.setData({ displayCount: this.data.displayCount + 30 }, () => this.applyFilter())
  },

  book(e) {
    const id = Number(e.currentTarget.dataset.id)
    if (this.data.bookingId) return
    const seat = this.data.allSeats.find(x => x.id === id)
    if (!seat) return
    if (!seat.bookable) {
      wx.showToast({ title: '这个座位在所选时段不可预约', icon: 'none' })
      return
    }
    const timeText = this.data.startValue + '–' + this.data.endValue
    const that = this
    wx.showModal({
      title: '确认预约',
      content: '预约 ' + seat.seatCode + '（' + seat.areaName + '）\n' + timeText + ' · 今天\n\n请在开始后 15 分钟内到座扫码签到，开始前可取消。',
      confirmText: '确认预约', confirmColor: '#2C5A4D',
      success(res) {
        if (!res.confirm) return
        that.doBook(seat)
      }
    })
  },

  async doBook(seat) {
    this.setData({ bookingId: seat.id })
    try {
      const r = await request('/reservations', { method: 'POST', body: {
        seatId: seat.id,
        startTime: this.data.today + 'T' + this.data.startValue + ':00',
        endTime: this.data.today + 'T' + this.data.endValue + ':00'
      }})
      toast('预约成功')
      wx.navigateTo({ url: '/pages/reservation/reservation?id=' + r.id })
    } catch (e) {
      showError(e)
      await this.loadSeats()
    } finally {
      this.setData({ bookingId: 0 })
    }
  },

  goReservations() {
    wx.reLaunch({ url: '/pages/reservations/reservations' })
  }
})
