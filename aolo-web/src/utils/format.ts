export function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

export function formatMoney(value?: number | null): string {
  if (value === null || value === undefined) return '¥0.00'
  return `¥${Number(value).toFixed(2)}`
}

export function formatPriceRange(min?: number | null, max?: number | null): string {
  const lo = Number(min ?? 0)
  const hi = Number(max ?? 0)
  if (!hi || lo === hi) return formatMoney(lo)
  return `${formatMoney(lo)} – ${formatMoney(hi)}`
}

export const ORDER_STATUS: Record<string, string> = {
  UNPAID: '待支付',
  PAID: '待发货',
  COMPLETED: '已完成',
  CLOSED: '已关闭',
  REFUNDED: '已退款',
}

export const SUB_ORDER_STATUS: Record<string, string> = {
  UNPAID: '待支付',
  TO_SHIP: '待发货',
  SHIPPED: '待收货',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  REFUNDED: '已退款',
  PARTIAL_REFUNDED: '部分退款',
}

export function statusTone(status?: string | null): 'green' | 'orange' | 'red' | 'gray' | 'blue' {
  switch (status) {
    case 'COMPLETED':
    case 'REFUNDED':
    case 'ON_SALE':
      return 'green'
    case 'PAID':
    case 'TO_SHIP':
    case 'SHIPPED':
      return 'blue'
    case 'UNPAID':
      return 'orange'
    case 'CLOSED':
    case 'CANCELLED':
    case 'PARTIAL_REFUNDED':
    case 'DISABLED':
    case 'OFF_SALE':
      return 'gray'
    default:
      return 'red'
  }
}

/** 只保留安全标签与属性，去掉 script/style/iframe 及 on* 事件和 javascript: 链接 */
export function sanitizeHtml(html?: string | null): string {
  if (!html) return ''
  const doc = new DOMParser().parseFromString(html, 'text/html')
  doc.querySelectorAll('script,style,iframe,object,embed,link,meta').forEach((el) => el.remove())
  doc.querySelectorAll('*').forEach((el) => {
    for (const attr of Array.from(el.attributes)) {
      const name = attr.name.toLowerCase()
      const value = attr.value.trim().toLowerCase()
      if (name.startsWith('on')) el.removeAttribute(attr.name)
      if ((name === 'href' || name === 'src') && value.startsWith('javascript:')) el.removeAttribute(attr.name)
    }
  })
  return doc.body.innerHTML
}

export function specEntries(specJson?: Record<string, string> | string | null, specText?: string | null): [string, string][] {
  if (!specJson) return []
  let obj: Record<string, string>
  if (typeof specJson === 'string') {
    try {
      obj = JSON.parse(specJson) as Record<string, string>
    } catch {
      return []
    }
  } else {
    obj = specJson
  }
  const entries = Object.entries(obj)
  if (entries.length) return entries
  return specText ? [['规格', specText]] : []
}
