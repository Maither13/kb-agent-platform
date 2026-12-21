<template>
  <div class="login-page">
    <div class="login-left">
      <div class="hero-badge">Spring Cloud + Vue 3 + uni-app</div>
      <h1>企业智能知识库与<br />AI Agent 协作平台</h1>
      <p>RAG 带权检索附带引用溯源，Agent 智能体受权限约束自动查进度、建工单、指派处理人，配合全链路 TraceID 审计与 ECharts 数据分析看板。</p>
      <div class="feature-list">
        <div class="feat">• 角色级知识库与 Tool 白名单控制</div>
        <div class="feat">• OpenAI 兼容协议 / Ollama / Mock 动态切换</div>
        <div class="feat">• 标准 REST + SSE 流式接口（预留 HarmonyOS）</div>
      </div>
    </div>
    <div class="login-right">
      <div class="login-card">
        <h2>欢迎登录</h2>
        <p class="sub">使用企业账号进入管理后台与 AI 工作台</p>
        <el-form :model="form" @submit.prevent="handleLogin" label-position="top">
          <el-form-item label="用户名">
            <el-input v-model="form.username" size="large" placeholder="请输入用户名" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" size="large" type="password" show-password placeholder="请输入密码" />
          </el-form-item>
          <el-button type="primary" size="large" style="width: 100%; margin-top: 8px" :loading="loading" @click="handleLogin">
            登录系统
          </el-button>
        </el-form>

        <div class="demo-box">
          <div class="demo-title">演示账号（点击快速填充）</div>
          <div class="demo-pills">
            <el-tag class="pill" @click="fill('admin', 'Admin@123')">管理员 admin</el-tag>
            <el-tag class="pill" type="success" @click="fill('support', 'Support@123')">客服主管 support</el-tag>
            <el-tag class="pill" type="warning" @click="fill('employee', 'User@123')">普通员工 employee</el-tag>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const loading = ref(false)
const form = reactive({ username: 'admin', password: '' })

function fill(u: string, p: string) {
  form.username = u
  form.password = p
}

async function handleLogin() {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    await auth.login(form.username, form.password)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.push(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 1.15fr 1fr;
  background: #f4f6f9;
}
.login-left {
  background: linear-gradient(160deg, #0f172a 0%, #1e293b 65%, #1d4ed8 100%);
  color: #f8fafc;
  padding: 72px 64px;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.hero-badge {
  display: inline-block;
  width: fit-content;
  font-size: 12px;
  padding: 4px 12px;
  border-radius: 999px;
  background: rgba(56, 189, 248, 0.16);
  color: #7dd3fc;
  margin-bottom: 20px;
}
.login-left h1 {
  font-size: 36px;
  line-height: 1.25;
  margin: 0 0 18px;
}
.login-left p {
  color: #cbd5e1;
  font-size: 15px;
  line-height: 1.75;
  max-width: 520px;
}
.feature-list {
  margin-top: 28px;
  display: grid;
  gap: 10px;
  color: #e2e8f0;
  font-size: 14px;
}
.login-right {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 36px;
}
.login-card {
  width: 100%;
  max-width: 400px;
  background: #fff;
  border: 1px solid #e5eaf2;
  border-radius: 14px;
  padding: 34px 32px;
  box-shadow: 0 10px 30px rgba(15, 23, 42, 0.06);
}
.login-card h2 {
  margin: 0;
  font-size: 24px;
  color: #0f172a;
}
.sub {
  margin: 6px 0 22px;
  color: #64748b;
  font-size: 13px;
}
.demo-box {
  margin-top: 22px;
  padding-top: 16px;
  border-top: 1px dashed #e2e8f0;
}
.demo-title {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 10px;
}
.demo-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.pill {
  cursor: pointer;
}
@media (max-width: 900px) {
  .login-page { grid-template-columns: 1fr; }
  .login-left { display: none; }
}
</style>
