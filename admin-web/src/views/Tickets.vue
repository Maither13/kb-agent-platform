<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h2 class="page-title">业务工单协作中心</h2>
        <p class="page-subtitle">统一管理手动与 AI Agent 自动创建的工单、指派处理人及流转记录</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-select v-model="filterStatus" placeholder="全部状态" clearable style="width: 130px" @change="load">
          <el-option label="待处理 OPEN" value="OPEN" />
          <el-option label="处理中 IN_PROGRESS" value="IN_PROGRESS" />
          <el-option label="已解决 RESOLVED" value="RESOLVED" />
          <el-option label="已关闭 CLOSED" value="CLOSED" />
        </el-select>
        <el-button type="primary" @click="openCreate">创建工单</el-button>
      </div>
    </div>

    <el-table :data="tickets" stripe size="small">
      <el-table-column prop="ticketNo" label="工单编号" width="150" />
      <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip />
      <el-table-column prop="category" label="分类" width="110" />
      <el-table-column prop="priority" label="优先级" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.priority === 'HIGH' ? 'danger' : row.priority === 'MEDIUM' ? 'warning' : 'info'">
            {{ row.priority }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="120">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTag(row.status)">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sourceType" label="来源" width="84">
        <template #default="{ row }">
          <el-tag size="small" :type="row.sourceType === 'AGENT' ? 'primary' : 'info'" effect="plain">
            {{ row.sourceType }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="creatorName" label="创建人" width="100" />
      <el-table-column prop="assigneeName" label="处理人" width="100" />
      <el-table-column label="操作" width="110" fixed="right">
        <template #default="{ row }">
          <el-button text type="primary" size="small" @click="openDetail(row)">详情 / 流转</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="createDialog" title="创建业务工单" width="500px">
      <el-form :model="form" label-width="84px">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="分类">
          <el-select v-model="form.category" style="width: 100%">
            <el-option label="IT 技术支持" value="IT_SUPPORT" />
            <el-option label="权限与账号" value="IT_ACCESS" />
            <el-option label="财务报销" value="FINANCE" />
            <el-option label="人事行政" value="HR" />
          </el-select>
        </el-form-item>
        <el-form-item label="优先级">
          <el-select v-model="form.priority" style="width: 100%">
            <el-option label="高" value="HIGH" />
            <el-option label="中" value="MEDIUM" />
            <el-option label="低" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item label="描述"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialog = false">取消</el-button>
        <el-button type="primary" @click="submitCreate">提交</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailDrawer" title="工单详情与流转" size="500px">
      <template v-if="detail">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="工单号">{{ detail.ticketNo }}</el-descriptions-item>
          <el-descriptions-item label="标题">{{ detail.title }}</el-descriptions-item>
          <el-descriptions-item label="描述">{{ detail.description }}</el-descriptions-item>
          <el-descriptions-item label="当前状态">{{ detail.status }}</el-descriptions-item>
          <el-descriptions-item label="处理人">{{ detail.assigneeName || '待指派' }}</el-descriptions-item>
        </el-descriptions>

        <div class="op-block">
          <h4>指派处理人</h4>
          <div style="display: flex; gap: 8px">
            <el-select v-model="assignUserId" placeholder="选择处理人" style="flex: 1">
              <el-option v-for="u in users" :key="u.id" :label="`${u.nickname} (${u.username})`" :value="u.id" />
            </el-select>
            <el-button v-perm="'ticket:assign'" type="primary" @click="doAssign">指派</el-button>
          </div>
        </div>

        <div class="op-block">
          <h4>变更状态</h4>
          <div style="display: flex; gap: 8px; flex-wrap: wrap">
            <el-button size="small" @click="doStatus('IN_PROGRESS')">处理中</el-button>
            <el-button size="small" type="success" @click="doStatus('RESOLVED')">标记已解决</el-button>
            <el-button size="small" type="info" @click="doStatus('CLOSED')">关闭工单</el-button>
          </div>
        </div>

        <div class="op-block">
          <h4>流转时间线</h4>
          <el-timeline>
            <el-timeline-item v-for="l in detail.logs" :key="l.id" :timestamp="l.createdAt" placement="top">
              <strong>{{ l.operatorName }}</strong> · {{ l.action }}
              <div style="color: #64748b; font-size: 12px">{{ l.remark }}</div>
            </el-timeline-item>
          </el-timeline>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const tickets = ref<any[]>([])
const users = ref<any[]>([])
const filterStatus = ref('')
const createDialog = ref(false)
const detailDrawer = ref(false)
const detail = ref<any>(null)
const assignUserId = ref<string>('')
const form = reactive({ title: '', category: 'IT_SUPPORT', priority: 'MEDIUM', description: '' })

function statusTag(s: string) {
  if (s === 'RESOLVED') return 'success'
  if (s === 'IN_PROGRESS') return 'warning'
  if (s === 'CLOSED') return 'info'
  return 'primary'
}

async function load() {
  const qs = filterStatus.value ? `?status=${filterStatus.value}` : ''
  const res: any = await request.get(`/api/biz/tickets${qs}`)
  tickets.value = res.records || []
}

function openCreate() {
  Object.assign(form, { title: '', category: 'IT_SUPPORT', priority: 'MEDIUM', description: '' })
  createDialog.value = true
}

async function submitCreate() {
  await request.post('/api/biz/tickets', form)
  createDialog.value = false
  ElMessage.success('工单已创建')
  load()
}

async function openDetail(row: any) {
  detail.value = await request.get(`/api/biz/tickets/${row.ticketNo}`)
  assignUserId.value = detail.value.assigneeId || ''
  detailDrawer.value = true
}

async function doAssign() {
  if (!detail.value || !assignUserId.value) return
  await request.put(`/api/biz/tickets/${detail.value.ticketNo}/assign`, {
    assigneeId: Number(assignUserId.value),
    reason: '后台人工指派'
  })
  ElMessage.success('已指派处理人')
  openDetail(detail.value)
  load()
}

async function doStatus(status: string) {
  if (!detail.value) return
  await request.put(`/api/biz/tickets/${detail.value.id}/status`, { status, remark: `变更为 ${status}` })
  ElMessage.success('状态已更新')
  openDetail(detail.value)
  load()
}

onMounted(async () => {
  load()
  users.value = (await request.get('/api/system/users/options')) as any[]
})
</script>

<style scoped>
.op-block { margin-top: 20px; }
.op-block h4 { margin: 0 0 10px; font-size: 14px; color: #0f172a; }
</style>
