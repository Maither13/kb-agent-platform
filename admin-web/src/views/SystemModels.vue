<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h2 class="page-title">模型路由与 Prompt 模板</h2>
        <p class="page-subtitle">禁止明文存储 API Key，仅登记环境变量名（如 OPENAI_API_KEY）；支持远程与本地 Ollama 动态切换</p>
      </div>
      <el-button v-perm="'sys:model:edit'" type="primary" @click="openCreate">新增模型配置</el-button>
    </div>

    <el-tabs v-model="tab">
      <el-tab-pane label="模型路由配置" name="models">
        <el-table :data="models" stripe size="small">
          <el-table-column prop="configName" label="配置名称" min-width="170" />
          <el-table-column prop="provider" label="供应商" width="120" />
          <el-table-column prop="purpose" label="用途" width="100" />
          <el-table-column prop="modelName" label="模型名" min-width="160" />
          <el-table-column prop="apiKeyRef" label="Key 环境变量" width="160" />
          <el-table-column label="就绪状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="row.apiKeyConfigured ? 'success' : 'warning'">
                {{ row.apiKeyConfigured ? '已就绪' : '缺 Key' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="默认路由" width="90">
            <template #default="{ row }">
              <el-tag v-if="row.isDefault" size="small" type="primary">默认</el-tag>
              <span v-else style="color: #94a3b8">备选</span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button v-if="!row.isDefault" v-perm="'sys:model:edit'" text type="primary" size="small" @click="setDefault(row)">设为默认</el-button>
              <el-button v-perm="'sys:model:edit'" text type="danger" size="small" @click="remove(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="Prompt 模板版本" name="prompts">
        <el-table :data="prompts" stripe size="small">
          <el-table-column prop="templateKey" label="模板 Key" width="150" />
          <el-table-column prop="version" label="版本" width="80" />
          <el-table-column prop="title" label="名称" width="180" />
          <el-table-column prop="content" label="内容" show-overflow-tooltip />
          <el-table-column label="激活" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.isActive ? 'success' : 'info'">{{ row.isActive ? '使用中' : '历史' }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="dialog" title="新增模型配置" width="520px">
      <el-form :model="form" label-width="110px">
        <el-form-item label="配置名称"><el-input v-model="form.configName" /></el-form-item>
        <el-form-item label="协议供应商">
          <el-select v-model="form.provider" style="width: 100%">
            <el-option label="Mock 内置演示" value="mock" />
            <el-option label="OpenAI 兼容" value="openai_compat" />
            <el-option label="通义千问 DashScope" value="dashscope" />
            <el-option label="本地 Ollama" value="ollama" />
          </el-select>
        </el-form-item>
        <el-form-item label="Base URL"><el-input v-model="form.baseUrl" placeholder="如 http://127.0.0.1:11434" /></el-form-item>
        <el-form-item label="Key 环境变量"><el-input v-model="form.apiKeyRef" placeholder="如 OPENAI_API_KEY（禁止填明文 sk-）" /></el-form-item>
        <el-form-item label="模型名"><el-input v-model="form.modelName" placeholder="如 qwen2.5:7b" /></el-form-item>
        <el-form-item label="用途">
          <el-radio-group v-model="form.purpose">
            <el-radio value="CHAT">CHAT</el-radio>
            <el-radio value="EMBEDDING">EMBEDDING</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const tab = ref('models')
const models = ref<any[]>([])
const prompts = ref<any[]>([])
const dialog = ref(false)
const form = reactive({
  configName: '', provider: 'ollama', baseUrl: 'http://127.0.0.1:11434',
  apiKeyRef: '', modelName: 'qwen2.5:7b', purpose: 'CHAT', timeoutSeconds: 60, temperature: 0.3, weight: 80, isDefault: 0
})

async function load() {
  const [m, p]: any[] = await Promise.all([request.get('/api/system/models'), request.get('/api/system/prompts')])
  models.value = m || []
  prompts.value = p || []
}

function openCreate() { dialog.value = true }
async function save() {
  await request.post('/api/system/models', form)
  dialog.value = false
  ElMessage.success('已保存模型配置')
  load()
}
async function setDefault(row: any) {
  await request.put(`/api/system/models/${row.id}/default`)
  ElMessage.success(`已切换默认模型为 ${row.configName}`)
  load()
}
async function remove(row: any) {
  await request.delete(`/api/system/models/${row.id}`)
  load()
}
onMounted(load)
</script>
