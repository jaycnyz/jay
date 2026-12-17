<template>
  <div class="page-container">
    <el-row :gutter="16">
      <el-col :xs="24" :md="9">
        <el-card class="page-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span>字典类型</span>
              <el-button
                v-if="auth.hasPerm('system:dict:create')"
                type="primary"
                size="small"
                :icon="Plus"
                @click="openTypeCreate"
              >
                新增类型
              </el-button>
            </div>
          </template>
          <div class="toolbar">
            <el-input
              v-model="typeKeyword"
              placeholder="编码 / 名称"
              clearable
              @keyup.enter="loadTypes"
            />
            <el-button @click="loadTypes">查询</el-button>
          </div>
          <el-table
            v-loading="typeLoading"
            :data="types"
            border
            highlight-current-row
            :current-row-key="selectedType?.id"
            row-key="id"
            @current-change="onSelectType"
          >
            <el-table-column prop="name" label="名称" min-width="110" />
            <el-table-column prop="code" label="编码" min-width="130" />
            <el-table-column label="状态" width="80">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
                  {{ row.status === 'ENABLED' ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button v-if="auth.hasPerm('system:dict:update')" link type="primary" @click.stop="openTypeEdit(row)">
                  编辑
                </el-button>
                <el-button v-if="auth.hasPerm('system:dict:delete')" link type="danger" @click.stop="onTypeDelete(row)">
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="15">
        <el-card class="page-card" shadow="never">
          <template #header>
            <div class="card-header">
              <span>字典项{{ selectedType ? `：${selectedType.name}（${selectedType.code}）` : '' }}</span>
              <el-button
                v-if="selectedType && auth.hasPerm('system:dict:item:create')"
                type="primary"
                size="small"
                :icon="Plus"
                @click="openItemCreate"
              >
                新增字典项
              </el-button>
            </div>
          </template>
          <el-empty v-if="!selectedType" description="请先在左侧选择字典类型" />
          <el-table v-else v-loading="itemLoading" :data="items" border stripe>
            <el-table-column prop="label" label="显示标签" min-width="120" />
            <el-table-column prop="value" label="字典值" min-width="120" />
            <el-table-column prop="sortOrder" label="排序" width="80" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ENABLED' ? 'success' : 'info'" size="small">
                  {{ row.status === 'ENABLED' ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="remark" label="备注" min-width="140">
              <template #default="{ row }">{{ row.remark || '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="130">
              <template #default="{ row }">
                <el-button
                  v-if="auth.hasPerm('system:dict:item:update')"
                  link
                  type="primary"
                  @click="openItemEdit(row)"
                >
                  编辑
                </el-button>
                <el-button
                  v-if="auth.hasPerm('system:dict:item:delete')"
                  link
                  type="danger"
                  @click="onItemDelete(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog v-model="typeDialogVisible" :title="editingTypeId ? '编辑字典类型' : '新增字典类型'" width="480px">
      <el-form ref="typeFormRef" :model="typeForm" :rules="typeRules" label-width="90px">
        <el-form-item label="编码" prop="code">
          <el-input v-model="typeForm.code" placeholder="如 concrete_grade" />
        </el-form-item>
        <el-form-item label="名称" prop="name">
          <el-input v-model="typeForm.name" placeholder="请输入字典类型名称" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="typeForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="typeForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="typeDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="typeSubmitting" @click="onTypeSubmit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="itemDialogVisible" :title="editingItemId ? '编辑字典项' : '新增字典项'" width="480px">
      <el-form ref="itemFormRef" :model="itemForm" :rules="itemRules" label-width="90px">
        <el-form-item label="显示标签" prop="label">
          <el-input v-model="itemForm.label" placeholder="如 启用" />
        </el-form-item>
        <el-form-item label="字典值" prop="value">
          <el-input v-model="itemForm.value" placeholder="如 ENABLED" />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="itemForm.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="itemForm.status">
            <el-radio value="ENABLED">启用</el-radio>
            <el-radio value="DISABLED">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="itemForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="itemSubmitting" @click="onItemSubmit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import {
  createDictItem,
  createDictType,
  deleteDictItem,
  deleteDictType,
  fetchDictItems,
  fetchDictTypes,
  updateDictItem,
  updateDictType,
  type DictItem,
  type DictType
} from '@/api/system'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

const typeLoading = ref(false)
const types = ref<DictType[]>([])
const typeKeyword = ref('')
const selectedType = ref<DictType | null>(null)

const itemLoading = ref(false)
const items = ref<DictItem[]>([])

async function loadTypes() {
  typeLoading.value = true
  try {
    types.value = await fetchDictTypes(typeKeyword.value || undefined)
    if (selectedType.value) {
      const stillExists = types.value.find((t) => t.id === selectedType.value?.id)
      selectedType.value = stillExists || null
    }
    if (!selectedType.value && types.value.length > 0) {
      selectedType.value = types.value[0]
    }
    if (selectedType.value) {
      await loadItems(selectedType.value.id)
    } else {
      items.value = []
    }
  } finally {
    typeLoading.value = false
  }
}

async function loadItems(typeId: number) {
  itemLoading.value = true
  try {
    items.value = await fetchDictItems(typeId)
  } finally {
    itemLoading.value = false
  }
}

async function onSelectType(row: DictType | null) {
  if (!row) {
    return
  }
  selectedType.value = row
  await loadItems(row.id)
}

// 字典类型弹窗
const typeDialogVisible = ref(false)
const editingTypeId = ref<number | null>(null)
const typeSubmitting = ref(false)
const typeFormRef = ref<FormInstance>()
const typeForm = reactive({ code: '', name: '', status: 'ENABLED', remark: '' })
const typeRules: FormRules = {
  code: [
    { required: true, message: '请输入编码', trigger: 'blur' },
    { pattern: /^[a-zA-Z0-9_:-]{2,64}$/, message: '仅支持 2-64 位字母、数字、下划线、冒号或短横线', trigger: 'blur' }
  ],
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }]
}

function openTypeCreate() {
  editingTypeId.value = null
  typeForm.code = ''
  typeForm.name = ''
  typeForm.status = 'ENABLED'
  typeForm.remark = ''
  typeDialogVisible.value = true
}

function openTypeEdit(row: DictType) {
  editingTypeId.value = row.id
  typeForm.code = row.code
  typeForm.name = row.name
  typeForm.status = row.status
  typeForm.remark = row.remark || ''
  typeDialogVisible.value = true
}

async function onTypeSubmit() {
  if (!typeFormRef.value) return
  const valid = await typeFormRef.value.validate().catch(() => false)
  if (!valid) return
  typeSubmitting.value = true
  try {
    const payload = {
      code: typeForm.code.trim(),
      name: typeForm.name.trim(),
      status: typeForm.status,
      remark: typeForm.remark || undefined
    }
    if (editingTypeId.value) {
      const updated = await updateDictType(editingTypeId.value, payload)
      if (selectedType.value?.id === updated.id) {
        selectedType.value = updated
      }
      ElMessage.success('保存成功')
    } else {
      const created = await createDictType(payload)
      selectedType.value = created
      ElMessage.success('创建成功')
    }
    typeDialogVisible.value = false
    await loadTypes()
  } catch {
    // 请求拦截器已提示
  } finally {
    typeSubmitting.value = false
  }
}

async function onTypeDelete(row: DictType) {
  try {
    await ElMessageBox.confirm(`删除字典类型「${row.name}」将同时删除其下全部字典项，确认继续吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
    await deleteDictType(row.id)
    if (selectedType.value?.id === row.id) {
      selectedType.value = null
    }
    ElMessage.success('删除成功')
    await loadTypes()
  } catch {
    // 取消或请求失败
  }
}

// 字典项弹窗
const itemDialogVisible = ref(false)
const editingItemId = ref<number | null>(null)
const itemSubmitting = ref(false)
const itemFormRef = ref<FormInstance>()
const itemForm = reactive({ label: '', value: '', sortOrder: 0, status: 'ENABLED', remark: '' })
const itemRules: FormRules = {
  label: [{ required: true, message: '请输入标签', trigger: 'blur' }],
  value: [{ required: true, message: '请输入字典值', trigger: 'blur' }]
}

function openItemCreate() {
  editingItemId.value = null
  itemForm.label = ''
  itemForm.value = ''
  itemForm.sortOrder = items.value.length
  itemForm.status = 'ENABLED'
  itemForm.remark = ''
  itemDialogVisible.value = true
}

function openItemEdit(row: DictItem) {
  editingItemId.value = row.id
  itemForm.label = row.label
  itemForm.value = row.value
  itemForm.sortOrder = row.sortOrder
  itemForm.status = row.status
  itemForm.remark = row.remark || ''
  itemDialogVisible.value = true
}

async function onItemSubmit() {
  if (!itemFormRef.value || !selectedType.value) return
  const valid = await itemFormRef.value.validate().catch(() => false)
  if (!valid) return
  itemSubmitting.value = true
  try {
    const payload = {
      label: itemForm.label.trim(),
      value: itemForm.value.trim(),
      sortOrder: itemForm.sortOrder,
      status: itemForm.status,
      remark: itemForm.remark || undefined
    }
    if (editingItemId.value) {
      await updateDictItem(editingItemId.value, payload)
      ElMessage.success('保存成功')
    } else {
      await createDictItem(selectedType.value.id, payload)
      ElMessage.success('创建成功')
    }
    itemDialogVisible.value = false
    await loadItems(selectedType.value.id)
  } catch {
    // 请求拦截器已提示
  } finally {
    itemSubmitting.value = false
  }
}

async function onItemDelete(row: DictItem) {
  try {
    await ElMessageBox.confirm(`确认删除字典项「${row.label}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除'
    })
    await deleteDictItem(row.id)
    ElMessage.success('删除成功')
    if (selectedType.value) {
      await loadItems(selectedType.value.id)
    }
  } catch {
    // 取消或请求失败
  }
}

onMounted(loadTypes)
</script>

<style scoped>
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
</style>
