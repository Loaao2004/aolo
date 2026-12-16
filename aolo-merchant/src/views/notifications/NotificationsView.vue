<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import MIcon from '@/components/MIcon.vue'
import { useNotificationStore } from '@/stores/notifications'
import {
  listNotifications,
  noticeIcon,
  noticeRoute,
  noticeTone,
  type NoticeItem,
} from '@/api/notifications'
import { formatDateTime } from '@/utils/format'

const router = useRouter()
const notice = useNotificationStore()
const unread = computed(() => notice.unread)

const rows = ref<NoticeItem[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const onlyUnread = ref(false)
const loading = ref(false)
const marking = ref(false)

const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

async function load() {
  loading.value = true
  try {
    const res = await listNotifications({ unreadOnly: onlyUnread.value || undefined, pageNum: page.value, pageSize })
    rows.value = res.list || []
    total.value = res.total || 0
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

async function refreshAll() {
  await Promise.all([load(), notice.refreshUnread()])
}

onMounted(refreshAll)

// 实时推送到达（WebSocket）后刷新当前页，保证列表与角标一致
watch(
  () => notice.version,
  () => {
    if (document.visibilityState === 'hidden') return
    load()
  },
)

function pick(unreadOnly: boolean) {
  if (onlyUnread.value === unreadOnly) return
  onlyUnread.value = unreadOnly
  page.value = 1
  load()
}

function go(p: number) {
  if (p < 1 || p > pages.value || p === page.value) return
  page.value = p
  load()
}

async function open(n: NoticeItem) {
  if (!n.readFlag) {
    try {
      await notice.readOne(n.id)
      n.readFlag = true
    } catch { /* 拦截器已提示 */ }
  }
  if (noticeRoute(n) !== '/notifications') router.push(noticeRoute(n))
}

async function readOne(n: NoticeItem) {
  if (n.readFlag) return
  try {
    await notice.readOne(n.id)
    n.readFlag = true
    if (onlyUnread.value) await load()
  } catch { /* 拦截器已提示 */ }
}

async function readAll() {
  if (unread.value <= 0 || marking.value) return
  marking.value = true
  try {
    await notice.readAll()
    ElMessage.success('全部通知已标为已读')
    await load()
  } catch { /* 拦截器已提示 */ } finally {
    marking.value = false
  }
}

function typeLabel(t: string) {
  if (t.startsWith('AFTER_SALE')) return t === 'AFTER_SALE_SLA' ? '售后超时预警' : '售后动态'
  if (t.startsWith('SETTLEMENT')) return '结算动态'
  if (t.startsWith('WITHDRAW')) return '提现动态'
  return '系统通知'
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">通知中心</h1>
      <p class="page-desc">售后、结算与提现的重要进展都会在这里提醒。新通知实时推送，断线自动重连并每 60 秒兜底刷新，也可随时手动刷新。</p>
    </div>
    <div class="page-head-actions">
      <button class="btn btn-outline btn-sm" type="button" :disabled="loading" @click="refreshAll">
        <MIcon name="refresh-ccw" />刷新
      </button>
      <button
        class="btn btn-outline btn-sm"
        :class="{ 'is-disabled': unread <= 0 || marking }"
        type="button"
        :disabled="unread <= 0 || marking"
        @click="readAll"
      >
        <MIcon name="check" />{{ marking ? '处理中…' : `全部标为已读${unread > 0 ? `（${unread}）` : ''}` }}
      </button>
    </div>
  </div>

  <section class="card">
    <div class="card-head nt-head">
      <div class="tabs nt-tabs" role="tablist" aria-label="通知筛选">
        <button class="tab" :class="{ 'is-active': !onlyUnread }" type="button" role="tab" :aria-selected="!onlyUnread" @click="pick(false)">全部通知</button>
        <button class="tab" :class="{ 'is-active': onlyUnread }" type="button" role="tab" :aria-selected="onlyUnread" @click="pick(true)">未读 <em v-if="unread > 0">{{ unread }}</em></button>
      </div>
      <span class="nt-count">共 {{ total }} 条{{ onlyUnread ? '未读' : '通知' }}</span>
    </div>

    <ul v-if="rows.length" class="notice-list">
      <li v-for="n in rows" :key="n.id" class="notice-row" :class="{ 'is-unread': !n.readFlag }">
        <span class="notice-ic" :class="`tone-${noticeTone(n.type)}`"><MIcon :name="noticeIcon(n.type)" /></span>
        <div class="notice-main">
          <div class="notice-top">
            <button class="notice-title" type="button" @click="open(n)">{{ n.title }}</button>
            <span v-if="!n.readFlag" class="unread-dot" aria-label="未读"></span>
            <span class="notice-time">{{ formatDateTime(n.createTime) }}</span>
          </div>
          <p class="notice-content">{{ n.content }}</p>
          <div class="notice-meta">
            <span class="tag">{{ typeLabel(n.type) }}</span>
            <span v-if="n.bizNo" class="mono">关联单号 {{ n.bizNo }}</span>
          </div>
        </div>
        <div class="notice-actions">
          <button v-if="!n.readFlag" class="link-btn" type="button" @click="readOne(n)">标为已读</button>
          <button class="btn btn-outline btn-sm" type="button" @click="open(n)">
            {{ noticeRoute(n) === '/notifications' ? '查看' : '去处理' }}<MIcon name="arrow-right" />
          </button>
        </div>
      </li>
    </ul>
    <div v-else-if="!loading" class="empty">
      <MIcon name="bell" />
      <b>{{ onlyUnread ? '没有未读通知' : '暂无通知' }}</b>
      <p>有新的售后申请、结算审核或提现打款进展时，会在这里提醒你。</p>
    </div>
    <div v-else class="empty"><p>正在加载通知…</p></div>

    <div class="card-foot">
      <span class="pager-total">共 {{ total }} 条 · 每页 {{ pageSize }} 条</span>
      <div class="pager">
        <button class="page-btn" type="button" :disabled="page <= 1" aria-label="上一页" @click="go(page - 1)">‹</button>
        <button class="page-btn is-active" type="button" aria-current="page">{{ page }}</button>
        <span class="muted">/ {{ pages }}</span>
        <button class="page-btn" type="button" :disabled="page >= pages" aria-label="下一页" @click="go(page + 1)">›</button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.nt-head { align-items: center; gap: 12px; flex-wrap: wrap; }
.nt-count { margin-left: auto; font-size: 12px; color: var(--muted); }
.notice-list { list-style: none; margin: 0; padding: 0; }
.notice-row { display: flex; align-items: flex-start; gap: 12px; padding: 16px 20px; border-bottom: 1px solid var(--border); transition: background .14s; }
.notice-row:hover { background: #fdfaf5; }
.notice-row.is-unread { background: var(--surface-warm); }
.notice-row.is-unread:hover { background: #fbf4ea; }
.notice-ic { width: 36px; height: 36px; flex: none; display: grid; place-items: center; border-radius: 10px; }
.notice-ic .ic { width: 17px; height: 17px; }
.tone-primary { background: var(--primary-soft); color: var(--primary-deep); }
.tone-warn { background: var(--warning-soft); color: var(--warning); }
.tone-success { background: var(--success-soft); color: var(--success); }
.tone-danger { background: var(--danger-soft); color: var(--danger); }
.tone-gray { background: #f2eee8; color: var(--sub); }
.notice-main { flex: 1; min-width: 0; }
.notice-top { display: flex; align-items: center; gap: 7px; flex-wrap: wrap; }
.notice-title { border: 0; background: transparent; padding: 0; font: inherit; font-size: 13.5px; font-weight: 600; color: var(--ink); text-align: left; cursor: pointer; }
.notice-title:hover { color: var(--primary); }
.unread-dot { width: 7px; height: 7px; border-radius: 50%; background: var(--primary); flex: none; }
.notice-time { margin-left: auto; font-size: 11.5px; color: var(--muted); white-space: nowrap; }
.notice-content { margin: 5px 0 8px; font-size: 12.5px; line-height: 1.7; color: var(--sub); word-break: break-word; }
.notice-meta { display: flex; align-items: center; gap: 8px; font-size: 11px; color: var(--muted); flex-wrap: wrap; }
.notice-meta .tag { font-size: 10.5px; }
.notice-actions { flex: none; display: flex; align-items: center; gap: 8px; padding-top: 2px; }
.notice-actions .ic { width: 13px; height: 13px; }
.muted { color: var(--muted); font-size: 12px; }
.card-foot { display: flex; align-items: center; gap: 10px; }
.card-foot .pager { margin-left: auto; }
@media (max-width: 680px) {
  .nt-head { align-items: stretch; flex-direction: column; }
  .nt-count { margin-left: 0; }
  .notice-row { flex-wrap: wrap; padding: 14px 16px; gap: 10px; }
  .notice-main { flex: 1 1 calc(100% - 50px); }
  .notice-actions { width: 100%; padding-left: 46px; justify-content: flex-end; }
  .notice-time { margin-left: 0; width: 100%; }
  .card-foot { flex-wrap: wrap; }
  .card-foot .pager { margin-left: 0; }
}
</style>
