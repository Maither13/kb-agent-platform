<template>
  <view class="chat-page">
    <view class="kb-bar">
      <picker :range="kbNames" @change="onPickKb">
        <view class="kb-picker">知识库：{{ currentKbName }} ▾</view>
      </picker>
      <text class="new-btn" @click="newChat">新对话</text>
    </view>

    <scroll-view scroll-y class="msg-scroll" :scroll-top="scrollTop" :scroll-with-animation="true">
      <view v-if="!messages.length" class="welcome">
        <text class="w-title">有什么可以帮您？</text>
        <view class="quick-grid">
          <view class="quick" @click="quick('差旅报销需要哪些材料？')">差旅报销规范</view>
          <view class="quick" @click="quick('VPN 远程办公如何开通？')">VPN 申请流程</view>
          <view class="quick" @click="quick('帮我提个工单：会议室投影仪故障')">自动创建工单</view>
          <view class="quick" @click="quick('查询我的工单列表')">查看我的工单</view>
        </view>
      </view>

      <view v-for="(m, idx) in messages" :key="idx" :class="['msg-row', m.role]">
        <view class="bubble">
          <view v-if="m.toolCalls.length" class="tool-list">
            <view v-for="tc in m.toolCalls" :key="tc.callId" class="tool-card">
              <text class="t-name">{{ tc.toolName }}</text>
              <text :class="['t-status', tc.status.toLowerCase()]">{{ tc.status }}</text>
              <text class="t-desc">{{ tc.resultSummary || tc.argsSummary }}</text>
            </view>
          </view>

          <text class="msg-content">{{ m.content || (m.streaming ? '思考中...' : '') }}</text>

          <view v-if="m.citations.length" class="cit-box">
            <text class="cit-toggle" @click="m.showCit = !m.showCit">
              {{ m.showCit ? '收起' : '展开' }}引用来源 ({{ m.citations.length }})
            </text>
            <view v-if="m.showCit" class="cit-list">
              <view v-for="c in m.citations" :key="c.chunkId" class="cit-item">
                <text class="cit-title">[{{ c.index }}] {{ c.docName }} (p{{ c.pageNo }})</text>
                <text class="cit-snippet">{{ c.snippet }}</text>
              </view>
            </view>
          </view>

          <view v-if="m.role === 'assistant' && !m.streaming && m.messageId" class="fb-row">
            <text :class="['fb-btn', m.rating === 1 ? 'active' : '']" @click="feedback(m, 1)">有用</text>
            <text :class="['fb-btn', m.rating === -1 ? 'bad' : '']" @click="feedback(m, -1)">无用</text>
          </view>
        </view>
      </view>
    </scroll-view>

    <view class="input-bar">
      <input v-model="draft" class="chat-ipt" confirm-type="send" placeholder="输入问题或说「帮我提个工单」..." @confirm="send" />
      <button v-if="streaming" class="stop-btn" @click="stop">停止</button>
      <button v-else class="send-btn" @click="send">发送</button>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '@/utils/request'
import { startChatStream, type StreamController } from '@/utils/stream'

interface Msg {
  role: 'user' | 'assistant'
  content: string
  citations: any[]
  toolCalls: any[]
  showCit?: boolean
  streaming?: boolean
  messageId?: string
  rating?: number
}

const kbs = ref<any[]>([])
const selectedKbId = ref<string | null>(null)
const sessionId = ref<string | null>(null)
const messages = ref<Msg[]>([])
const draft = ref('')
const streaming = ref(false)
const scrollTop = ref(0)
let streamCtrl: StreamController | null = null

const kbNames = computed(() => ['全部授权知识库', ...kbs.value.map((k) => k.kbName)])
const currentKbName = computed(() => {
  if (!selectedKbId.value) return '全部授权知识库'
  return kbs.value.find((k) => k.id === selectedKbId.value)?.kbName || '全部授权知识库'
})

function onPickKb(e: any) {
  const idx = Number(e.detail.value)
  selectedKbId.value = idx === 0 ? null : kbs.value[idx - 1]?.id || null
}

function newChat() {
  stop()
  sessionId.value = null
  messages.value = []
}

function stop() {
  streamCtrl?.abort()
  streamCtrl = null
  streaming.value = false
}

function quick(q: string) {
  draft.value = q
  send()
}

function bumpScroll() {
  scrollTop.value += 999
}

function send() {
  const q = draft.value.trim()
  if (!q || streaming.value) return
  draft.value = ''
  messages.value.push({ role: 'user', content: q, citations: [], toolCalls: [] })
  const aiMsg = reactive<Msg>({ role: 'assistant', content: '', citations: [], toolCalls: [], streaming: true, showCit: false })
  messages.value.push(aiMsg)
  streaming.value = true
  bumpScroll()

  streamCtrl = startChatStream(
    { sessionId: sessionId.value, kbId: selectedKbId.value, question: q },
    {
      onMeta(data) {
        sessionId.value = data.sessionId
        aiMsg.messageId = data.messageId
      },
      onCitation(data) {
        aiMsg.citations = data.citations || []
        bumpScroll()
      },
      onToolStart(data) {
        aiMsg.toolCalls.push({ callId: data.callId, toolName: data.toolName, argsSummary: data.argsSummary, status: 'RUNNING' })
        bumpScroll()
      },
      onToolEnd(data) {
        const tc = aiMsg.toolCalls.find((t) => t.callId === data.callId)
        if (tc) {
          tc.status = data.status
          tc.resultSummary = data.resultSummary
        }
        bumpScroll()
      },
      onDelta(data) {
        aiMsg.content += data.content || ''
        bumpScroll()
      },
      onDone() {
        aiMsg.streaming = false
        streaming.value = false
      },
      onError(err) {
        aiMsg.content += `\n[提示] ${err.message}`
        aiMsg.streaming = false
        streaming.value = false
      }
    }
  )
}

async function feedback(m: Msg, rating: number) {
  if (!m.messageId) return
  await request({ url: '/api/ai/feedback', method: 'POST', data: { messageId: m.messageId, sessionId: sessionId.value, rating } })
  m.rating = rating
  uni.showToast({ title: rating === 1 ? '已点赞' : '已反馈', icon: 'none' })
}

async function resumeIfNeeded() {
  const resumeId = uni.getStorageSync('kb_resume_session_id')
  if (!resumeId) return
  uni.removeStorageSync('kb_resume_session_id')
  sessionId.value = String(resumeId)
  const list = await request<any[]>({ url: `/api/ai/sessions/${resumeId}/messages` })
  messages.value = (list || []).map((m) => ({
    role: m.role,
    content: m.content,
    citations: safeParse(m.citationsJson),
    toolCalls: safeParse(m.toolCallsJson),
    messageId: m.id,
    rating: m.userRating || undefined
  }))
  bumpScroll()
}

function safeParse(raw: string) {
  try { return JSON.parse(raw || '[]') } catch { return [] }
}

onShow(async () => {
  if (!uni.getStorageSync('kb_token')) return
  kbs.value = (await request<any[]>({ url: '/api/biz/kb' }).catch(() => [])) || []
  await resumeIfNeeded()
})
</script>

<style scoped>
.chat-page {
  display: flex;
  flex-direction: column;
  height: calc(100vh - var(--window-top, 0px) - var(--window-bottom, 0px));
  overflow: hidden;
  position: relative;
  background: #f4f6f9;
}
.kb-bar {
  flex-shrink: 0;
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 14px;
  background: #fff;
  border-bottom: 1px solid #e5eaf2;
  z-index: 10;
}
.kb-picker { font-size: 13px; color: #1e293b; font-weight: 500; }
.new-btn { font-size: 13px; color: #2563eb; }
.msg-scroll {
  flex: 1;
  height: 0;
  min-height: 0;
  padding: 12px 12px 92px;
  box-sizing: border-box;
}
.welcome { padding: 48px 10px; text-align: center; }
.w-title { font-size: 18px; font-weight: 600; color: #0f172a; }
.quick-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; margin-top: 20px; }
.quick { background: #fff; border: 1px solid #e2e8f0; border-radius: 10px; padding: 12px; font-size: 13px; color: #334155; }
.msg-row { display: flex; margin-bottom: 12px; }
.msg-row.user { justify-content: flex-end; }
.bubble { max-width: 84%; padding: 10px 12px; border-radius: 12px; font-size: 14px; line-height: 1.6; }
.msg-row.user .bubble { background: #2563eb; color: #fff; }
.msg-row.assistant .bubble { background: #fff; border: 1px solid #e5eaf2; color: #0f172a; }
.msg-content { white-space: pre-wrap; }
.tool-card { display: flex; flex-wrap: wrap; gap: 6px; font-size: 11px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 6px; padding: 6px 8px; margin-bottom: 6px; }
.t-name { font-weight: 600; }
.t-status.success { color: #059669; }
.t-status.denied { color: #dc2626; }
.t-desc { color: #475569; }
.cit-box { margin-top: 8px; padding-top: 6px; border-top: 1px dashed #e2e8f0; }
.cit-toggle { font-size: 12px; color: #2563eb; }
.cit-item { margin-top: 6px; font-size: 12px; }
.cit-title { display: block; font-weight: 600; color: #334155; }
.cit-snippet { display: block; color: #64748b; }
.fb-row { display: flex; gap: 14px; margin-top: 8px; }
.fb-btn { font-size: 12px; color: #64748b; }
.fb-btn.active { color: #2563eb; font-weight: 600; }
.fb-btn.bad { color: #dc2626; font-weight: 600; }
.input-bar {
  position: fixed;
  left: 12px;
  right: 12px;
  bottom: calc(var(--window-bottom, 0px) + 12px + env(safe-area-inset-bottom, 0px));
  z-index: 30;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 6px 6px 14px;
  background: rgba(255, 255, 255, 0.94);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border-radius: 28px;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.12), 0 0 0 1px rgba(226, 232, 240, 0.9);
}
.chat-ipt {
  flex: 1;
  min-width: 0;
  height: 36px;
  line-height: 36px;
  background: transparent;
  padding: 0 4px;
  font-size: 14px;
}
.send-btn,
.stop-btn {
  margin: 0;
  flex-shrink: 0;
  height: 36px;
  line-height: 36px;
  padding: 0 18px;
  border-radius: 999px;
  font-size: 13px;
  color: #fff;
}
.send-btn::after,
.stop-btn::after {
  border: none;
}
.send-btn { background: #2563eb; }
.stop-btn { background: #dc2626; }
</style>
