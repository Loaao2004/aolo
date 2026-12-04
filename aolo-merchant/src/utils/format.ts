export function formatMoney(value?: number | null) {
  if (value === null || value === undefined) return '—'
  return `¥${Number(value).toFixed(2)}`
}

export function formatDateTime(value?: string | null) {
  if (!value) return '—'
  return value.replace('T', ' ').slice(0, 19)
}

export function formatDate(value?: string | null) {
  if (!value) return '—'
  return value.slice(0, 10)
}
