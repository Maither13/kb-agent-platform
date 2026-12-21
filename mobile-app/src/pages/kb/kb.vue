<template>
  <view class="page-wrap">
    <text class="sec-title">已授权企业知识库</text>
    <view v-for="kb in kbs" :key="kb.id" class="card">
      <text class="name">{{ kb.kbName }}</text>
      <text class="desc">{{ kb.description }}</text>
      <text class="meta">编码：{{ kb.kbCode }} · 文档数：{{ kb.docCount }}</text>
    </view>
    <view v-if="!kbs.length" class="empty">当前账号暂无可访问知识库</view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { request } from '@/utils/request'

const kbs = ref<any[]>([])
onShow(async () => {
  if (!uni.getStorageSync('kb_token')) return
  kbs.value = (await request<any[]>({ url: '/api/biz/kb' })) || []
})
</script>

<style scoped>
.page-wrap { padding: 12px; }
.sec-title { display: block; font-size: 16px; font-weight: 600; margin-bottom: 12px; }
.name { display: block; font-size: 15px; font-weight: 600; color: #0f172a; }
.desc { display: block; font-size: 13px; color: #475569; margin: 4px 0 6px; }
.meta { font-size: 12px; color: #94a3b8; }
.empty { text-align: center; color: #94a3b8; padding: 48px 0; }
</style>
