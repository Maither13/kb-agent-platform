<template>
  <view class="page-wrap">
    <view class="top-actions">
      <text class="sec-title">我的工单</text>
      <text class="create-btn" @click="showForm = !showForm">{{ showForm ? '取消' : '+ 新建工单' }}</text>
    </view>

    <view v-if="showForm" class="card">
      <input v-model="title" class="ipt" placeholder="请输入工单标题" />
      <textarea v-model="desc" class="area" placeholder="描述遇到的问题..." />
      <button class="btn-primary" @click="create">提交工单</button>
    </view>

    <view v-for="t in tickets" :key="t.id" class="card" @click="goDetail(t.ticketNo)">
      <view class="row-top">
        <text class="no">{{ t.ticketNo }}</text>
        <text class="status">{{ t.status }}</text>
      </view>
      <text class="t-title">{{ t.title }}</text>
      <view class="row-bot">
        <text>{{ t.category }} · {{ t.priority }}</text>
        <text>{{ t.sourceType }}</text>
      </view>
    </view>

    <view v-if="!tickets.length" class="empty">暂无工单记录</view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '@/utils/request'

const tickets = ref<any[]>([])
const showForm = ref(false)
const title = ref('')
const desc = ref('')

async function load() {
  const res = await request<any>({ url: '/api/biz/tickets?mineOnly=true' })
  tickets.value = res?.records || []
}

async function create() {
  if (!title.value.trim()) return
  await request({ url: '/api/biz/tickets', method: 'POST', data: { title: title.value, description: desc.value || title.value, category: 'IT_SUPPORT', priority: 'MEDIUM' } })
  title.value = ''
  desc.value = ''
  showForm.value = false
  uni.showToast({ title: '已创建', icon: 'success' })
  load()
}

function goDetail(ticketNo: string) {
  uni.navigateTo({ url: `/pages/tickets/detail?ticketNo=${ticketNo}` })
}

onShow(() => {
  if (uni.getStorageSync('kb_token')) load()
})
</script>

<style scoped>
.page-wrap { padding: 12px; }
.top-actions { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.sec-title { font-size: 16px; font-weight: 600; }
.create-btn { color: #2563eb; font-size: 14px; }
.ipt { background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 8px 10px; margin-bottom: 8px; }
.area { width: 100%; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 8px 10px; height: 70px; box-sizing: border-box; margin-bottom: 8px; }
.btn-primary { background: #2563eb; color: #fff; font-size: 14px; border-radius: 8px; }
.row-top { display: flex; justify-content: space-between; font-size: 12px; margin-bottom: 4px; }
.no { color: #64748b; }
.status { color: #2563eb; font-weight: 600; }
.t-title { display: block; font-size: 15px; font-weight: 600; margin-bottom: 6px; }
.row-bot { display: flex; justify-content: space-between; font-size: 12px; color: #94a3b8; }
.empty { text-align: center; color: #94a3b8; padding: 48px 0; }
</style>
