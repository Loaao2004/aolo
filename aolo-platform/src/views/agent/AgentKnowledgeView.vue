<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createKbDocument,
  deleteKbDocument,
  getKbDocument,
  listKbChunks,
  listKbDocuments,
  reindexKb,
  resetKbDocument,
  runKbEval,
  searchKb,
  updateKbDocument,
  type KbChunk,
  type KbDocument,
  type KbDocumentList,
  type KbEvalItem,
  type KbEvalResult,
  type KbSearchResult,
} from '@/api/agent'

const CATEGORY_OPTIONS = [
  '售后', '发货', '优惠券', '活动', '订单', '支付', '发票', '人工客服',
  '账号安全', '隐私保护', '平台治理', '评价', '购物', '使用指南', '常见问题',
]

const loading = ref(false)
const docsData = ref<KbDocumentList>({ documents: [], totalDocuments: 0, totalChunks: 0 })
const reindexing = ref(false)

const query = ref('')
const searching = ref(false)
const searchResult = ref<KbSearchResult | null>(null)
const examples = ['怎么申请退款或退货', '优惠券怎么用', '人工客服怎么联系', '推荐一款耳机']

const evalLoading = ref(false)
const evalResult = ref<KbEvalResult | null>(null)
const showAllEval = ref(false)
const failedEvalItems = computed<KbEvalItem[]>(() => (evalResult.value?.items || []).filter((i) => !i.passed))

const builtinCount = computed(() => docsData.value.documents.filter((d) => d.sourceType !== 'CUSTOM').length)
const customCount = computed(() => docsData.value.documents.filter((d) => d.sourceType === 'CUSTOM').length)
const manualCount = computed(() => docsData.value.documents.filter((d) => d.manualEdited).length)

const chunkDrawer = reactive({
  open: false,
  loading: false,
  doc: null as KbDocument | null,
  chunks: [] as KbChunk[],
})

const editDialog = reactive({
  open: false,
  saving: false,
  mode: 'create' as 'create' | 'edit',
  docId: 0,
  sourceKey: '',
  sourceType: 'BUILTIN',
  title: '',
  category: '常见问题',
  content: '',
})

async function load() {
  loading.value = true
  try {
    docsData.value = await listKbDocuments()
  } finally {
    loading.value = false
  }
}

async function loadEval() {
  evalLoading.value = true
  try {
    evalResult.value = await runKbEval()
  } catch (e) {
    ElMessage.error((e as Error)?.message || '运行评测失败')
  } finally {
    evalLoading.value = false
  }
}

async function runSearch(preset?: string) {
  const text = (preset ?? query.value).trim()
  if (!text) {
    ElMessage.warning('请输入检索测试问题')
    return
  }
  if (preset) query.value = preset
  searching.value = true
  try {
    searchResult.value = await searchKb(text)
  } finally {
    searching.value = false
  }
}

async function openChunks(doc: KbDocument) {
  chunkDrawer.open = true
  chunkDrawer.loading = true
  chunkDrawer.doc = doc
  chunkDrawer.chunks = []
  try {
    chunkDrawer.chunks = await listKbChunks(doc.id)
  } finally {
    chunkDrawer.loading = false
  }
}

async function runReindex() {
  if (reindexing.value) return
  reindexing.value = true
  try {
    const res = await reindexKb()
    const changed = res.updatedDocuments > 0 ? `更新 ${res.updatedDocuments} 篇` : '无内容变化'
    const removed = res.removedDocuments > 0 ? `，移除 ${res.removedDocuments} 篇` : ''
    const skipped = res.skippedManual > 0 ? `，跳过人工编辑 ${res.skippedManual} 篇` : ''
    ElMessage.success(`索引重建完成：${changed}${removed}${skipped}，当前共 ${res.totalDocuments} 篇 / ${res.totalChunks} 个分块`)
    await Promise.all([load(), loadEval()])
  } catch (e) {
    ElMessage.error((e as Error)?.message || '重建索引失败')
  } finally {
    reindexing.value = false
  }
}

function openCreate() {
  editDialog.open = true
  editDialog.mode = 'create'
  editDialog.docId = 0
  editDialog.sourceKey = ''
  editDialog.sourceType = 'CUSTOM'
  editDialog.title = ''
  editDialog.category = '常见问题'
  editDialog.content = ''
}

async function openEdit(doc: KbDocument) {
  try {
    const detail = await getKbDocument(doc.id)
    editDialog.open = true
    editDialog.mode = 'edit'
    editDialog.docId = detail.id
    editDialog.sourceKey = detail.sourceKey
    editDialog.sourceType = detail.sourceType
    editDialog.title = detail.title
    editDialog.category = detail.category
    editDialog.content = detail.content
  } catch (e) {
    ElMessage.error((e as Error)?.message || '读取文档失败')
  }
}

async function submitEdit() {
  const title = editDialog.title.trim()
  const category = editDialog.category.trim()
  const content = editDialog.content.trim()
  if (!title) {
    ElMessage.warning('请填写文档标题')
    return
  }
  if (!category) {
    ElMessage.warning('请填写分类')
    return
  }
  if (content.length < 5) {
    ElMessage.warning('正文至少 5 个字符')
    return
  }
  editDialog.saving = true
  try {
    const payload = { title, category, content }
    if (editDialog.mode === 'create') {
      await createKbDocument(payload)
      ElMessage.success('已新增文档并完成切块入库，检索立即生效')
    } else {
      await updateKbDocument(editDialog.docId, payload)
      ElMessage.success(
        editDialog.sourceType === 'BUILTIN'
          ? '已保存并重新切块；内置文档已标记为“已人工编辑”，重建索引不会覆盖'
          : '已保存并重新切块，检索立即生效',
      )
    }
    editDialog.open = false
    await Promise.all([load(), loadEval()])
  } catch (e) {
    ElMessage.error((e as Error)?.message || '保存失败')
  } finally {
    editDialog.saving = false
  }
}

async function resetDoc(doc: KbDocument) {
  try {
    await ElMessageBox.confirm(`将丢弃对《${doc.title}》的人工编辑，恢复为内置文档默认内容？`, '恢复默认', {
      type: 'warning',
      confirmButtonText: '恢复默认',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await resetKbDocument(doc.id)
    ElMessage.success('已恢复为内置默认内容')
    await Promise.all([load(), loadEval()])
  } catch (e) {
    ElMessage.error((e as Error)?.message || '恢复默认失败')
  }
}

async function removeDoc(doc: KbDocument) {
  try {
    await ElMessageBox.confirm(`确定删除自定义文档《${doc.title}》？删除后其分块将不再参与检索。`, '删除文档', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteKbDocument(doc.id)
    ElMessage.success('已删除文档')
    await Promise.all([load(), loadEval()])
  } catch (e) {
    ElMessage.error((e as Error)?.message || '删除失败')
  }
}

function evalRowClass({ row }: { row: KbEvalItem }) {
  return row.passed ? '' : 'row-failed'
}

onMounted(async () => {
  await load()
  loadEval()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1>智能客服 · 知识库</h1>
        <p class="page-sub">
          RAG 知识库内置文档来自 <code>resources/kb/*.md</code>，可在平台端直接新增、编辑或恢复默认，保存后立即重新切块生效；下方提供检索测试与评测集（Recall@3 / MRR@3）。
        </p>
      </div>
      <div class="head-actions">
        <el-button :loading="reindexing" @click="runReindex">重建索引</el-button>
        <el-button type="primary" @click="openCreate">新增文档</el-button>
        <el-button @click="load">刷新</el-button>
      </div>
    </div>

    <div class="kb-summary">
      <span class="kb-chip">文档 <b>{{ docsData.totalDocuments }}</b> 篇</span>
      <span class="kb-chip">分块 <b>{{ docsData.totalChunks }}</b> 个</span>
      <span class="kb-chip">内置 <b>{{ builtinCount }}</b> · 自定义 <b>{{ customCount }}</b> · 人工编辑 <b>{{ manualCount }}</b></span>
      <span class="kb-chip">切块上限 <b>160</b> 字 / 段</span>
      <span class="kb-chip">检索方式 <b>领域词典 + BM25</b></span>
      <span class="kb-chip">默认返回 <b>Top-3</b> · 阈值 <b>0.9</b></span>
    </div>

    <!-- RAG 评测 -->
    <div class="panel-card eval-card" v-loading="evalLoading">
      <div class="panel-head">
        <b>RAG 评测集（Recall@3 / MRR@3）</b>
        <div class="head-actions">
          <span v-if="evalResult" class="meta">
            评测时间 {{ evalResult.evaluatedAt }} · 与线上相同 TopK {{ evalResult.topK }} / 阈值 {{ evalResult.minScore }}
          </span>
          <el-button size="small" :loading="evalLoading" @click="loadEval">重新评测</el-button>
        </div>
      </div>
      <template v-if="evalResult">
        <div class="eval-stats">
          <div class="eval-stat">
            <span class="eval-label">评测用例</span>
            <b>{{ evalResult.cases }}</b>
            <small>正例 {{ evalResult.positiveCases }} · 负例 {{ evalResult.negativeCases }}</small>
          </div>
          <div class="eval-stat">
            <span class="eval-label">Recall@3</span>
            <b>{{ (evalResult.recallAt3 * 100).toFixed(1) }}%</b>
            <small>Top-3 命中 {{ evalResult.positiveHits }} / {{ evalResult.positiveCases }}</small>
          </div>
          <div class="eval-stat">
            <span class="eval-label">MRR@3</span>
            <b>{{ evalResult.mrrAt3.toFixed(3) }}</b>
            <small>首个正确结果排名倒数的均值</small>
          </div>
          <div class="eval-stat" :class="{ warn: evalResult.negativeFalsePositives > 0 }">
            <span class="eval-label">负例误召回</span>
            <b>{{ evalResult.negativeFalsePositives }}</b>
            <small>商品推荐等不应触发知识库</small>
          </div>
        </div>
        <div v-if="failedEvalItems.length" class="eval-failed">
          <div class="eval-failed-title">未通过用例（{{ failedEvalItems.length }}）</div>
          <div v-for="item in failedEvalItems" :key="item.query" class="eval-fail-row">
            <span class="fail-query">{{ item.query }}</span>
            <span class="meta">
              期望：{{ item.negative ? '不命中' : (item.expectedTitle || item.expected) }}；实际：{{
                item.hits.length ? item.hits.map((h) => h.title).join('、') : '无命中'
              }}
            </span>
          </div>
        </div>
        <div class="eval-toggle">
          <button class="link" type="button" @click="showAllEval = !showAllEval">
            {{ showAllEval ? '收起全部用例' : `展开全部 ${evalResult.cases} 条用例明细` }}
          </button>
        </div>
        <el-table v-if="showAllEval" :data="evalResult.items" size="small" class="eval-table" :row-class-name="evalRowClass">
          <el-table-column label="测试问题" min-width="210">
            <template #default="{ row }"><span class="title">{{ row.query }}</span></template>
          </el-table-column>
          <el-table-column label="期望命中" min-width="150">
            <template #default="{ row }">{{ row.negative ? '不命中（负例）' : (row.expectedTitle || row.expected) }}</template>
          </el-table-column>
          <el-table-column label="实际 Top-3 命中" min-width="250">
            <template #default="{ row }">
              <template v-if="row.hits.length">
                <span v-for="(h, i) in row.hits" :key="i" class="eval-hit">{{ h.title }}<i>{{ h.score }}</i></span>
              </template>
              <span v-else class="muted">无命中</span>
            </template>
          </el-table-column>
          <el-table-column label="结果" width="78">
            <template #default="{ row }">
              <span class="result-pill" :class="row.passed ? 'pass' : 'fail'">{{ row.passed ? '通过' : '未通过' }}</span>
            </template>
          </el-table-column>
        </el-table>
      </template>
      <div v-else-if="!evalLoading" class="empty-hint">暂无评测结果</div>
    </div>

    <!-- 检索测试 -->
    <div class="panel-card search-card">
      <div class="panel-head">
        <b>检索测试（RAG 召回模拟）</b>
        <span class="meta">与实际对话使用同一套检索逻辑与阈值</span>
      </div>
      <div class="search-row">
        <el-input
          v-model="query"
          placeholder="输入平台规则类问题，例如：怎么申请退款或退货"
          clearable
          maxlength="200"
          @keyup.enter="runSearch()"
        />
        <el-button type="primary" :loading="searching" @click="runSearch()">检索测试</el-button>
      </div>
      <div class="example-row">
        <span class="meta">试试：</span>
        <button v-for="ex in examples" :key="ex" class="f-chip" type="button" @click="runSearch(ex)">{{ ex }}</button>
      </div>

      <div v-if="searchResult" class="search-result">
        <div class="result-meta">
          <span>抽取领域词：</span>
          <template v-if="searchResult.terms.length">
            <span v-for="t in searchResult.terms" :key="t" class="term-chip">{{ t }}</span>
          </template>
          <span v-else class="muted">未抽取到领域词 —— 实际对话不会触发知识库注入</span>
          <span class="result-condition">（TopK {{ searchResult.topK }} · 最低分 {{ searchResult.minScore }}）</span>
        </div>
        <div v-if="searchResult.hits.length" class="hit-list">
          <div v-for="(hit, idx) in searchResult.hits" :key="idx" class="hit-item">
            <div class="hit-head">
              <span class="hit-title">#{{ idx + 1 }} 《{{ hit.title }}》</span>
              <span class="hit-score">score {{ hit.score }}</span>
            </div>
            <div class="hit-content">{{ hit.content }}</div>
          </div>
        </div>
        <div v-else class="empty-hint">
          未命中知识片段{{ searchResult.terms.length ? `（相关片段分数低于阈值 ${searchResult.minScore}）` : '' }}，实际对话中不会注入知识库内容。
        </div>
      </div>
    </div>

    <!-- 文档列表 -->
    <div class="table-card" v-loading="loading">
      <div class="panel-head table-head">
        <b>知识库文档（{{ docsData.totalDocuments }}）</b>
        <span class="meta">内置文档可编辑覆盖（重建索引不覆盖，可恢复默认）；自定义文档可新增/编辑/删除</span>
      </div>
      <el-table :data="docsData.documents" row-key="id">
        <el-table-column label="标题" min-width="200">
          <template #default="{ row }">
            <div class="title">
              {{ row.title }}
              <span v-if="row.sourceType === 'CUSTOM'" class="badge custom">自定义</span>
              <span v-if="row.manualEdited" class="badge manual">已人工编辑</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="来源" min-width="150">
          <template #default="{ row }">
            <span class="mono">{{ row.sourceType === 'CUSTOM' ? row.sourceKey : `${row.sourceKey}.md` }}</span>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="105">
          <template #default="{ row }"><span class="status-pill draft">{{ row.category }}</span></template>
        </el-table-column>
        <el-table-column label="分块数" width="75">
          <template #default="{ row }"><span class="mono">{{ row.chunkCount }}</span></template>
        </el-table-column>
        <el-table-column label="最近更新" width="165">
          <template #default="{ row }"><span class="meta">{{ row.updatedAt || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="225" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <button class="link" @click="openChunks(row)">查看分块</button>
              <button class="link" @click="openEdit(row)">编辑</button>
              <button v-if="row.sourceType !== 'CUSTOM' && row.manualEdited" class="link" @click="resetDoc(row)">恢复默认</button>
              <button v-if="row.sourceType === 'CUSTOM'" class="link danger" @click="removeDoc(row)">删除</button>
            </div>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!docsData.documents.length && !loading" class="empty-hint">暂无知识库文档</div>
    </div>

    <!-- 分块抽屉 -->
    <el-drawer v-model="chunkDrawer.open" :title="chunkDrawer.doc ? `${chunkDrawer.doc.title} · 分块` : '分块'" size="580px">
      <div v-loading="chunkDrawer.loading" class="chunk-wrap">
        <div v-if="chunkDrawer.doc" class="chunk-doc-meta">
          来源：{{ chunkDrawer.doc.sourceType === 'CUSTOM' ? chunkDrawer.doc.sourceKey : `${chunkDrawer.doc.sourceKey}.md` }} ·
          分类：{{ chunkDrawer.doc.category }} · 共 {{ chunkDrawer.chunks.length }} 个分块
        </div>
        <div v-for="c in chunkDrawer.chunks" :key="c.id" class="chunk-item">
          <div class="chunk-head">
            <span class="chunk-index">#{{ c.chunkIndex + 1 }}</span>
            <span class="meta">{{ c.charCount }} 字</span>
          </div>
          <div class="chunk-content">{{ c.content }}</div>
        </div>
        <div v-if="!chunkDrawer.loading && !chunkDrawer.chunks.length" class="empty-hint">暂无可展示的分块</div>
      </div>
    </el-drawer>

    <!-- 新增 / 编辑文档 -->
    <el-dialog
      v-model="editDialog.open"
      :title="editDialog.mode === 'create' ? '新增知识库文档' : '编辑知识库文档'"
      width="720px"
      destroy-on-close
    >
      <div class="edit-form">
        <div class="edit-row">
          <label>标题</label>
          <el-input v-model="editDialog.title" maxlength="60" show-word-limit placeholder="例如：运费补贴规则" />
        </div>
        <div class="edit-row">
          <label>分类</label>
          <el-select
            v-model="editDialog.category"
            filterable
            allow-create
            default-first-option
            placeholder="选择或输入分类"
            style="width: 220px"
          >
            <el-option v-for="c in CATEGORY_OPTIONS" :key="c" :label="c" :value="c" />
          </el-select>
          <span v-if="editDialog.mode === 'edit' && editDialog.sourceType === 'BUILTIN'" class="meta">
            编辑内置文档后将标记为“已人工编辑”，重建索引不会覆盖，可随时恢复默认
          </span>
          <span v-else-if="editDialog.mode === 'edit'" class="meta">来源：{{ editDialog.sourceKey }}</span>
          <span v-else class="meta">新增文档来源标记为 CUSTOM，可随时编辑或删除</span>
        </div>
        <div class="edit-row column">
          <label>正文（每段之间空一行，单段建议不超过 160 字；保存后自动重新切块并立即生效）</label>
          <el-input
            v-model="editDialog.content"
            type="textarea"
            :rows="12"
            maxlength="20000"
            show-word-limit
            placeholder="输入规则或 FAQ 正文…"
          />
        </div>
      </div>
      <template #footer>
        <el-button @click="editDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="editDialog.saving" @click="submitEdit">保存并生效</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; max-width: 820px; line-height: 1.6; }
.page-sub code { color: var(--ink, #15181c); }
.head-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; justify-content: flex-end; }
.kb-summary { display: flex; flex-wrap: wrap; gap: 8px; margin: 12px 0; }
.kb-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 12px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 999px;
  background: var(--surface-2, #fbfaf8);
  font-size: 12.5px;
  color: var(--muted);
}
.kb-chip b { color: var(--ink, #15181c); }
.panel-card {
  padding: 14px 16px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: #fff;
  margin-bottom: 14px;
}
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; font-size: 13.5px; flex-wrap: wrap; }
.panel-head b { color: var(--ink, #15181c); }

.eval-stats { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; }
.eval-stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 8px;
  background: var(--surface-2, #fbfaf8);
}
.eval-stat.warn { border-color: #f5c2bd; background: #fef4f2; }
.eval-label { font-size: 12px; color: var(--muted); }
.eval-stat b { font-size: 20px; color: var(--ink, #15181c); line-height: 1.3; font-variant-numeric: tabular-nums; }
.eval-stat small { font-size: 11.5px; color: var(--muted); }
.eval-failed { margin-top: 10px; padding: 9px 12px; border: 1px solid #f5c2bd; border-radius: 8px; background: #fef7f6; }
.eval-failed-title { font-size: 12.5px; font-weight: 600; color: #b42318; margin-bottom: 4px; }
.eval-fail-row { display: flex; flex-wrap: wrap; gap: 8px; align-items: baseline; padding: 3px 0; font-size: 12.5px; }
.fail-query { font-weight: 600; color: var(--ink, #15181c); }
.eval-toggle { margin-top: 8px; font-size: 12.5px; }
.eval-table { margin-top: 8px; }
.eval-table :deep(.row-failed td) { background: #fff7f5 !important; }
.eval-hit {
  display: inline-flex;
  align-items: baseline;
  gap: 3px;
  margin: 2px 6px 2px 0;
  padding: 1px 7px;
  border-radius: 6px;
  background: #f4f2ee;
  font-size: 12px;
  color: var(--ink, #15181c);
}
.eval-hit i { font-style: normal; font-size: 11px; color: var(--muted); font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.result-pill { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 11.5px; font-weight: 600; }
.result-pill.pass { background: #e9f7ef; color: #067647; }
.result-pill.fail { background: #fdecea; color: #b42318; }

.search-card :deep(.el-input) { flex: 1; }
.search-row { display: flex; gap: 8px; }
.example-row { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
.example-row .f-chip { cursor: pointer; border: 1px solid var(--line, #e6e4df); background: #fff; }
.search-result { margin-top: 14px; border-top: 1px dashed var(--line, #e6e4df); padding-top: 12px; }
.result-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; font-size: 12.5px; color: var(--muted); }
.term-chip { padding: 2px 8px; border-radius: 999px; background: #15181c; color: #fff; font-size: 11.5px; }
.result-condition { color: var(--muted); }
.hit-list { display: flex; flex-direction: column; gap: 10px; margin-top: 10px; }
.hit-item { padding: 10px 12px; border-radius: 8px; background: var(--surface-2, #fbfaf8); border: 1px solid var(--line, #e6e4df); }
.hit-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 5px; }
.hit-title { font-size: 13px; font-weight: 600; color: var(--ink, #15181c); }
.hit-score { font-size: 12px; color: var(--muted); font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.hit-content { font-size: 12.5px; color: var(--ink, #15181c); line-height: 1.65; white-space: pre-wrap; }

.table-head { padding: 12px 16px 0; margin-bottom: 6px; }
.row-actions { display: flex; flex-wrap: wrap; gap: 8px; }
.link.danger { color: #b42318; }
.badge {
  display: inline-block;
  margin-left: 6px;
  padding: 0 6px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 500;
  vertical-align: 1px;
}
.badge.custom { background: #e8f1ff; color: #175cd3; }
.badge.manual { background: #fff4e5; color: #b54708; }
.empty-hint { padding: 16px 4px; text-align: center; color: var(--muted); font-size: 12.5px; }
.chunk-doc-meta { font-size: 12px; color: var(--muted); margin-bottom: 10px; }
.chunk-item { border: 1px solid var(--line, #e6e4df); border-radius: 8px; padding: 10px 12px; margin-bottom: 10px; background: var(--surface-2, #fbfaf8); }
.chunk-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 5px; }
.chunk-index { font-size: 12px; font-weight: 700; color: var(--ink, #15181c); }
.chunk-content { font-size: 12.5px; line-height: 1.65; color: var(--ink, #15181c); white-space: pre-wrap; }

.edit-form { display: flex; flex-direction: column; gap: 14px; }
.edit-row { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; }
.edit-row.column { align-items: stretch; flex-direction: column; gap: 6px; }
.edit-row label { width: 44px; flex: none; font-size: 13px; color: var(--ink, #15181c); font-weight: 600; }
.edit-row.column label { width: auto; font-weight: 500; color: var(--muted); font-size: 12.5px; line-height: 1.5; }
.edit-row .el-input { flex: 1; min-width: 260px; }

@media (max-width: 1100px) {
  .eval-stats { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
