<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h2 class="page-title">角色与 AI 权限管理</h2>
        <p class="page-subtitle">配置传统 RBAC 菜单权限，以及角色可检索的知识库与 Agent Tool 白名单</p>
      </div>
      <el-button v-perm="'sys:role:edit'" type="primary" @click="openCreate">新增角色</el-button>
    </div>

    <el-table :data="roles" stripe size="small">
      <el-table-column prop="roleCode" label="角色编码" width="160" />
      <el-table-column prop="roleName" label="角色名称" width="160" />
      <el-table-column prop="description" label="描述" min-width="200" />
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'sys:role:edit'" text type="primary" size="small" @click="openMenus(row)">菜单权限</el-button>
          <el-button v-perm="'sys:role:edit'" text type="warning" size="small" @click="openAiPerms(row)">AI 白名单</el-button>
          <el-button v-perm="'sys:role:edit'" text type="danger" size="small" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="roleDialog" title="新增角色" width="440px">
      <el-form :model="roleForm" label-width="84px">
        <el-form-item label="编码"><el-input v-model="roleForm.roleCode" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="roleForm.roleName" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="roleForm.description" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDialog = false">取消</el-button>
        <el-button type="primary" @click="saveRole">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="menuDialog" :title="`菜单权限 - ${currentRole?.roleName}`" width="480px">
      <el-tree
        ref="menuTreeRef"
        :data="menuTree"
        node-key="id"
        show-checkbox
        default-expand-all
        :props="{ label: 'menuName', children: 'children' }"
      />
      <template #footer>
        <el-button @click="menuDialog = false">取消</el-button>
        <el-button type="primary" @click="saveMenus">保存菜单授权</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="aiDrawer" :title="`AI 资源白名单 - ${currentRole?.roleName}`" size="460px">
      <h4>可检索的知识库（KB 白名单）</h4>
      <el-checkbox-group v-model="selectedKbs" class="check-col">
        <el-checkbox v-for="kb in allKbs" :key="kb.id" :value="kb.id">
          {{ kb.kbName }}（{{ kb.kbCode }}）
        </el-checkbox>
      </el-checkbox-group>

      <h4 style="margin-top: 22px">可调用的 Agent 工具（Tool 白名单）</h4>
      <el-checkbox-group v-model="selectedTools" class="check-col">
        <el-checkbox v-for="t in allTools" :key="t.toolName" :value="t.toolName">
          <strong>{{ t.toolName }}</strong> — {{ t.label }}
        </el-checkbox>
      </el-checkbox-group>

      <div style="margin-top: 28px">
        <el-button type="primary" @click="saveAiPerms">保存 AI 授权</el-button>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const roles = ref<any[]>([])
const menuTree = ref<any[]>([])
const allKbs = ref<any[]>([])
const allTools = ref<any[]>([])
const currentRole = ref<any>(null)
const roleDialog = ref(false)
const menuDialog = ref(false)
const aiDrawer = ref(false)
const menuTreeRef = ref<any>()
const selectedKbs = ref<string[]>([])
const selectedTools = ref<string[]>([])
const roleForm = reactive({ roleCode: '', roleName: '', description: '' })

async function load() {
  roles.value = (await request.get('/api/system/roles')) as any[]
}

function openCreate() {
  Object.assign(roleForm, { roleCode: '', roleName: '', description: '' })
  roleDialog.value = true
}

async function saveRole() {
  await request.post('/api/system/roles', roleForm)
  roleDialog.value = false
  ElMessage.success('角色已创建')
  load()
}

async function openMenus(row: any) {
  currentRole.value = row
  menuTree.value = (await request.get('/api/system/menus')) as any[]
  menuDialog.value = true
  await nextTick()
  menuTreeRef.value?.setCheckedKeys(row.menuIds || [])
}

async function saveMenus() {
  const checked = [
    ...(menuTreeRef.value?.getCheckedKeys() || []),
    ...(menuTreeRef.value?.getHalfCheckedKeys() || [])
  ]
  await request.put(`/api/system/roles/${currentRole.value.id}/menus`, {
    menuIds: checked.map((id: string) => Number(id))
  })
  menuDialog.value = false
  ElMessage.success('菜单权限已更新')
  load()
}

async function openAiPerms(row: any) {
  currentRole.value = row
  const [kbs, tools, perms]: any[] = await Promise.all([
    request.get('/api/biz/kb/all'),
    request.get('/api/system/tools'),
    request.get(`/api/system/roles/${row.id}/ai-perms`)
  ])
  allKbs.value = kbs || []
  allTools.value = tools || []
  selectedKbs.value = perms.kbIds || []
  selectedTools.value = perms.tools || []
  aiDrawer.value = true
}

async function saveAiPerms() {
  await request.put(`/api/system/roles/${currentRole.value.id}/ai-perms`, {
    kbIds: selectedKbs.value.map((id) => Number(id)),
    tools: selectedTools.value
  })
  aiDrawer.value = false
  ElMessage.success('AI 白名单已保存并实时生效')
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确认删除角色 ${row.roleName}？`, '确认')
  await request.delete(`/api/system/roles/${row.id}`)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<style scoped>
.check-col {
  display: flex;
  flex-direction: column;
  gap: 10px;
}
</style>
