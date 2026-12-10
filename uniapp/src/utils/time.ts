/** 时间与时长格式化工具，全部按设备本地时区计算。 */

export function pad2(n: number): string {
  return n < 10 ? `0${n}` : String(n)
}

/** 秒 → 人类可读时长：45秒 / 25分钟 / 1小时5分 */
export function fmtDuration(sec: number): string {
  const s = Math.max(0, Math.round(sec || 0))
  if (s < 60) return `${s}秒`
  const m = Math.floor(s / 60)
  if (m < 60) return `${m}分钟`
  const h = Math.floor(m / 60)
  const rest = m % 60
  return rest ? `${h}小时${rest}分` : `${h}小时`
}

/** 毫秒 → mm:ss（向上取整，保证倒计时最后一秒显示 00:01） */
export function fmtClock(ms: number): string {
  const total = Math.max(0, Math.ceil(ms / 1000))
  return `${pad2(Math.floor(total / 60))}:${pad2(total % 60)}`
}

/** 本地日期字符串 YYYY-MM-DD */
export function dateStr(d: Date = new Date()): string {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`
}

export function addDays(d: Date, n: number): Date {
  const copy = new Date(d)
  copy.setDate(copy.getDate() + n)
  return copy
}

/** 本周范围（周一开始） */
export function weekRange(): { from: string; to: string } {
  const now = new Date()
  const day = now.getDay() === 0 ? 7 : now.getDay()
  const start = addDays(now, 1 - day)
  return { from: dateStr(start), to: dateStr(now) }
}

/** 本月范围 */
export function monthRange(): { from: string; to: string } {
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), 1)
  return { from: dateStr(start), to: dateStr(now) }
}

/** ISO Instant → 本地 "MM-DD HH:mm" */
export function fmtDateTime(iso: string): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return `${pad2(d.getMonth() + 1)}-${pad2(d.getDate())} ${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

/** ISO Instant → 本地 "HH:mm" */
export function fmtTime(iso: string): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return iso
  return `${pad2(d.getHours())}:${pad2(d.getMinutes())}`
}

/** 分钟 → "1h20m" / "45m" */
export function fmtMin(minutes: number): string {
  const value = Math.max(0, Math.round(minutes || 0))
  const h = Math.floor(value / 60)
  const m = value % 60
  return h ? `${h}h${m ? `${m}m` : ''}` : `${m}m`
}

export type Period = 'day' | 'week' | 'month'

/** 当天 00:00 */
export function startOfDay(d: Date): Date {
  return new Date(d.getFullYear(), d.getMonth(), d.getDate())
}

/** 周期起点：日=当天，周=周一，月=1 号 */
export function periodStart(anchor: Date, period: Period): Date {
  const day = startOfDay(anchor)
  if (period === 'week') {
    const weekday = day.getDay() === 0 ? 7 : day.getDay()
    return addDays(day, 1 - weekday)
  }
  if (period === 'month') return new Date(day.getFullYear(), day.getMonth(), 1)
  return day
}

/** 周期结束（不含）：日=明天，周=下周一，月=下月 1 号 */
export function periodEnd(anchor: Date, period: Period): Date {
  const start = periodStart(anchor, period)
  if (period === 'week') return addDays(start, 7)
  if (period === 'month') return new Date(start.getFullYear(), start.getMonth() + 1, 1)
  return addDays(start, 1)
}

export function isCurrentPeriod(anchor: Date, period: Period): boolean {
  const now = new Date()
  return now >= periodStart(anchor, period) && now < periodEnd(anchor, period)
}

/** 周期内最后一个自然日；当前周期截止到今天，避免未来日期进图表 */
export function lastDayOfPeriod(anchor: Date, period: Period): Date {
  const start = periodStart(anchor, period)
  const last = addDays(periodEnd(anchor, period), -1)
  if (last < start) return start
  return last > new Date() ? startOfDay(new Date()) : last
}

export function periodLabel(anchor: Date, period: Period): string {
  if (isCurrentPeriod(anchor, period)) {
    return period === 'day' ? '今天' : period === 'week' ? '本周' : '本月'
  }
  if (period === 'day') return `${anchor.getMonth() + 1}月${anchor.getDate()}日`
  if (period === 'month') return `${anchor.getFullYear()}年${anchor.getMonth() + 1}月`
  const start = periodStart(anchor, 'week')
  const end = addDays(start, 6)
  return `${start.getMonth() + 1}/${start.getDate()} - ${end.getMonth() + 1}/${end.getDate()}`
}

/** 日期键 → 今天 / 昨天 / M月D日 */
export function dayLabel(key: string): string {
  const today = dateStr()
  const yesterday = dateStr(addDays(new Date(), -1))
  if (key === today) return '今天'
  if (key === yesterday) return '昨天'
  const d = new Date(`${key}T00:00:00`)
  if (Number.isNaN(d.getTime())) return key
  return `${d.getMonth() + 1}月${d.getDate()}日`
}

/** 解析 YYYY-MM-DD 为本地日期 */
export function parseDate(key: string): Date {
  return new Date(`${key}T00:00:00`)
}