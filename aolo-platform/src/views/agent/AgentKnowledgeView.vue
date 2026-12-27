<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  listKbChunks,
  listKbDocuments,
  searchKb,
  type KbChunk,
  type KbDocument,
  type KbSearchResult,
} from '@/api/agent'

interface KbDocumentListData {
  documents: KbDocument[]
  totalDocuments: number
  totalChunks: number
}

const loading = ref(false)
const docsData = ref<KbDocumentListData>({ documents: [], totalDocuments: 0, totalChunks: 0 })

const query = ref('')
const searching = ref(false)
const searchResult = ref<KbSearchResult | null>(null)

const examples = ['怎么申请退款或退货', '优惠券怎么用', '人工客服怎么联系', '推荐一款耳机']

const chunkDrawer = reactive({
  open: false,
  loading: false,
  doc: null as KbDocument | null,
  chunks: [] as KbChunk[],
})

async function load() {
  loading.value = true
  try {
    docsData.value = await listKbDocuments()
  } finally {
    loading.value = false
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

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1>智能客服 · 知识库</h1>
        <p class="page-sub">
          RAG 知识库全部文档与分块均由智能客服服务启动时从 <code>resources/kb/*.md</code> 自动切块入库；可在下方输入问题模拟检索，查看命中的知识片段与分数。
        </p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div class="kb-summary">
      <span class="kb-chip">文档 <b>{{ docsData.totalDocuments }}</b> 篇</span>
      <span class="kb-chip">分块 <b>{{ docsData.totalChunks }}</b> 个</span>
      <span class="kb-chip">切块上限 <b>160</b> 字 / 段</span>
      <span class="kb-chip">检索方式 <b>领域词典 + BM25</b></span>
      <span class="kb-chip">默认返回 <b>Top-3</b> · 阈值 <b>0.9</b></span>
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
        <span class="meta">点击“查看分块”可看到每篇文档实际切出的片段内容</span>
      </div>
      <el-table :data="docsData.documents" row-key="id">
        <el-table-column label="标题" min-width="190">
          <template #default="{ row }">
            <div class="title">{{ row.title }}</div>
          </template>
        </el-table-column>
        <el-table-column label="来源文件" min-width="150">
          <template #default="{ row }"><span class="mono">{{ row.sourceKey }}.md</span></template>
        </el-table-column>
        <el-table-column label="分类" width="110">
          <template #default="{ row }"><span class="status-pill draft">{{ row.category }}</span></template>
        </el-table-column>
        <el-table-column label="分块数" width="80">
          <template #default="{ row }"><span class="mono">{{ row.chunkCount }}</span></template>
        </el-table-column>
        <el-table-column label="最近更新" width="170">
          <template #default="{ row }"><span class="meta">{{ row.updatedAt || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <button class="link" @click="openChunks(row)">查看分块</button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!docsData.documents.length && !loading" class="empty-hint">暂无知识库文档</div>
    </div>

    <!-- 分块抽屉 -->
    <el-drawer v-model="chunkDrawer.open" :title="chunkDrawer.doc ? `${chunkDrawer.doc.title} · 分块` : '分块'" size="580px">
      <div v-loading="chunkDrawer.loading" class="chunk-wrap">
        <div v-if="chunkDrawer.doc" class="chunk-doc-meta">
          来源：{{ chunkDrawer.doc.sourceKey }}.md · 分类：{{ chunkDrawer.doc.category }} · 共 {{ chunkDrawer.chunks.length }} 个分块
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
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; max-width: 820px; line-height: 1.6; }
.page-sub code { color: var(--ink, #15181c); }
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
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; font-size: 13.5px; }
.panel-head b { color: var(--ink, #15181c); }
.search-card :deep(.el-input) { flex: 1; }
.search-row { display: flex; gap: 8px; }
.example-row { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; margin-top: 10px; }
.example-row .f-chip { cursor: pointer; border: 1px solid var(--line, #e6e4df); background: #fff; }
.search-result { margin-top: 14px; border-top: 1px dashed var(--line, #e6e4df); padding-top: 12px; }
.result-meta { display: flex; align-items: center; flex-wrap: wrap; gap: 6px; font-size: 12.5px; color: var(--muted); }
.term-chip {
  padding: 2px 8px;
  border-radius: 999px;
  background: #15181c;
  color: #fff;
  font-size: 11.5px;
}
.result-condition { color: var(--muted); }
.hit-list { display: flex; flex-direction: column; gap: 10px; margin-top: 10px; }
.hit-item { padding: 10px 12px; border-radius: 8px; background: var(--surface-2, #fbfaf8); border: 1px solid var(--line, #e6e4df); }
.hit-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 5px; }
.hit-title { font-size: 13px; font-weight: 600; color: var(--ink, #15181c); }
.hit-score { font-size: 12px; color: var(--muted); font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.hit-content { font-size: 12.5px; color: var(--ink, #15181c); line-height: 1.65; white-space: pre-wrap; }
.table-head { padding: 12px 16px 0; margin-bottom: 6px; }
.empty-hint { padding: 16px 4px; text-align: center; color: var(--muted); font-size: 12.5px; }
.chunk-doc-meta { font-size: 12px; color: var(--muted); margin-bottom: 10px; }
.chunk-item { border: 1px solid var(--line, #e6e4df); border-radius: 8px; padding: 10px 12px; margin-bottom: 10px; background: var(--surface-2, #fbfaf8); }
.chunk-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 5px; }
.chunk-index { font-size: 12px; font-weight: 700; color: var(--ink, #15181c); }
.chunk-content { font-size: 12.5px; line-height: 1.65; color: var(--ink, #15181c); white-space: pre-wrap; }
</style>
