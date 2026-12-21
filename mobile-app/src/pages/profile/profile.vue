<template>
  <view class="page-wrap">
    <view class="card profile-card">
      <view class="avatar">{{ (user?.nickname || 'U').slice(0, 1) }}</view>
      <view>
        <text class="name">{{ user?.nickname || '未登录' }}</text>
        <text class="sub">{{ user?.username }} · {{ (user?.roleCodes || []).join(' / ') }}</text>
      </view>
    </view>

    <view class="card">
      <text class="info">架构模式：前后端分离（标准 REST + SSE）</text>
      <text class="info">已预留：H5 / 微信小程序 / Android / iOS / HarmonyOS</text>
    </view>

    <button class="logout-btn" @click="logout">退出登录</button>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'

const user = ref<any>(null)
onShow(() => {
  user.value = uni.getStorageSync('kb_user') || null
})
function logout() {
  uni.removeStorageSync('kb_token')
  uni.removeStorageSync('kb_user')
  uni.reLaunch({ url: '/pages/login/login' })
}
</script>

<style scoped>
.page-wrap { padding: 12px; }
.profile-card { display: flex; align-items: center; gap: 12px; }
.avatar { width: 48px; height: 48px; border-radius: 50%; background: #2563eb; color: #fff; font-size: 20px; font-weight: 700; display: flex; align-items: center; justify-content: center; }
.name { display: block; font-size: 16px; font-weight: 600; }
.sub { display: block; font-size: 12px; color: #64748b; margin-top: 2px; }
.info { display: block; font-size: 13px; color: #475569; margin-bottom: 6px; }
.logout-btn { background: #ffffff; color: #dc2626; border: 1px solid #fecaca; border-radius: 8px; margin-top: 12px; }
</style>
