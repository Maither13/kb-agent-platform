<template>
  <div class="chat-shell page-card">
    <div class="chat-toolbar">
      <div>
        <h2 class="page-title">AI 智能体联调工作台</h2>
        <p class="page-subtitle">验证 RAG 带权引用角标、Agent 工具执行卡片、SSE 流式打字机与中断控制</p>
      </div>
      <div style="display: flex; gap: 10px; align-items: center">
        <el-select v-model="selectedKbId" placeholder="全部授权知识库" clearable style="width: 200px">
          <el-option v-for="kb in kbs" :key="kb.id" :label="kb.kbName" :value="kb.id" />
        </el-select>
        <el-button @click="resetSession">新建会话</el-button>
      </div>
    </div>

    <div ref="msgListRef" class="msg-list">
      <div v-if="!messages.length" class="empty-prompts">
        <div class="empty-title">快捷测试场景</div>
        <div class="prompt-pills">
          <el-button size="small" @click="quickSend('差旅报销需要什么材料？几天内提交？')">查制度（RAG 引用）</el-button>
          <el-button size="small" @click="quickSend('VPN 远程办公怎么申请？')">查 IT FAQ</el-button>
          <el-button size="small" @click="quickSend('帮我提个工单：办公室3楼打印机卡纸需要维修')">Agent 自动建工单</el-button>
          <el-button size="small" @click="quickSend('查询工单 TK20261220001 状态')">查询工单状态</el-button>
          <el-button size="small" @click="quickSend('火星基地明天天气怎么样？')">无命中拒答兜底</el-button>
        </div>
      </div>

      <div v-for="(m, idx) in messages" :key="idx" :class="['msg-item', m.role]">
        <div class="bubble">
          <div v-if="m.toolCalls?.length" class="tool-cards">
            <div v-for="tc in m.toolCalls" :key="tc.callId" :class="['tool-card', tc.status.toLowerCase()]">
              <span class="tool-name">{{ tc.toolName }}</span>
              <el-tag size="small" :type="toolTagType(tc.status)">{{ tc.status }}</el-tag>
              <span class="tool-summary">{{ tc.resultSummary || tc.argsSummary }}</span>
              <span v-if="tc.durationMs != null" class="tool-ms tabular">{{ tc.durationMs }}ms</span>
            </div>
          </div>

          <div class="msg-text">{{ m.content || (m.streaming ? '正在思考...' : '') }}</div>

          <div v-if="m.citations?.length" class="citation-wrap">
            <el-collapse>
              <el-collapse-item :title="`引用来源 (${m.citations.length})`">
                <div v-for="c in m.citations" :key="c.chunkId" class="cit-item">
                  <span class="cit-idx">[{{ c.index }}]</span>
                  <strong>{{ c.docName }}</strong>
                  <span class="cit-meta">p{{ c.pageNo }} · 相关度 {{ c.score }}</span>
                  <div class="cit-snippet">{{ c.snippet }}</div>
                </div>
              </el-collapse-item>
            </el-collapse>
          </div>

          <div v-if="m.role === 'assistant' && !m.streaming && m.traceId" class="msg-footer">
            <span class="meta-text tabular">Trace: {{ m.traceId }} · {{ m.modelName }} · {{ m.totalMs || 0 }}ms</span>
            <div class="fb-btns">
              <el-button text size="small" :type="m.rating === 1 ? 'primary' : 'info'" @click="sendFeedback(m, 1)">点赞</el-button>
              <el-button text size="small" :type="m.rating === -1 ? 'danger' : 'info'" @click="sendFeedback(m, -1)">点踩</el-button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="chat-input-bar">
      <el-input
        v-model="input"
        type="textarea"
        :rows="2"
        placeholder="输入问题，Enter 发送 / Shift+Enter 换行（例如：帮我提个工单：申请 Git 仓库权限）"
        @keydown.enter.exact.prevent="send"
      />
      <div class="send-actions">
        <el-button v-if="streaming" type="danger" @click="stop">停止生成</el-button>
        <el-button v-else type="primary" :disabled="!input.trim()" @click="send">发送</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { streamChatSse } from '@/utils/sse'

interface ChatMsg {
  role: 'user' | 'assistant'
  content: string
  citations: any[]
  toolCalls: any[]
  streaming?: boolean
  messageId?: string
  traceId?: string
  modelName?: string
  totalMs?: number
  rating?: number
}

const kbs = ref<any[]>([])
const selectedKbId = ref<string | null>(null)
const sessionId = ref<string | null>(null)
const messages = ref<ChatMsg[]>([])
const input = ref('')
const streaming = ref(false)
const msgListRef = ref<HTMLElement>()
let abortCtrl: AbortController | null = null

function toolTagType(status: string) {
  if (status === 'SUCCESS') return 'success'
  if (status === 'RUNNING') return 'warning'
  if (status === 'DENIED') return 'danger'
  return 'info'
}

function resetSession() {
  stop()
  sessionId.value = null
  messages.value = []
}

function quickSend(text: string) {
  input.value = text
  send()
}

function stop() {
  abortCtrl?.abort()
  abortCtrl = null
  streaming.value = false
}

async function scrollBottom() {
  await nextTick()
  if (msgListRef.value) msgListRef.value.scrollTop = msgListRef.value.scrollHeight
}

async function send() {
  const q = input.value.trim()
  if (!q || streaming.value) return
  input.value = ''
  messages.value.push({ role: 'user', content: q, citations: [], toolCalls: [] })
  const aiMsg = reactive<ChatMsg>({ role: 'assistant', content: '', citations: [], toolCalls: [], streaming: true })
  messages.value.push(aiMsg)
  streaming.value = true
  abortCtrl = new AbortController()
  await scrollBottom()

  try {
    await streamChatSse(
      { sessionId: sessionId.value, kbId: selectedKbId.value, question: q },
      {
        onMeta(data) {
          sessionId.value = data.sessionId
          aiMsg.messageId = data.messageId
          aiMsg.traceId = data.traceId
          aiMsg.modelName = data.modelName
        },
        onCitation(data) {
          aiMsg.citations = data.citations || []
          scrollBottom()
        },
        onToolStart(data) {
          aiMsg.toolCalls.push({ callId: data.callId, toolName: data.toolName, argsSummary: data.argsSummary, status: 'RUNNING' })
          scrollBottom()
        },
        onToolEnd(data) {
          const tc = aiMsg.toolCalls.find((t) => t.callId === data.callId)
          if (tc) {
            tc.status = data.status
            tc.resultSummary = data.resultSummary
            tc.durationMs = data.durationMs
          }
          scrollBottom()
        },
        onDelta(data) {
          aiMsg.content += data.content || ''
          scrollBottom()
        },
        onDone(data) {
          aiMsg.totalMs = data.totalMs
          aiMsg.modelName = data.modelName || aiMsg.modelName
          aiMsg.streaming = false
        },
        onError(data) {
          aiMsg.content += `\n[提示] ${data.message}`
          aiMsg.streaming = false
        }
      },
      abortCtrl.signal
    )
  } catch (e: any) {
    if (e?.name !== 'AbortError') {
      aiMsg.content += `\n[连接中断] ${e?.message || ''}`
    }
  } finally {
    aiMsg.streaming = false
    streaming.value = false
    abortCtrl = null
  }
}

async function sendFeedback(m: ChatMsg, rating: number) {
  if (!m.messageId) return
  await request.post('/api/ai/feedback', { messageId: m.messageId, sessionId: sessionId.value, rating })
  m.rating = rating
  ElMessage.success(rating === 1 ? '已记录点赞反馈' : '已记录点踩反馈')
}

onMounted(async () => {
  kbs.value = (await request.get('/api/biz/kb')) as any[]
})
</script>

<style scoped>
.chat-shell {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 96px);
}
.chat-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding-bottom: 14px;
  border-bottom: 1px solid #e5eaf2;
}
.msg-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px 4px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.empty-prompts {
  margin: auto;
  text-align: center;
}
.empty-title {
  color: #64748b;
  font-size: 13px;
  margin-bottom: 12px;
}
.prompt-pills {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
}
.msg-item {
  display: flex;
}
.msg-item.user { justify-content: flex-end; }
.msg-item.assistant { justify-content: flex-start; }
.bubble {
  max-width: 78%;
  padding: 12px 14px;
  border-radius: 10px;
  font-size: 14px;
  line-height: 1.65;
}
.msg-item.user .bubble {
  background: #2563eb;
  color: #fff;
}
.msg-item.assistant .bubble {
  background: #f8fafc;
  border: 1px solid #e5eaf2;
  color: #0f172a;
}
.msg-text { white-space: pre-wrap; }
.tool-cards { display: grid; gap: 6px; margin-bottom: 8px; }
.tool-card {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 6px 10px;
}
.tool-name { font-weight: 600; color: #1e293b; }
.tool-summary { color: #475569; flex: 1; }
.tool-ms { color: #94a3b8; }
.citation-wrap { margin-top: 10px; }
.cit-item { font-size: 12px; padding: 6px 0; border-bottom: 1px dashed #e2e8f0; }
.cit-idx { color: #2563eb; font-weight: 600; margin-right: 4px; }
.cit-meta { color: #64748b; margin-left: 8px; }
.cit-snippet { color: #475569; margin-top: 4px; }
.msg-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px solid #e5eaf2;
}
.meta-text { font-size: 11px; color: #94a3b8; }
.chat-input-bar {
  display: flex;
  gap: 10px;
  padding-top: 12px;
  border-top: 1px solid #e5eaf2;
}
.send-actions {
  display: flex;
  align-items: flex-end;
}
</style>
