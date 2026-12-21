<template>
  <view class="page-wrap">
    <text class="sec-title">历史会话</text>
    <view v-for="s in sessions" :key="s.id" class="card" @click="open(s.id)">
      <view class="row">
        <text class="title">{{ s.title }}</text>
        <text class="del" @click.stop="remove(s.id)">删除</text>
      </view>
      <text class="meta">{{ s.messageCount }} 条消息 · {{ s.lastMessageAt }}</text>
    </view>
    <view v-if="!sessions.length" class="empty">暂无历史对话</view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '@/utils/request'

const sessions = ref<any[]>([])
async function load() {
  sessions.value = (await request<any[]>({ url: '/api/ai/sessions' })) || []
}
function open(id: string) {
  uni.setStorageSync('kb_resume_session_id', id)
  uni.switchTab({ url: '/pages/chat/chat' })
}
async function remove(id: string) {
  await request({ url: `/api/ai/sessions/${id}`, method: 'DELETE' })
  load()
}
onShow(() => {
  if (uni.getStorageSync('kb_token')) load()
})
</script>

<style scoped>
.page-wrap { padding: 12px; }
.sec-title { display: block; font-size: 16px; font-weight: 600; margin-bottom: 12px; }
.row { display: flex; justify-content: space-between; align-items: center; }
.title { font-size: 14px; font-weight: 600; color: #0f172a; }
.del { font-size: 12px; color: #dc2626; }
.meta { display: block; font-size: 12px; color: #94a3b8; margin-top: 6px; }
.empty { text-align: center; color: #94a3b8; padding: 48px 0; }
</style>
