import type { App } from 'vue'

export type ErrorKind = 'runtime' | 'promise' | 'request'

export interface ErrorReport {
  id: string
  app: string
  kind: ErrorKind
  message: string
  detail: string
  route: string
  role: string
  status?: number
  url: string
  time: string
}

interface ReporterOptions {
  app: string
  getRoute: () => string
  getRole: () => string
}

const STORAGE_KEY = 'aolo-error-log'
const MAX_RECORDS = 50
const MAX_TEXT = 1000

const MASK_RULES: Array<[RegExp, string]> = [
  [/Bearer\s+[\w.~+/=-]+/gi, 'Bearer ***'],
  [/([?&](?:token|access_token|satoken|password)=)[^&\s]+/gi, '$1***'],
  [/(\b(?:token|access_token|satoken|password)\s*[:=]\s*["']?)[^\s&,;"']+/gi, '$1***'],
  [/("?(?:token|accessToken|refreshToken|password|oldPassword|newPassword|satoken|authorization|secret)"?\s*[:=]\s*")[^"]*(")/gi, '$1***$2'],
  [/("?(?:token|accessToken|refreshToken|password|oldPassword|newPassword|satoken|authorization|secret)"?\s*[:=]\s*')[^']*(')/gi, "$1***$2"],
]

let options: ReporterOptions = {
  app: 'aolo',
  getRoute: () => window.location.pathname,
  getRole: () => 'UNKNOWN',
}
let installed = false

export function maskSensitive(input: unknown): string {
  let text: string
  try {
    text = typeof input === 'string' ? input : JSON.stringify(input)
  } catch {
    text = String(input)
  }
  if (!text) return ''
  for (const [rule, replacement] of MASK_RULES) text = text.replace(rule, replacement)
  return text.slice(0, MAX_TEXT)
}

export function listErrorReports(): ErrorReport[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    const list = raw ? (JSON.parse(raw) as ErrorReport[]) : []
    return Array.isArray(list) ? list : []
  } catch {
    return []
  }
}

export function clearErrorReports(): void {
  try {
    localStorage.removeItem(STORAGE_KEY)
  } catch {
    /* 存储不可用时忽略 */
  }
}

function safeRoute(): string {
  try {
    return options.getRoute() || window.location.pathname
  } catch {
    return window.location.pathname
  }
}

function safeRole(): string {
  try {
    return options.getRole() || 'UNKNOWN'
  } catch {
    return 'UNKNOWN'
  }
}

export function reportError(
  error: unknown,
  extra: { kind?: ErrorKind; status?: number; url?: string } = {},
): ErrorReport | null {
  try {
    const kind = extra.kind ?? 'runtime'
    const err = error as { message?: string; stack?: string } | null
    const baseMessage = err?.message || (typeof error === 'string' ? error : String(error))
    const message = maskSensitive(kind === 'request' ? `${extra.status ?? ''} ${baseMessage}`.trim() : baseMessage)
    const entry: ErrorReport = {
      id: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
      app: options.app,
      kind,
      message: message || '未知错误',
      detail: maskSensitive(err?.stack || ''),
      route: safeRoute(),
      role: safeRole(),
      status: extra.status,
      url: extra.url ? maskSensitive(extra.url) : window.location.href.split('?')[0],
      time: new Date().toISOString(),
    }
    // 控制台可见，便于本地排查与验收
    console.error('[aolo-error]', entry)
    try {
      const list = [entry, ...listErrorReports()].slice(0, MAX_RECORDS)
      localStorage.setItem(STORAGE_KEY, JSON.stringify(list))
    } catch {
      /* localStorage 满或不可用时只保留控制台输出 */
    }
    return entry
  } catch {
    return null
  }
}

export function installErrorReporter(config: ReporterOptions & { vueApp?: App }): void {
  options = { app: config.app, getRoute: config.getRoute, getRole: config.getRole }

  if (config.vueApp) {
    config.vueApp.config.errorHandler = (err, _instance, info) => {
      reportError(err instanceof Error ? err : String(err), { kind: 'runtime' })
      console.error('[aolo-error] vue:', info)
    }
  }

  if (installed) return
  installed = true

  window.addEventListener('error', (event) => {
    if (event.error) reportError(event.error, { kind: 'runtime' })
    else reportError(`${event.message} @ ${event.filename}:${event.lineno}:${event.colno}`, { kind: 'runtime' })
  })

  window.addEventListener('unhandledrejection', (event) => {
    reportError(event.reason ?? '未处理的 Promise 拒绝', { kind: 'promise' })
  })

  // 方便在控制台/自动化里读取最近错误
  ;(window as unknown as Record<string, unknown>).__aoloErrorReports = listErrorReports
}
