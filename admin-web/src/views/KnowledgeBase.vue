<template>
  <div class="kb-page">
    <div class="page-header">
      <div>
        <h2 class="page-title">企业知识库与文档管理</h2>
        <p class="page-subtitle">支持 PDF / DOCX / Markdown / TXT 上传、自动切片向量化与切片溯源检查</p>
      </div>
      <el-button v-perm="'kb:create'" type="primary" @click="openCreateKb">新建知识库</el-button>
    </div>

    <div class="kb-grid">
      <div class="page-card kb-list">
        <div class="sec-title">知识库列表</div>
        <div
          v-for="kb in kbs"
          :key="kb.id"
          :class="['kb-item', activeKb?.id === kb.id ? 'active' : '']"
          @click="selectKb(kb)"
        >
          <div class="kb-name">{{ kb.kbName }}</div>
          <div class="kb-meta">{{ kb.kbCode }} · {{ kb.docCount }} 篇文档 · 切片 {{ kb.chunkSize }}/{{ kb.chunkOverlap }}</div>
        </div>
      </div>

      <div class="page-card kb-docs">
        <div class="docs-header">
          <div class="sec-title">{{ activeKb ? `${activeKb.kbName} — 文档列表` : '请选择左侧知识库' }}</div>
          <el-upload
            v-if="activeKb"
            :show-file-list="false"
            :action="`/api/biz/kb/${activeKb.id}/documents`"
            :headers="uploadHeaders"
            accept=".pdf,.docx,.md,.txt"
            :on-success="onUploadSuccess"
            :on-error="onUploadError"
          >
            <el-button v-perm="'kb:upload'" type="primary" size="small">上传文档</el-button>
          </el-upload>
        </div>

        <el-table :data="docs" stripe size="small" empty-text="暂无文档">
          <el-table-column prop="docName" label="文档名称" min-width="200" />
          <el-table-column prop="fileType" label="类型" width="76" />
          <el-table-column prop="parseStatus" label="解析状态" width="110">
            <template #default="{ row }">
              <el-tag size="small" :type="statusType(row.parseStatus)">{{ row.parseStatus }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="chunkCount" label="切片数" width="80" align="right" />
          <el-table-column prop="createdAt" label="上传时间" width="165" />
          <el-table-column label="操作" width="210" fixed="right">
            <template #default="{ row }">
              <el-button text type="primary" size="small" @click="viewChunks(row)">查看切片</el-button>
              <el-button text type="warning" size="small" @click="reparse(row)">重切片</el-button>
              <el-button v-perm="'kb:delete'" text type="danger" size="small" @click="removeDoc(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="kbDialog" title="新建知识库" width="480px">
      <el-form :model="kbForm" label-width="96px">
        <el-form-item label="编码"><el-input v-model="kbForm.kbCode" placeholder="如 hr_policy" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="kbForm.kbName" placeholder="如 人事与行政制度" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="kbForm.description" type="textarea" /></el-form-item>
        <el-form-item label="切片大小"><el-input-number v-model="kbForm.chunkSize" :min="200" :max="1200" /></el-form-item>
        <el-form-item label="重叠字数"><el-input-number v-model="kbForm.chunkOverlap" :min="0" :max="300" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="kbDialog = false">取消</el-button>
        <el-button type="primary" @click="saveKb">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="chunkDrawer" :title="`切片明细 - ${currentDocName}`" size="560px">
      <div v-for="c in chunks" :key="c.id" class="chunk-card">
        <div class="chunk-head">
          <span>切片 #{{ c.chunkIndex }}</span>
          <span>p{{ c.pageNo }} · {{ c.tokenCount }} tokens</span>
        </div>
        <div v-if="c.heading" class="chunk-heading">{{ c.heading }}</div>
        <div class="chunk-body">{{ c.content }}</div>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const kbs = ref<any[]>([])
const activeKb = ref<any>(null)
const docs = ref<any[]>([])
const kbDialog = ref(false)
const kbForm = reactive({ kbCode: '', kbName: '', description: '', chunkSize: 600, chunkOverlap: 100 })
const chunkDrawer = ref(false)
const currentDocName = ref('')
const chunks = ref<any[]>([])

const uploadHeaders = computed(() => ({ Authorization: `Bearer ${localStorage.getItem('kb_token') || ''}` }))

function statusType(s: string) {
  if (s === 'READY') return 'success'
  if (s === 'PROCESSING' || s === 'PENDING') return 'warning'
  return 'danger'
}

async function loadKbs() {
  kbs.value = (await request.get('/api/biz/kb/all')) as any[]
  if (!activeKb.value && kbs.value.length) {
    selectKb(kbs.value[0])
  } else if (activeKb.value) {
    const found = kbs.value.find((k) => k.id === activeKb.value.id)
    if (found) selectKb(found)
  }
}

async function selectKb(kb: any) {
  activeKb.value = kb
  const res: any = await request.get(`/api/biz/kb/${kb.id}/documents`)
  docs.value = res.records || []
}

function openCreateKb() {
  Object.assign(kbForm, { kbCode: '', kbName: '', description: '', chunkSize: 600, chunkOverlap: 100 })
  kbDialog.value = true
}

async function saveKb() {
  await request.post('/api/biz/kb', kbForm)
  kbDialog.value = false
  ElMessage.success('知识库创建成功')
  loadKbs()
}

function onUploadSuccess() {
  ElMessage.success('文档上传成功，正在后台切片向量化')
  setTimeout(() => { if (activeKb.value) selectKb(activeKb.value); loadKbs() }, 1200)
}

function onUploadError() {
  ElMessage.error('上传失败，请检查文件格式与权限')
}

async function reparse(row: any) {
  await request.post(`/api/biz/kb/documents/${row.id}/reparse`)
  ElMessage.success('已触发重新切片')
  setTimeout(() => activeKb.value && selectKb(activeKb.value), 1000)
}

async function viewChunks(row: any) {
  currentDocName.value = row.docName
  chunks.value = (await request.get(`/api/biz/kb/documents/${row.id}/chunks`)) as any[]
  chunkDrawer.value = true
}

async function removeDoc(row: any) {
  await ElMessageBox.confirm(`确认删除文档「${row.docName}」及关联切片？`, '确认')
  await request.delete(`/api/biz/kb/documents/${row.id}`)
  ElMessage.success('已删除')
  if (activeKb.value) selectKb(activeKb.value)
}

onMounted(loadKbs)
</script>

<style scoped>
.kb-grid {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 16px;
}
.sec-title { font-size: 14px; font-weight: 600; margin-bottom: 12px; color: #0f172a; }
.kb-item {
  padding: 12px;
  border-radius: 8px;
  border: 1px solid #e5eaf2;
  margin-bottom: 10px;
  cursor: pointer;
}
.kb-item.active { border-color: #2563eb; background: #eff6ff; }
.kb-name { font-weight: 600; font-size: 14px; color: #0f172a; }
.kb-meta { font-size: 12px; color: #64748b; margin-top: 4px; }
.docs-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.chunk-card {
  border: 1px solid #e5eaf2;
  border-radius: 8px;
  padding: 12px;
  margin-bottom: 10px;
  background: #f8fafc;
}
.chunk-head { display: flex; justify-content: space-between; font-size: 12px; color: #64748b; margin-bottom: 4px; }
.chunk-heading { font-weight: 600; font-size: 13px; margin-bottom: 4px; }
.chunk-body { font-size: 13px; line-height: 1.6; white-space: pre-wrap; color: #1e293b; }
</style>
