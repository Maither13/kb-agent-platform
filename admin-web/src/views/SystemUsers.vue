<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h2 class="page-title">用户管理</h2>
        <p class="page-subtitle">维护企业账号与角色绑定关系</p>
      </div>
      <div style="display: flex; gap: 10px">
        <el-input v-model="keyword" placeholder="搜索用户名/姓名" clearable style="width: 220px" @keyup.enter="load" />
        <el-button v-perm="'sys:user:edit'" type="primary" @click="openCreate">新增用户</el-button>
      </div>
    </div>

    <el-table :data="users" stripe size="small">
      <el-table-column prop="username" label="用户名" width="130" />
      <el-table-column prop="nickname" label="姓名" width="120" />
      <el-table-column prop="deptName" label="部门" width="130" />
      <el-table-column prop="email" label="邮箱" min-width="180" />
      <el-table-column label="角色" min-width="180">
        <template #default="{ row }">
          <el-tag v-for="r in row.roleNames" :key="r" size="small" style="margin-right: 4px">{{ r }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag size="small" :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '禁用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'sys:user:edit'" text type="primary" size="small" @click="openEdit(row)">编辑</el-button>
          <el-button v-perm="'sys:user:edit'" text type="danger" size="small" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialog" :title="editId ? '编辑用户' : '新增用户'" width="460px">
      <el-form :model="form" label-width="84px">
        <el-form-item v-if="!editId" label="用户名"><el-input v-model="form.username" /></el-form-item>
        <el-form-item v-if="!editId" label="初始密码"><el-input v-model="form.password" type="password" /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="form.nickname" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roleIds" multiple style="width: 100%">
            <el-option v-for="r in roles" :key="r.id" :label="r.roleName" :value="r.id" />
          </el-select>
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
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'

const users = ref<any[]>([])
const roles = ref<any[]>([])
const keyword = ref('')
const dialog = ref(false)
const editId = ref<string | null>(null)
const form = reactive<any>({ username: '', password: '', nickname: '', email: '', roleIds: [] })

async function load() {
  const qs = keyword.value ? `?keyword=${encodeURIComponent(keyword.value)}` : ''
  const res: any = await request.get(`/api/system/users${qs}`)
  users.value = res.records || []
}

function openCreate() {
  editId.value = null
  Object.assign(form, { username: '', password: '', nickname: '', email: '', roleIds: ['3'] })
  dialog.value = true
}

function openEdit(row: any) {
  editId.value = row.id
  Object.assign(form, { nickname: row.nickname, email: row.email, roleIds: row.roleIds || [] })
  dialog.value = true
}

async function save() {
  const payload = { ...form, roleIds: form.roleIds.map((id: string) => Number(id)) }
  if (editId.value) {
    await request.put(`/api/system/users/${editId.value}`, { ...payload, status: 1 })
  } else {
    await request.post('/api/system/users', payload)
  }
  dialog.value = false
  ElMessage.success('已保存')
  load()
}

async function remove(row: any) {
  await ElMessageBox.confirm(`确认删除用户 ${row.username}？`, '确认')
  await request.delete(`/api/system/users/${row.id}`)
  ElMessage.success('已删除')
  load()
}

onMounted(async () => {
  load()
  roles.value = (await request.get('/api/system/roles')) as any[]
})
</script>
