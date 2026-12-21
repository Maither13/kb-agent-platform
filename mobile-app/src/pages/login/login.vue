<template>
  <view class="login-wrap">
    <view class="logo-box">
      <view class="logo">KB</view>
      <text class="title">智库 Agent 助手</text>
      <text class="sub">企业知识库问答 · 自动工单协作</text>
    </view>

    <view class="card">
      <view class="field">
        <text class="label">用户名</text>
        <input v-model="username" class="ipt" placeholder="请输入账号" />
      </view>
      <view class="field">
        <text class="label">密码</text>
        <input v-model="password" password class="ipt" placeholder="请输入密码" />
      </view>
      <button class="btn-primary" :loading="loading" @click="submit">登 录</button>
    </view>

    <view class="demo-row">
      <text class="demo-label">演示填充：</text>
      <text class="chip" @click="fill('employee', 'User@123')">员工</text>
      <text class="chip" @click="fill('support', 'Support@123')">客服主管</text>
      <text class="chip" @click="fill('admin', 'Admin@123')">管理员</text>
    </view>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { request } from '@/utils/request'

const username = ref('employee')
const password = ref('')
const loading = ref(false)

function fill(u: string, p: string) {
  username.value = u
  password.value = p
}

async function submit() {
  if (!username.value || !password.value) {
    uni.showToast({ title: '请输入账号和密码', icon: 'none' })
    return
  }
  loading.value = true
  try {
    const data = await request<any>({
      url: '/api/system/auth/login',
      method: 'POST',
      data: { username: username.value, password: password.value }
    })
    uni.setStorageSync('kb_token', data.token)
    uni.setStorageSync('kb_user', data.user)
    uni.switchTab({ url: '/pages/chat/chat' })
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-wrap { padding: 48px 20px 24px; }
.logo-box { display: flex; flex-direction: column; align-items: center; margin-bottom: 28px; }
.logo { width: 58px; height: 58px; border-radius: 16px; background: linear-gradient(135deg, #2563eb, #38bdf8); color: #fff; font-size: 22px; font-weight: 700; display: flex; align-items: center; justify-content: center; margin-bottom: 12px; }
.title { font-size: 22px; font-weight: 700; color: #0f172a; }
.sub { font-size: 13px; color: #64748b; margin-top: 6px; }
.field { margin-bottom: 14px; }
.label { display: block; font-size: 13px; color: #475569; margin-bottom: 6px; }
.ipt { background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 10px 12px; font-size: 15px; }
.btn-primary { background: #2563eb; color: #fff; border-radius: 8px; font-size: 15px; margin-top: 8px; }
.demo-row { display: flex; align-items: center; justify-content: center; gap: 10px; margin-top: 16px; }
.demo-label { font-size: 12px; color: #64748b; }
.chip { font-size: 12px; color: #2563eb; background: #eff6ff; padding: 4px 10px; border-radius: 999px; }
</style>
