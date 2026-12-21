<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import { createOpsTicket, getOpsAlerts, getOpsStatus, type OpsAlerts, type OpsStatus } from '@/api/ops'
import { formatDateTime } from '@/utils/format'

type TabKey = 'overview' | 'microservices' | 'alerts'

const TABS: { key: TabKey; label: string; icon: string }[] = [
  { key: 'overview', label: '后端服务总览', icon: 'dashboard' },
  { key: 'microservices', label: '通知域与网关', icon: 'git-branch' },
  { key: 'alerts', label: '告警中心', icon: 'alert-triangle' },
]

const loading = ref(false)
const status = ref<OpsStatus | null>(null)
const activeTab = ref<TabKey>('overview')

/** 内嵌票据 Cookie 签发成功后才设置 iframe 地址，避免无票据 401 */
const frameReady = ref(false)
const frameKey = ref(0)
const iframeLoading = ref(false)

const alertsLoading = ref(false)
const alertsInfo = ref<OpsAlerts>({ monitoringEnabled: false, message: '', alerts: [], totalRules: 0 })

const dashboards = computed(() => status.value?.dashboards ?? [])
const currentDashboard = computed(() => dashboards.value.find((item) => item.key === activeTab.value))
const frameSrc = computed(() => (frameReady.value && currentDashboard.value ? currentDashboard.value.path : ''))
const alerts = computed(() => alertsInfo.value.alerts ?? [])
const firingCount = computed(() => alerts.value.filter((item) => item.state === 'firing').length)

function severityTag(severity: string) {
  if (severity === 'critical') return 'danger'
  if (severity === 'warning') return 'warning'
  return 'info'
}

function formatAlertTime(value: string) {
  if (!value) return '—'
  const formatted = formatDateTime(value)
  return formatted || value
}

async function loadAlerts() {
  alertsLoading.value = true
  try {
    alertsInfo.value = await getOpsAlerts()
  } catch {
    alertsInfo.value = { monitoringEnabled: false, message: '告警数据暂时不可用', alerts: [], totalRules: 0 }
  } finally {
    alertsLoading.value = false
  }
}

async function issueTicket() {
  await createOpsTicket()
  frameReady.value = true
}

/** 刷新状态：监控启用则签发内嵌票据并加载看板 + 告警 */
async function refreshAll() {
  loading.value = true
  frameReady.value = false
  iframeLoading.value = false
  try {
    const result = await getOpsStatus()
    status.value = result
    if (!result.monitoringEnabled) {
      alertsInfo.value = { monitoringEnabled: false, message: '', alerts: [], totalRules: 0 }
      return
    }
    await issueTicket()
    if (activeTab.value === 'alerts') {
      await loadAlerts()
    } else {
      frameKey.value += 1
      iframeLoading.value = true
    }
    // 顶部告警数先取一次，未切到告警页也能看到当前活动告警数
    if (activeTab.value !== 'alerts') {
      loadAlerts().catch(() => undefined)
    }
  } finally {
    loading.value = false
  }
}

async function selectTab(key: TabKey) {
  if (activeTab.value === key) {
    if (key === 'alerts') loadAlerts()
    return
  }
  activeTab.value = key
  if (key === 'alerts') {
    await loadAlerts()
    return
  }
  try {
    await issueTicket()
    frameKey.value += 1
    iframeLoading.value = true
  } catch {
    frameReady.value = false
  }
}

async function reloadFrame() {
  try {
    await issueTicket()
    frameKey.value += 1
    iframeLoading.value = true
  } catch {
    frameReady.value = false
  }
}

function openFrameWindow() {
  if (!currentDashboard.value) return
  window.open(currentDashboard.value.path, '_blank', 'noopener')
}

onMounted(refreshAll)
</script>

<template>
  <div class="page ops-page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Operations</span>
        <h1 class="page-title">运维监管</h1>
        <p class="page-sub">仅超级管理员可见 · Prometheus 指标采集与 Grafana 中文看板 / 统一告警</p>
      </div>
      <div class="page-actions">
        <span v-if="status" class="status-pill" :class="{ 'is-on': status.monitoringEnabled, 'is-off': !status.monitoringEnabled }">
          <span class="dot" />{{ status.monitoringEnabled ? '监控服务运行中' : '监控服务未启用' }}
        </span>
        <el-button :loading="loading" @click="refreshAll">刷新</el-button>
      </div>
    </header>

    <section class="summary-grid">
      <div class="summary-card">
        <div class="summary-label">监控服务</div>
        <div class="summary-value">{{ status ? (status.monitoringEnabled ? '正常' : '未启用') : '加载中' }}</div>
        <div class="summary-note">{{ status?.message || '正在探测 Prometheus / Grafana' }}</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">Prometheus</div>
        <div class="summary-value">
          <span class="mini-dot" :class="status?.prometheusReachable ? 'ok' : 'bad'" />
          {{ status?.prometheusReachable ? '在线' : '离线' }}
        </div>
        <div class="summary-note">6 个服务指标采集，每 5 秒抓取</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">Grafana</div>
        <div class="summary-value">
          <span class="mini-dot" :class="status?.grafanaReachable ? 'ok' : 'bad'" />
          {{ status?.grafanaReachable ? '在线' : '离线' }}
        </div>
        <div class="summary-note">预置 2 张中文看板，共 28 个面板</div>
      </div>
      <div class="summary-card">
        <div class="summary-label">当前活动告警</div>
        <div class="summary-value" :class="{ 'is-danger': firingCount > 0 }">{{ firingCount }}</div>
        <div class="summary-note">已配置 {{ alertsInfo.totalRules }} 条 Grafana 告警规则</div>
      </div>
    </section>

    <div v-if="loading && !status" class="ops-placeholder card">正在加载运维监控状态…</div>

    <div v-else-if="!status?.monitoringEnabled" class="ops-placeholder card">
      <AppIcon name="alert-triangle" :size="24" />
      <div class="ph-title">监控服务未启用</div>
      <p class="ph-desc">{{ status?.message || '请先启动 observability（Prometheus + Grafana）后点击刷新。' }}</p>
      <el-button type="primary" :loading="loading" @click="refreshAll">刷新状态</el-button>
    </div>

    <template v-else>
      <div class="ops-tabs" role="tablist">
        <button
          v-for="tab in TABS"
          :key="tab.key"
          type="button"
          role="tab"
          class="ops-tab"
          :class="{ 'is-active': activeTab === tab.key }"
          :aria-selected="activeTab === tab.key"
          @click="selectTab(tab.key)"
        >
          <AppIcon :name="tab.icon" :size="16" />{{ tab.label }}
          <span v-if="tab.key === 'alerts' && firingCount > 0" class="tab-badge">{{ firingCount }}</span>
        </button>
      </div>

      <section v-if="activeTab !== 'alerts'" class="board-card card">
        <div class="board-head">
          <div>
            <div class="board-title">{{ currentDashboard?.title || '监控看板' }}</div>
            <div class="board-sub">Grafana 只读看板（Viewer 身份）· 自动刷新 30 秒</div>
          </div>
          <div class="board-actions">
            <el-button size="small" :loading="iframeLoading" @click="reloadFrame">重新加载</el-button>
            <el-button size="small" @click="openFrameWindow">新窗口打开</el-button>
          </div>
        </div>
        <div class="frame-wrap">
          <div v-if="iframeLoading" class="frame-loading">正在加载看板…</div>
          <iframe
            v-if="frameSrc"
            :key="frameKey"
            :src="frameSrc"
            class="ops-frame"
            title="运维监控看板"
            @load="iframeLoading = false"
          />
        </div>
      </section>

      <section v-else class="card alerts-card">
        <div class="card-head">
          <div class="card-title">告警中心 <span>Grafana Alerting · 当前活动告警</span></div>
          <el-button size="small" :loading="alertsLoading" @click="loadAlerts">刷新告警</el-button>
        </div>
        <div class="card-body">
          <el-alert
            v-if="alertsInfo.message"
            :title="alertsInfo.message"
            type="warning"
            :closable="false"
            show-icon
            class="alerts-msg"
          />
          <div v-if="!alerts.length" class="empty-alerts">
            <AppIcon name="check-circle" :size="22" />
            <div>
              <div class="empty-title">当前没有活动告警</div>
              <div class="empty-desc">已配置 {{ alertsInfo.totalRules }} 条 Grafana Alerting 规则，均处于正常状态</div>
            </div>
          </div>
          <el-table v-else :data="alerts" stripe>
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="row.state === 'firing' ? 'danger' : 'warning'" effect="plain">{{ row.stateLabel }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="级别" width="90">
              <template #default="{ row }">
                <el-tag :type="severityTag(row.severity)" effect="light">{{ row.severityLabel }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="name" label="告警名称" min-width="180" />
            <el-table-column prop="summary" label="告警摘要" min-width="260" show-overflow-tooltip />
            <el-table-column label="触发时间" width="180">
              <template #default="{ row }">{{ formatAlertTime(row.activeAt) }}</template>
            </el-table-column>
          </el-table>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.ops-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.status-pill {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 12px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--sub);
  font-size: 12px;
  font-weight: 600;
}

.status-pill .dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--muted);
}

.status-pill.is-on {
  border-color: rgba(62, 124, 89, 0.35);
  background: var(--success-soft);
  color: var(--success);
}

.status-pill.is-on .dot {
  background: var(--success);
}

.status-pill.is-off {
  border-color: rgba(183, 121, 31, 0.35);
  background: var(--warning-soft);
  color: var(--warning);
}

.status-pill.is-off .dot {
  background: var(--warning);
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.summary-card {
  padding: 16px 18px;
  border: 1px solid var(--border);
  border-radius: var(--radius-card);
  background: var(--surface);
  box-shadow: var(--shadow-sm);
}

.summary-label {
  font-size: 12px;
  color: var(--muted);
  letter-spacing: 0.02em;
}

.summary-value {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-top: 8px;
  font-family: var(--font-display);
  font-size: 24px;
  font-weight: 700;
  color: var(--ink);
  line-height: 1.2;
}

.summary-value.is-danger {
  color: var(--danger);
}

.summary-note {
  margin-top: 7px;
  min-height: 18px;
  font-size: 12px;
  color: var(--sub);
  line-height: 1.5;
}

.mini-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--muted);
}

.mini-dot.ok {
  background: var(--success);
}

.mini-dot.bad {
  background: var(--danger);
}

.ops-placeholder {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 320px;
  padding: 40px 24px;
  text-align: center;
  color: var(--sub);
}

.ph-title {
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 700;
  color: var(--ink);
}

.ph-desc {
  margin: 0 0 6px;
  max-width: 480px;
  font-size: 13px;
  line-height: 1.7;
  color: var(--sub);
}

.ops-tabs {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px;
  border: 1px solid var(--border);
  border-radius: 12px;
  background: var(--surface-warm);
  align-self: flex-start;
  flex-wrap: wrap;
}

.ops-tab {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 14px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--sub);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.18s var(--ease), color 0.18s var(--ease);
}

.ops-tab:hover {
  color: var(--ink);
  background: rgba(227, 93, 47, 0.06);
}

.ops-tab.is-active {
  background: var(--surface);
  color: var(--primary-deep);
  box-shadow: var(--shadow-sm);
}

.tab-badge {
  display: inline-grid;
  place-items: center;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--danger);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
}

.board-card {
  padding: 0;
  overflow: hidden;
}

.board-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--border);
  background: var(--surface-warm);
}

.board-title {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
  color: var(--ink);
}

.board-sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--muted);
}

.board-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.frame-wrap {
  position: relative;
  height: clamp(520px, calc(100vh - 360px), 900px);
  background: #f3f0ea;
}

.ops-frame {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
  background: #fff;
}

.frame-loading {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  color: var(--sub);
  font-size: 13px;
  background: rgba(246, 242, 235, 0.86);
  z-index: 1;
}

.alerts-card {
  padding: 0;
  overflow: hidden;
}

.alerts-msg {
  margin-bottom: 14px;
}

.empty-alerts {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 34px 8px;
  color: var(--success);
}

.empty-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--ink);
}

.empty-desc {
  margin-top: 3px;
  font-size: 12px;
  color: var(--sub);
}

@media (max-width: 1120px) {
  .summary-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 680px) {
  .summary-grid {
    grid-template-columns: 1fr;
  }

  .board-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .frame-wrap {
    height: 60vh;
    min-height: 420px;
  }
}
</style>
