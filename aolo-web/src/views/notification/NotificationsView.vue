<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import Icon from '@/components/Icon.vue'
import {
  listNotifications,
  noticeIcon,
  noticeRoute,
  noticeTone,
  type NoticeItem,
} from '@/api/notifications'
import { useNotificationStore } from '@/stores/notifications'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const notice = useNotificationStore()

const rows = ref<NoticeItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 8
const loading = ref(true)
const markingId = ref<number | null>(null)
const markingAll = ref(false)
const activeTab = ref<'all' | 'unread'>('all')

const empty = computed(() => !loading.value && rows.value.length === 0)
const unreadBadge = computed(() => (notice.unread > 99 ? '99+' : String(notice.unread)))

const TYPE_LABEL: Record<string, string> = {
  AFTER_SALE_AUDIT: '售后审核',
  AFTER_SALE_ARBITRATE: '平台裁决',
  AFTER_SALE_SLA: '时效提醒',
}

function typeLabel(n: NoticeItem) {
  return TYPE_LABEL[n.type] || '系统通知'
}

async function load() {
  loading.value = true
  try {
    const res = await listNotifications({
      unreadOnly: activeTab.value === 'unread' ? true : undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = res.list || []
    total.value = res.total || 0
  } catch {
    rows.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

async function refreshAll() {
  await Promise.all([notice.refreshUnread(), load()])
}

function switchTab(tab: 'all' | 'unread') {
  if (activeTab.value === tab) return
  activeTab.value = tab
  pageNum.value = 1
  load()
}

function changePage(page: number) {
  pageNum.value = page
  load()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function markOne(n: NoticeItem) {
  if (n.readFlag || markingId.value !== null) return
  markingId.value = n.id
  try {
    await notice.readOne(n.id)
    ElMessage.success('已标为已读')
    if (activeTab.value === 'unread') {
      rows.value = rows.value.filter((r) => r.id !== n.id)
      total.value = Math.max(0, total.value - 1)
    } else {
      rows.value = rows.value.map((r) => (r.id === n.id ? { ...r, readFlag: true } : r))
    }
  } catch {
    /* 拦截器已提示 */
  } finally {
    markingId.value = null
  }
}

async function markAll() {
  if (notice.unread <= 0 || markingAll.value) return
  try {
    await ElMessageBox.confirm('将全部未读通知标为已读？', '全部已读', { type: 'warning' })
  } catch {
    return
  }
  markingAll.value = true
  try {
    await notice.readAll()
    ElMessage.success('已全部标为已读')
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    markingAll.value = false
  }
}

async function open(n: NoticeItem) {
  const to = noticeRoute(n)
  if (!n.readFlag) {
    try {
      await notice.readOne(n.id)
    } catch {
      /* 已读失败不阻断跳转 */
    }
  }
  if (to) router.push(to)
}

onMounted(() => {
  refreshAll()
  notice.loadRecent()
})

watch(
  () => notice.version,
  () => {
    if (document.visibilityState === 'hidden') return
    load()
  },
)

defineExpose({ reload: load })
</script>

<template>
  <div class="container page notifications-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <Icon name="chevron-right" :size="13" />
      <span class="current">通知中心</span>
    </nav>

    <div class="page-head">
      <div>
        <span class="eyebrow">NOTIFICATIONS</span>
        <h1 class="page-title">通知中心</h1>
        <p class="page-desc">售后审核与平台裁决的进展会在这里提醒，未读数量实时更新。</p>
      </div>
      <div class="head-actions">
        <button class="ghost-btn" type="button" :disabled="loading" @click="refreshAll">
          <Icon name="refresh-ccw" :size="15" />
          <span>刷新</span>
        </button>
        <button
          class="btn btn-outline mark-all"
          type="button"
          :disabled="notice.unread <= 0 || markingAll"
          @click="markAll"
        >
          <Icon name="check" :size="15" />
          <span>{{ markingAll ? '处理中…' : `全部标为已读${notice.unread ? `（${unreadBadge}）` : ''}` }}</span>
        </button>
      </div>
    </div>

    <div class="notice-bar">
      <div class="chips">
        <button class="chip" :class="{ on: activeTab === 'all' }" type="button" @click="switchTab('all')">
          全部通知
        </button>
        <button class="chip" :class="{ on: activeTab === 'unread' }" type="button" @click="switchTab('unread')">
          未读
          <em v-if="notice.unread" class="chip-count">{{ unreadBadge }}</em>
        </button>
      </div>
      <span class="total-hint">共 {{ total }} 条通知</span>
    </div>

    <div v-if="loading" class="notice-card loading">正在加载通知…</div>

    <div v-else-if="empty" class="empty-box">
      <div class="big"><Icon name="bell" :size="38" /></div>
      <p>{{ activeTab === 'unread' ? '没有未读通知，全部消息都已处理。' : '暂时没有通知，售后有进展时会第一时间提醒你。' }}</p>
      <button class="btn btn-primary" type="button" @click="refreshAll">刷新一下</button>
    </div>

    <template v-else>
      <div class="notice-list">
        <article
          v-for="n in rows"
          :key="n.id"
          class="notice-row"
          :class="{ 'is-unread': !n.readFlag }"
          @click="open(n)"
        >
          <span class="notice-icon" :class="`tone-${noticeTone(n.type)}`">
            <Icon :name="noticeIcon(n.type)" :size="20" />
            <i v-if="!n.readFlag" class="unread-dot" aria-label="未读"></i>
          </span>
          <div class="notice-main">
            <div class="notice-head">
              <h3 class="notice-title">{{ n.title }}</h3>
              <span class="pill notice-tag" :class="noticeTone(n.type) === 'danger' ? 'bad' : 'primary'">{{ typeLabel(n) }}</span>
              <time class="notice-time">{{ formatDateTime(n.createTime) }}</time>
            </div>
            <p class="notice-content">{{ n.content }}</p>
            <div class="notice-foot">
              <span class="meta">通知编号 #{{ n.id }}</span>
              <div class="row-actions">
                <button
                  v-if="!n.readFlag"
                  class="link-btn mark-one"
                  type="button"
                  :disabled="markingId === n.id"
                  @click.stop="markOne(n)"
                >
                  {{ markingId === n.id ? '处理中…' : '标为已读' }}
                </button>
                <button v-if="noticeRoute(n)" class="btn btn-sm btn-outline" type="button" @click.stop="open(n)">
                  查看详情
                  <Icon name="arrow-right" :size="14" />
                </button>
              </div>
            </div>
          </div>
        </article>
      </div>

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="pageNum"
          @current-change="changePage"
        />
      </div>
    </template>
  </div>
</template>

<style scoped>
.notifications-page { padding-bottom: 72px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; padding: 14px 0 20px; flex-wrap: wrap; }
.page-title { font-family: var(--font-display); font-size: var(--fs-page); font-weight: 700; letter-spacing: -0.012em; line-height: 1.25; margin: 0; }
.page-desc { color: var(--muted); font-size: 13.5px; margin-top: 6px; }
.head-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.ghost-btn { display: inline-flex; align-items: center; gap: 6px; height: 36px; padding: 0 14px; border-radius: 10px; border: 1px solid var(--border); background: var(--surface); color: var(--sub); font-size: 13px; cursor: pointer; }
.ghost-btn:hover:not(:disabled) { border-color: var(--border-strong); color: var(--fg); }
.ghost-btn:disabled { opacity: .55; cursor: not-allowed; }
.btn { display: inline-flex; align-items: center; justify-content: center; gap: 6px; height: 36px; padding: 0 16px; border-radius: 10px; font-size: 13px; font-weight: 600; cursor: pointer; border: 1px solid transparent; transition: all .15s; }
.btn:disabled { opacity: .5; cursor: not-allowed; }
.btn-primary { background: var(--accent); color: #fff; }
.btn-outline { background: var(--surface); border-color: var(--border-strong); color: var(--ink); }
.btn-outline:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); }
.btn-sm { height: 32px; padding: 0 12px; font-size: 12.5px; }
.notice-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-bottom: 14px; }
.chips { display: flex; gap: 8px; flex-wrap: wrap; }
.chip { display: inline-flex; align-items: center; gap: 6px; border: 1px solid var(--border); background: var(--surface); border-radius: 999px; padding: 7px 15px; font-size: 13px; color: var(--muted); cursor: pointer; transition: all .15s; }
.chip:hover { border-color: var(--border-strong); color: var(--fg); }
.chip.on { background: var(--ink); border-color: var(--ink); color: #fff; font-weight: 600; }
.chip-count { font-style: normal; min-width: 18px; height: 18px; line-height: 18px; border-radius: 999px; background: var(--accent); color: #fff; font-size: 10.5px; font-weight: 700; padding: 0 5px; text-align: center; }
.chip.on .chip-count { background: #fff; color: var(--ink); }
.total-hint { font-size: 12.5px; color: var(--muted); }
.notice-card.loading { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); padding: 40px 20px; text-align: center; color: var(--muted); font-size: 13px; }
.notice-list { display: flex; flex-direction: column; gap: 12px; }
.notice-row { display: flex; gap: 14px; padding: 18px 20px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); cursor: pointer; transition: box-shadow .18s ease, border-color .18s ease, transform .18s ease; }
.notice-row:hover { border-color: var(--border-strong); box-shadow: var(--shadow-md); transform: translateY(-1px); }
.notice-row.is-unread { background: linear-gradient(90deg, rgba(227, 93, 47, 0.045), var(--surface) 42%); }
.notice-icon { position: relative; flex: none; display: grid; place-items: center; width: 42px; height: 42px; border-radius: 12px; background: var(--surface-warm); color: var(--sub); }
.notice-icon.tone-primary { background: var(--primary-soft); color: var(--primary); }
.notice-icon.tone-danger { background: var(--danger-soft); color: var(--danger); }
.notice-icon.tone-success { background: var(--success-soft); color: var(--success); }
.notice-icon.tone-warn { background: var(--warning-soft); color: var(--warning); }
.unread-dot { position: absolute; top: -2px; right: -2px; width: 9px; height: 9px; border-radius: 50%; background: var(--accent); box-shadow: 0 0 0 2px var(--surface); }
.notice-main { flex: 1; min-width: 0; }
.notice-head { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.notice-title { margin: 0; font-size: 15px; font-weight: 700; color: var(--ink); letter-spacing: -0.01em; }
.notice-row.is-unread .notice-title { color: var(--ink); }
.notice-tag { flex: none; }
.notice-time { margin-left: auto; font-size: 12px; color: var(--muted); white-space: nowrap; font-variant-numeric: tabular-nums; }
.notice-content { margin: 8px 0 0; font-size: 13.5px; line-height: 1.65; color: var(--sub); overflow-wrap: anywhere; }
.notice-foot { display: flex; align-items: center; justify-content: space-between; gap: 10px; flex-wrap: wrap; margin-top: 10px; }
.meta { font-size: 12px; color: var(--muted); }
.row-actions { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.link-btn { border: 0; background: none; padding: 0; font-size: 12.5px; color: var(--accent); cursor: pointer; }
.link-btn:hover:not(:disabled) { text-decoration: underline; }
.link-btn:disabled { opacity: .55; cursor: default; }
.pager { display: flex; justify-content: flex-end; padding: 14px 0 0; }
.empty-box { padding: 56px 24px; }
.empty-box .big { color: var(--muted); margin-bottom: 6px; }
.empty-box p { margin: 6px 0 16px; }

@media (max-width: 720px) {
  .page-head { align-items: flex-start; }
  .head-actions { width: 100%; }
  .mark-all { flex: 1; }
  .notice-row { padding: 15px 14px; gap: 11px; }
  .notice-icon { width: 36px; height: 36px; border-radius: 10px; }
  .notice-time { margin-left: 0; width: 100%; }
  .notice-content { font-size: 13px; }
  .pager { justify-content: center; }
}
</style>
