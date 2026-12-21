<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h2 class="page-title">双轨审计与 AI 调用链日志</h2>
        <p class="page-subtitle">通过 TraceID 串联网关、业务服务、RAG 检索切片与 Agent 工具入参/出参</p>
      </div>
      <div style="display: flex; gap: 8px">
        <el-input v-model="traceQuery" placeholder="按 TraceID 排查" clearable style="width: 220px" @keyup.enter="loadAll" />
        <el-button type="primary" plain @click="loadAll">查询</el-button>
      </div>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="AI 全链路调用日志" name="ai">
        <el-table :data="aiLogs" stripe size="small">
          <el-table-column prop="traceId" label="TraceID" width="150" />
          <el-table-column prop="username" label="用户" width="90" />
          <el-table-column prop="modelName" label="模型" width="150" show-overflow-tooltip />
          <el-table-column prop="questionSummary" label="提问摘要" min-width="200" show-overflow-tooltip />
          <el-table-column prop="hitChunkCount" label="命中切片" width="80" align="right" />
          <el-table-column label="Token" width="90" align="right">
            <template #default="{ row }">{{ row.promptTokens + row.completionTokens }}</template>
          </el-table-column>
          <el-table-column label="TTFT/总耗时" width="120" align="right">
            <template #default="{ row }">{{ row.ttftMs }}/{{ row.totalMs }}ms</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'SUCCESS' ? 'success' : 'danger'">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="详情" width="80">
            <template #default="{ row }">
              <el-button text type="primary" size="small" @click="showDetail(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="后台操作审计日志" name="oper">
        <el-table :data="operLogs" stripe size="small">
          <el-table-column prop="traceId" label="TraceID" width="150" />
          <el-table-column prop="username" label="操作人" width="100" />
          <el-table-column prop="module" label="模块" width="110" />
          <el-table-column prop="action" label="动作" width="160" />
          <el-table-column prop="httpMethod" label="方法" width="76" />
          <el-table-column prop="requestUri" label="接口路径" min-width="200" show-overflow-tooltip />
          <el-table-column prop="durationMs" label="耗时ms" width="80" align="right" />
          <el-table-column prop="status" label="状态" width="90" />
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-drawer v-model="drawer" title="AI 调用链详情" size="560px">
      <template v-if="detail">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="TraceID">{{ detail.traceId }}</el-descriptions-item>
          <el-descriptions-item label="提问">{{ detail.questionSummary }}</el-descriptions-item>
          <el-descriptions-item label="模型 / 供应商">{{ detail.modelName }} / {{ detail.provider }}</el-descriptions-item>
          <el-descriptions-item label="命中切片 ID">{{ detail.hitChunkIds || '无' }}</el-descriptions-item>
          <el-descriptions-item label="是否拒答">{{ detail.isRefused === 1 ? '是' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="Token 统计">Prompt {{ detail.promptTokens }} / Completion {{ detail.completionTokens }}</el-descriptions-item>
          <el-descriptions-item label="异常信息">{{ detail.errorMsg || '无' }}</el-descriptions-item>
        </el-descriptions>
        <h4 style="margin: 16px 0 8px">工具调用 JSON</h4>
        <pre class="json-box">{{ formatJson(detail.toolCallsJson) }}</pre>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import request from '@/utils/request'

const tab = ref('ai')
const traceQuery = ref('')
const aiLogs = ref<any[]>([])
const operLogs = ref<any[]>([])
const drawer = ref(false)
const detail = ref<any>(null)

async function loadAll() {
  const qs = traceQuery.value ? `?traceId=${encodeURIComponent(traceQuery.value)}` : ''
  const [ai, op]: any[] = await Promise.all([
    request.get(`/api/system/logs/ai-calls${qs}`),
    request.get(`/api/system/logs/oper${qs}`)
  ])
  aiLogs.value = ai.records || []
  operLogs.value = op.records || []
}

function showDetail(row: any) {
  detail.value = row
  drawer.value = true
}

function formatJson(raw: string) {
  try { return JSON.stringify(JSON.parse(raw || '[]'), null, 2) } catch { return raw }
}

onMounted(loadAll)
</script>

<style scoped>
.json-box {
  background: #0f172a;
  color: #e2e8f0;
  padding: 12px;
  border-radius: 8px;
  font-size: 12px;
  overflow-x: auto;
  white-space: pre-wrap;
}
</style>
