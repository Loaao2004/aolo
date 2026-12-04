/** 展示层格式化：时间、金额、状态文案与主题色 */

export function formatDateTime(value?: string | null): string {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}`
}

export function formatMoney(value?: number | null): string {
  if (value === null || value === undefined) return '—'
  return `¥${Number(value).toFixed(2)}`
}

export function formatPriceRange(min?: number | null, max?: number | null): string {
  if (min === null || min === undefined) return '—'
  if (max === null || max === undefined || max === min) return formatMoney(min)
  return `${formatMoney(min)} ~ ${formatMoney(max)}`
}

export const MERCHANT_STATUS: Record<string, string> = {
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
}

export const AUDIT_STATUS: Record<string, string> = {
  DRAFT: '草稿',
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
}

export const SALE_STATUS: Record<string, string> = {
  ON_SALE: '在售',
  OFF_SHELF: '已下架',
  OFF_SALE: '已下架',
  DRAFT: '草稿',
}

export const CATEGORY_STATUS: Record<string, string> = {
  NORMAL: '启用',
  DISABLED: '停用',
}

export function statusTone(value: string, kind: 'merchant' | 'audit' | 'category' | 'sale' = 'audit'): string {
  if (kind === 'category') return value === 'NORMAL' ? 'normal' : 'disabled'
  if (kind === 'sale') return value === 'ON_SALE' ? 'on-sale' : 'off-sale'
  if (kind === 'merchant') return value === 'PENDING' ? 'pending' : value === 'APPROVED' ? 'approved' : 'rejected'
  if (value === 'DRAFT') return 'draft'
  return value === 'PENDING' ? 'pending' : value === 'APPROVED' ? 'approved' : 'rejected'
}

/** 极简富文本清洗：去掉脚本、事件属性、危险协议，供商品详情展示使用 */
export function sanitizeHtml(html: string): string {
  if (!html) return ''
  const doc = new DOMParser().parseFromString(html, 'text/html')
  doc.querySelectorAll('script, style, iframe, object, embed, link, meta').forEach((el) => el.remove())
  doc.querySelectorAll('*').forEach((el) => {
    Array.from(el.attributes).forEach((attr) => {
      const name = attr.name.toLowerCase()
      const value = attr.value.trim().toLowerCase()
      if (name.startsWith('on')) el.removeAttribute(attr.name)
      if ((name === 'href' || name === 'src') && value.startsWith('javascript:')) el.removeAttribute(attr.name)
    })
  })
  return doc.body.innerHTML
}

export const ACCOUNT_STATUS: Record<string, string> = {
  APPROVED: '正常',
  DISABLED: '已禁用',
  PENDING: '待审核',
  REJECTED: '已驳回',
}

export const ORDER_STATUS: Record<string, string> = {
  UNPAID: '待支付',
  PAID: '已支付',
  COMPLETED: '已完成',
  CLOSED: '已关闭',
}

export const SUB_ORDER_STATUS: Record<string, string> = {
  UNPAID: '待支付',
  TO_SHIP: '待发货',
  SHIPPED: '已发货',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}

export const COMMISSION_STATUS: Record<string, string> = {
  PENDING: '待结算',
  SETTLED: '已结算',
}
