<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h2 class="page-title">菜单与按钮权限树</h2>
        <p class="page-subtitle">控制前端动态路由加载及 v-perm 按钮显隐权限标识</p>
      </div>
    </div>
    <el-table :data="tree" row-key="id" default-expand-all stripe size="small">
      <el-table-column prop="menuName" label="菜单名称" min-width="180" />
      <el-table-column prop="menuType" label="类型" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.menuType === 'DIR' ? 'info' : row.menuType === 'MENU' ? 'primary' : 'warning'">
            {{ row.menuType }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="path" label="路由路径" width="170" />
      <el-table-column prop="component" label="视图组件" width="170" />
      <el-table-column prop="perms" label="权限标识" min-width="150" />
      <el-table-column prop="sortOrder" label="排序" width="70" />
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import request from '@/utils/request'

const tree = ref<any[]>([])
onMounted(async () => {
  tree.value = (await request.get('/api/system/menus')) as any[]
})
</script>
