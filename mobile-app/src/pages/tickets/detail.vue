<template>
  <view class="page-wrap">
    <view v-if="detail" class="card">
      <text class="no">{{ detail.ticketNo }}</text>
      <text class="t-title">{{ detail.title }}</text>
      <text class="desc">{{ detail.description }}</text>
      <view class="meta">状态：{{ detail.status }} · 优先级：{{ detail.priority }}</view>
      <view class="meta">处理人：{{ detail.assigneeName || '待指派' }}</view>
    </view>

    <view v-if="detail?.logs?.length" class="card">
      <text class="sec-title">流转记录</text>
      <view v-for="l in detail.logs" :key="l.id" class="log-item">
        <text class="log-head">{{ l.operatorName }} · {{ l.action }}</text>
        <text class="log-remark">{{ l.remark }}</text>
        <text class="log-time">{{ l.createdAt }}</text>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { request } from '@/utils/request'

const detail = ref<any>(null)
onLoad(async (query: any) => {
  if (query?.ticketNo) {
    detail.value = await request({ url: `/api/biz/tickets/${query.ticketNo}` })
  }
})
</script>

<style scoped>
.page-wrap { padding: 12px; }
.no { display: block; font-size: 12px; color: #64748b; }
.t-title { display: block; font-size: 17px; font-weight: 700; margin: 4px 0 8px; }
.desc { display: block; font-size: 14px; color: #334155; line-height: 1.6; margin-bottom: 10px; }
.meta { font-size: 12px; color: #64748b; margin-top: 4px; }
.sec-title { display: block; font-size: 14px; font-weight: 600; margin-bottom: 10px; }
.log-item { padding: 8px 0; border-bottom: 1px dashed #e2e8f0; }
.log-head { display: block; font-size: 13px; font-weight: 600; }
.log-remark { display: block; font-size: 12px; color: #475569; margin: 2px 0; }
.log-time { font-size: 11px; color: #94a3b8; }
</style>
