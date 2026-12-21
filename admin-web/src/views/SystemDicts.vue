<template>
  <div class="dict-grid">
    <div class="page-card">
      <div class="page-header">
        <h2 class="page-title">字典类型</h2>
      </div>
      <div
        v-for="t in types"
        :key="t.id"
        :class="['type-item', activeType === t.dictType ? 'active' : '']"
        @click="selectType(t.dictType)"
      >
        <div class="t-name">{{ t.dictName }}</div>
        <div class="t-code">{{ t.dictType }}</div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-header">
        <h2 class="page-title">字典明细 - {{ activeType }}</h2>
        <el-button v-perm="'sys:dict:edit'" size="small" type="primary" @click="dialog = true">新增字典项</el-button>
      </div>
      <el-table :data="items" stripe size="small">
        <el-table-column prop="dictLabel" label="标签" />
        <el-table-column prop="dictValue" label="编码值" />
        <el-table-column prop="tagType" label="样式" width="90">
          <template #default="{ row }"><el-tag size="small" :type="row.tagType">{{ row.tagType }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="sortOrder" label="排序" width="70" />
        <el-table-column label="操作" width="80">
          <template #default="{ row }">
            <el-button v-perm="'sys:dict:edit'" text type="danger" size="small" @click="delItem(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="dialog" title="新增字典项" width="420px">
      <el-form :model="form" label-width="76px">
        <el-form-item label="标签"><el-input v-model="form.dictLabel" /></el-form-item>
        <el-form-item label="值"><el-input v-model="form.dictValue" /></el-form-item>
        <el-form-item label="样式">
          <el-select v-model="form.tagType" style="width: 100%">
            <el-option label="primary" value="primary" />
            <el-option label="success" value="success" />
            <el-option label="warning" value="warning" />
            <el-option label="danger" value="danger" />
            <el-option label="info" value="info" />
          </el-select>
        </el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sortOrder" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const types = ref<any[]>([])
const activeType = ref('')
const items = ref<any[]>([])
const dialog = ref(false)
const form = reactive({ dictLabel: '', dictValue: '', tagType: 'info', sortOrder: 0 })

async function selectType(type: string) {
  activeType.value = type
  items.value = (await request.get(`/api/system/dicts/by-type/${type}`)) as any[]
}

async function saveItem() {
  await request.post('/api/system/dicts/data', { ...form, dictType: activeType.value })
  dialog.value = false
  ElMessage.success('已添加')
  selectType(activeType.value)
}

async function delItem(row: any) {
  await request.delete(`/api/system/dicts/data/${row.id}`)
  selectType(activeType.value)
}

onMounted(async () => {
  types.value = (await request.get('/api/system/dicts/types')) as any[]
  if (types.value.length) selectType(types.value[0].dictType)
})
</script>

<style scoped>
.dict-grid { display: grid; grid-template-columns: 280px 1fr; gap: 16px; }
.type-item { padding: 11px 12px; border: 1px solid #e5eaf2; border-radius: 8px; margin-bottom: 8px; cursor: pointer; }
.type-item.active { border-color: #2563eb; background: #eff6ff; }
.t-name { font-weight: 600; font-size: 14px; }
.t-code { font-size: 12px; color: #64748b; margin-top: 2px; }
</style>
