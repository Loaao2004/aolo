import { ElMessage } from 'element-plus'

function fileNameFrom(disposition: string | null, fallback: string) {
  if (!disposition) return fallback
  const star = disposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (star) {
    try { return decodeURIComponent(star[1]) } catch { /* noop */ }
  }
  const plain = disposition.match(/filename="?([^";]+)"?/i)
  return plain ? plain[1] : fallback
}

/** 下载服务端生成的 xlsx（带鉴权与后端错误提示） */
export async function downloadXlsx(url: string, params: Record<string, unknown>, fallbackName: string) {
  const search = new URLSearchParams()
  Object.entries(params).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') search.set(k, String(v))
  })
  const token = localStorage.getItem('aolo-merchant-token')
  const res = await fetch(`/api${url}${search.toString() ? `?${search}` : ''}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
  if (!res.ok) {
    let msg = `导出失败（${res.status}）`
    try {
      const body = await res.json()
      if (body?.msg) msg = body.msg
    } catch { /* 非 JSON */ }
    ElMessage.error(msg)
    return
  }
  const blob = await res.blob()
  const name = fileNameFrom(res.headers.get('content-disposition'), fallbackName)
  const objectUrl = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = objectUrl
  a.download = name
  document.body.appendChild(a)
  a.click()
  a.remove()
  setTimeout(() => URL.revokeObjectURL(objectUrl), 1000)
  ElMessage.success(`已导出 ${name}`)
}
