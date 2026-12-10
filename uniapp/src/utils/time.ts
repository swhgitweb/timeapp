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